package app.seerah.settings

import app.seerah.testing.MainDispatcherRule
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class FeedbackViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun restoresDraftPreservesSubmissionIdOnRetryAndRotatesOnEdit() = runTest {
        val draftStore = InMemoryFeedbackDraftStore(
            FeedbackDraft(
                category = FeedbackCategory.ISSUE,
                message = "Saved draft text",
                submissionId = "saved-uuid-1",
            ),
        )
        val gateway = RecordingFeedbackGateway().apply {
            outcomes.add(FeedbackSubmitResult.NetworkError)
            outcomes.add(FeedbackSubmitResult.RateLimited)
            outcomes.add(FeedbackSubmitResult.Sent)
        }
        var counter = 0
        val vm = FeedbackViewModel(gateway, draftStore) { "uuid-${++counter}" }
        runCurrent()

        // Hydrates persisted draft & enables submit.
        assertEquals(FeedbackCategory.ISSUE, vm.uiState.value.category)
        assertEquals("Saved draft text", vm.uiState.value.message)
        assertTrue(vm.uiState.value.canSubmit)

        // First submit reuses restored submission_id and retains it on NetworkError.
        vm.onSubmit()
        runCurrent()
        assertEquals(FeedbackPhase.Failed(FeedbackFailureKind.NETWORK), vm.uiState.value.phase)
        assertEquals("saved-uuid-1", gateway.submissions.last().submissionId)
        assertEquals("saved-uuid-1", draftStore.current.submissionId)

        // Retry without editing reuses the exact same submission_id.
        vm.onSubmit()
        runCurrent()
        assertEquals(FeedbackPhase.Failed(FeedbackFailureKind.RATE_LIMITED), vm.uiState.value.phase)
        assertEquals("saved-uuid-1", gateway.submissions.last().submissionId)

        // Editing message rotates/clears submission_id so server does not deduplicate edited text.
        vm.onMessageChanged("Updated feedback text")
        runCurrent()
        assertNull(draftStore.current.submissionId)
        assertEquals(FeedbackPhase.Editing, vm.uiState.value.phase)

        vm.onSubmit()
        runCurrent()
        val sentSubmission = gateway.submissions.last()
        assertEquals("uuid-1", sentSubmission.submissionId)
        assertNotEquals("saved-uuid-1", sentSubmission.submissionId)
        assertEquals(FeedbackPhase.Sent, vm.uiState.value.phase)
        assertEquals("", vm.uiState.value.message)
        assertNull(vm.uiState.value.category)
        assertEquals(FeedbackDraft(), draftStore.current)
    }

    @Test
    fun categoryChangeClearsSubmissionIdAndEmptyOrBlankCannotSubmit() = runTest {
        val draftStore = InMemoryFeedbackDraftStore()
        val gateway = RecordingFeedbackGateway()
        val vm = FeedbackViewModel(gateway, draftStore) { "uuid-1" }
        runCurrent()

        assertFalse(vm.uiState.value.canSubmit)
        vm.onMessageChanged("   ")
        runCurrent()
        assertFalse(vm.uiState.value.canSubmit)

        vm.onMessageChanged("Useful suggestion")
        runCurrent()
        assertTrue(vm.uiState.value.canSubmit)

        // Failed send persists submission_id, then toggling category clears submission_id.
        gateway.outcomes.add(FeedbackSubmitResult.ServerError)
        vm.onSubmit()
        runCurrent()
        assertEquals("uuid-1", draftStore.current.submissionId)

        vm.onSelectCategory(FeedbackCategory.SUGGESTION)
        runCurrent()
        assertNull(draftStore.current.submissionId)
        assertEquals(FeedbackCategory.SUGGESTION, vm.uiState.value.category)

        // Tapping same category again deselects it (null).
        vm.onSelectCategory(FeedbackCategory.SUGGESTION)
        runCurrent()
        assertNull(vm.uiState.value.category)
    }

    @Test
    fun enforces2000UnicodeCodePointLimitWithoutSplittingSurrogates() = runTest {
        val draftStore = InMemoryFeedbackDraftStore()
        val gateway = RecordingFeedbackGateway()
        val vm = FeedbackViewModel(gateway, draftStore) { "uuid-1" }
        runCurrent()

        val astralEmoji = "\uD83D\uDE00" // 2 UTF-16 chars, 1 Unicode code point
        val oversized = "ا".repeat(1_999) + astralEmoji + "ب"
        vm.onMessageChanged(oversized)
        runCurrent()

        assertEquals(MAX_FEEDBACK_CODE_POINTS, vm.uiState.value.codePointCount)
        assertEquals("ا".repeat(1_999) + astralEmoji, vm.uiState.value.message)
    }

    @Test
    fun exposesSendingStateWhileInFlight() = runTest {
        val gate = CompletableDeferred<FeedbackSubmitResult>()
        val gateway = object : FeedbackGateway {
            override val isSupported: Boolean = true
            override suspend fun submit(submission: FeedbackSubmission): FeedbackSubmitResult = gate.await()
        }
        val vm = FeedbackViewModel(gateway, InMemoryFeedbackDraftStore()) { "uuid-in-flight" }
        vm.onMessageChanged("Report")
        runCurrent()

        vm.onSubmit()
        runCurrent()
        assertEquals(FeedbackPhase.Sending, vm.uiState.value.phase)
        assertFalse(vm.uiState.value.canSubmit)

        gate.complete(FeedbackSubmitResult.Sent)
        runCurrent()
        assertEquals(FeedbackPhase.Sent, vm.uiState.value.phase)
    }

    @Test
    fun corruptDraftDataStoreFileResetsCleanly() = runTest {
        val file = File(tempFolder.root, "feedback/draft.json")
        file.parentFile?.mkdirs()
        file.writeText("{corrupt json")

        val store = DataStoreFeedbackDraftStore(createFeedbackDraftDataStore(file, coroutineContext))
        val restored = store.read()
        assertEquals(FeedbackDraft(), restored)
    }

    private class InMemoryFeedbackDraftStore(initial: FeedbackDraft = FeedbackDraft()) : FeedbackDraftStore {
        var current: FeedbackDraft = initial
            private set

        override suspend fun read(): FeedbackDraft = current

        override suspend fun save(draft: FeedbackDraft) {
            current = draft
        }

        override suspend fun clear() {
            current = FeedbackDraft()
        }
    }
}

internal class RecordingFeedbackGateway(override val isSupported: Boolean = true) : FeedbackGateway {
    val submissions = mutableListOf<FeedbackSubmission>()
    val outcomes = ArrayDeque<FeedbackSubmitResult>()

    override suspend fun submit(submission: FeedbackSubmission): FeedbackSubmitResult {
        submissions += submission
        return outcomes.removeFirstOrNull() ?: FeedbackSubmitResult.Sent
    }
}
