package app.seerah.event

import app.seerah.domain.CertaintyNote
import app.seerah.model.ContentText
import app.seerah.model.EventDetail
import app.seerah.model.SeerahEvent
import app.seerah.model.Situation
import app.seerah.model.TextKind
import app.seerah.userdata.ReaderTextSize

/** Presentation model for a single text block in the reader, resolved with full text & source links. */
data class ReaderTextBlock(
    val displayText: ContentText,
    val isExcerptExpanded: Boolean,
    val hasFullVersion: Boolean,
    val isExplanationExpanded: Boolean,
)

/** Render status of [EventReaderScreen]. */
sealed interface EventReaderContentState {
    data object Loading : EventReaderContentState
    data object NotFound : EventReaderContentState
    data object Error : EventReaderContentState
    data class Ready(
        val detail: EventDetail,
        val activeSituation: Situation?,
        val textBlocks: List<ReaderTextBlock>,
        val certaintyNotes: List<CertaintyNote>,
        val isOffMap: Boolean,
    ) : EventReaderContentState
}

/** Follow-along playback summary shown inside the reader when a story is active or paused. */
data class ReaderStoryBarState(
    val storyTitle: String,
    val stepIndex: Int,
    val totalSteps: Int,
    val isPaused: Boolean,
    val canGoBack: Boolean,
    val canGoNext: Boolean,
)

/** Combined state for [EventReaderScreen] (text content + scaled font preference + update notice + story bar). */
data class EventReaderUiState(
    val eventId: String,
    val situationId: String?,
    val textSize: ReaderTextSize = ReaderTextSize.MEDIUM,
    val content: EventReaderContentState = EventReaderContentState.Loading,
    val contentUpdatedNotice: Boolean = false,
    val storyBar: ReaderStoryBarState? = null,
)

internal fun ContentText.isPrimaryNarration(): Boolean = kind != TextKind.EDITORIAL

internal fun resolveOrderedTextsForReader(detail: EventDetail, situation: Situation?): List<ContentText> {
    val byId = detail.texts.associateBy { it.id }
    val requestedIds = when {
        situation != null -> situation.textIds
        detail.event.eventTextIds.isNotEmpty() -> detail.event.eventTextIds
        else -> detail.texts.map { it.id }
    }
    val selected = if (requestedIds.isNotEmpty()) {
        requestedIds.mapNotNull { byId[it] }
    } else {
        detail.texts
    }
    // Enforce "original text first" per PRD/spec: Quran -> Hadith/Athar/Seerah narration -> Editorial.
    return selected.sortedBy { text ->
        when (text.kind) {
            TextKind.QURAN -> 0
            TextKind.HADITH -> 1
            TextKind.ATHAR -> 2
            TextKind.SEERAH_NARRATION -> 3
            TextKind.EDITORIAL -> 4
        }
    }
}
