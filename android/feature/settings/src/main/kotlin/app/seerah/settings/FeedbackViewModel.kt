package app.seerah.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class FeedbackFailureKind {
    NETWORK,
    RATE_LIMITED,
    SERVER,
    VALIDATION,
}

@Immutable
sealed interface FeedbackPhase {
    data object Editing : FeedbackPhase
    data object Sending : FeedbackPhase
    data object Sent : FeedbackPhase
    data class Failed(val kind: FeedbackFailureKind) : FeedbackPhase
}

@Immutable
data class FeedbackUiState(
    val isSupported: Boolean = true,
    val category: FeedbackCategory? = null,
    val message: String = "",
    val codePointCount: Int = 0,
    val phase: FeedbackPhase = FeedbackPhase.Editing,
    val draftRevision: Long = 0L,
) {
    val canSubmit: Boolean
        get() = isSupported &&
            message.isNotBlank() &&
            codePointCount in 1..MAX_FEEDBACK_CODE_POINTS &&
            phase !is FeedbackPhase.Sending &&
            phase !is FeedbackPhase.Sent
}

@HiltViewModel
class FeedbackViewModel internal constructor(
    private val feedbackGateway: FeedbackGateway,
    private val draftStore: FeedbackDraftStore,
    private val uuidProvider: () -> String,
) : ViewModel() {

    @Inject
    constructor(
        feedbackGateway: FeedbackGateway,
        draftStore: FeedbackDraftStore,
    ) : this(
        feedbackGateway = feedbackGateway,
        draftStore = draftStore,
        uuidProvider = { UUID.randomUUID().toString() },
    )

    private val stateMutex = Mutex()
    private val _uiState = MutableStateFlow(
        FeedbackUiState(isSupported = feedbackGateway.isSupported),
    )
    val uiState: StateFlow<FeedbackUiState> = _uiState.asStateFlow()

    private var pendingSubmissionId: String? = null
    private var hydrated = false

    init {
        viewModelScope.launch {
            stateMutex.withLock {
                if (hydrated) return@withLock
                val saved = draftStore.read()
                val clamped = clampToCodePoints(saved.message, MAX_FEEDBACK_CODE_POINTS)
                pendingSubmissionId = saved.submissionId
                hydrated = true
                _uiState.update { current ->
                    current.copy(
                        category = saved.category,
                        message = clamped,
                        codePointCount = clamped.codePointCount(0, clamped.length),
                        draftRevision = current.draftRevision + 1L,
                    )
                }
            }
        }
    }

    fun onSelectCategory(category: FeedbackCategory?) {
        viewModelScope.launch {
            stateMutex.withLock {
                if (!hydrated) hydrated = true
                val current = _uiState.value
                if (current.phase is FeedbackPhase.Sending) return@withLock
                val nextCategory = if (current.category == category) null else category
                if (nextCategory == current.category && current.phase is FeedbackPhase.Editing) return@withLock
                pendingSubmissionId = null
                val nextPhase = if (current.phase is FeedbackPhase.Sent) FeedbackPhase.Sent else FeedbackPhase.Editing
                _uiState.value = current.copy(category = nextCategory, phase = nextPhase)
                draftStore.save(
                    FeedbackDraft(
                        category = nextCategory,
                        message = current.message,
                        submissionId = null,
                    ),
                )
            }
        }
    }

    fun onMessageChanged(rawText: String) {
        viewModelScope.launch {
            stateMutex.withLock {
                if (!hydrated) hydrated = true
                val current = _uiState.value
                if (current.phase is FeedbackPhase.Sending) return@withLock
                val clamped = clampToCodePoints(rawText, MAX_FEEDBACK_CODE_POINTS)
                val count = clamped.codePointCount(0, clamped.length)
                if (clamped == current.message && current.phase is FeedbackPhase.Editing) return@withLock
                val changed = clamped != current.message
                if (changed) {
                    pendingSubmissionId = null
                }
                val nextPhase = if (current.phase is FeedbackPhase.Sent && !changed) {
                    FeedbackPhase.Sent
                } else {
                    FeedbackPhase.Editing
                }
                val nextRevision = if (clamped != rawText) current.draftRevision + 1L else current.draftRevision
                _uiState.value = current.copy(
                    message = clamped,
                    codePointCount = count,
                    phase = nextPhase,
                    draftRevision = nextRevision,
                )
                draftStore.save(
                    FeedbackDraft(
                        category = current.category,
                        message = clamped,
                        submissionId = pendingSubmissionId,
                    ),
                )
            }
        }
    }

    fun onSubmit() {
        viewModelScope.launch {
            val submission = stateMutex.withLock {
                if (!hydrated) hydrated = true
                val current = _uiState.value
                if (!current.canSubmit) return@withLock null
                val trimmed = current.message.trim()
                if (trimmed.isEmpty()) return@withLock null
                val sid = pendingSubmissionId ?: uuidProvider().also { pendingSubmissionId = it }
                draftStore.save(
                    FeedbackDraft(
                        category = current.category,
                        message = current.message,
                        submissionId = sid,
                    ),
                )
                _uiState.value = current.copy(phase = FeedbackPhase.Sending)
                FeedbackSubmission(
                    submissionId = sid,
                    category = current.category,
                    message = trimmed,
                )
            } ?: return@launch

            val result = feedbackGateway.submit(submission)
            stateMutex.withLock {
                val latest = _uiState.value
                when (result) {
                    FeedbackSubmitResult.Sent -> {
                        pendingSubmissionId = null
                        draftStore.clear()
                        _uiState.value = latest.copy(
                            category = null,
                            message = "",
                            codePointCount = 0,
                            phase = FeedbackPhase.Sent,
                            draftRevision = latest.draftRevision + 1L,
                        )
                    }

                    FeedbackSubmitResult.ValidationError -> {
                        _uiState.value = latest.copy(phase = FeedbackPhase.Failed(FeedbackFailureKind.VALIDATION))
                    }

                    FeedbackSubmitResult.RateLimited -> {
                        _uiState.value = latest.copy(phase = FeedbackPhase.Failed(FeedbackFailureKind.RATE_LIMITED))
                    }

                    FeedbackSubmitResult.ServerError -> {
                        _uiState.value = latest.copy(phase = FeedbackPhase.Failed(FeedbackFailureKind.SERVER))
                    }

                    FeedbackSubmitResult.NetworkError -> {
                        _uiState.value = latest.copy(phase = FeedbackPhase.Failed(FeedbackFailureKind.NETWORK))
                    }
                }
            }
        }
    }

    fun onResetAfterSent() {
        _uiState.update { it.copy(phase = FeedbackPhase.Editing) }
    }
}

internal fun clampToCodePoints(text: String, maxCodePoints: Int): String {
    if (text.isEmpty() || text.codePointCount(0, text.length) <= maxCodePoints) return text
    val endOffset = text.offsetByCodePoints(0, maxCodePoints)
    return text.substring(0, endOffset)
}
