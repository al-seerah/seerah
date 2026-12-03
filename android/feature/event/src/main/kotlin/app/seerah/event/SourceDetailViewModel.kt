package app.seerah.event

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.seerah.content.ContentLookupResult
import app.seerah.content.ContentRepository
import app.seerah.model.ContentText
import app.seerah.model.SourceWork
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private const val STOP_TIMEOUT_MILLIS = 5_000L

/** Resolved citation and bibliography pair for [SourceDetailSheet]. */
data class SourceDetailUiState(val text: ContentText? = null, val sourceWork: SourceWork? = null)

/**
 * Loads the [ContentText] and [SourceWork] for [textId] inside optional owning [eventId]
 * so `SourceKey` stays self-contained across deep Navigation 3 stacks and process death.
 */
@HiltViewModel(assistedFactory = SourceDetailViewModel.Factory::class)
class SourceDetailViewModel @AssistedInject constructor(
    @Assisted("eventId") val eventId: String?,
    @Assisted("textId") val textId: String,
    contentRepository: ContentRepository,
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(@Assisted("eventId") eventId: String?, @Assisted("textId") textId: String): SourceDetailViewModel
    }

    val uiState: StateFlow<SourceDetailUiState> = if (eventId == null) {
        flowOf(SourceDetailUiState())
    } else {
        contentRepository.observeEventDetail(eventId)
            .map { lookup ->
                val detail = (lookup as? ContentLookupResult.Found)?.value
                val text = detail?.texts?.firstOrNull { it.id == textId }
                val work = text?.source?.let { detail.sources[it.sourceWorkId] }
                SourceDetailUiState(text = text, sourceWork = work)
            }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = SourceDetailUiState(),
    )
}
