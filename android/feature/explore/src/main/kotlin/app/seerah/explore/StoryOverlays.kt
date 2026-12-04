package app.seerah.explore

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.seerah.designsystem.SeerahIcons
import app.seerah.designsystem.SeerahInfoBanner
import app.seerah.designsystem.SeerahLayerHiddenBanner
import app.seerah.designsystem.SeerahPrimaryButton
import app.seerah.designsystem.SeerahProgressBar
import app.seerah.designsystem.SeerahSecondaryButton
import app.seerah.designsystem.SeerahSheetHeader
import app.seerah.designsystem.SeerahTextButton
import app.seerah.designsystem.SeerahTheme
import app.seerah.domain.CertaintyNote
import app.seerah.model.ContentText
import app.seerah.model.ExplorationCorpus
import app.seerah.model.StepTime
import app.seerah.model.TextKind
import app.seerah.session.FollowAlongSession
import app.seerah.ui.CertaintyNotesList
import app.seerah.ui.formatHijriYearLabel
import app.seerah.ui.formatSourceCitation
import app.seerah.ui.formatTimelinePoint
import app.seerah.ui.toArabicIndicDigits

/**
 * Interactive follow-along panel rendered over the map without locking pan or zoom.
 * Displays the current step counter, optional title card, editorial linking sentence,
 * resolved primary texts, certainty notes, optional Explore-here prompt, Previous/Next
 * stepping controls, and an End-of-story Exit state on the final step (D11).
 */
@Composable
fun StoryStepPanel(
    active: FollowAlongSession.Active,
    sceneTitle: String?,
    chapterTitle: String?,
    texts: List<ContentText>,
    corpus: ExplorationCorpus?,
    certaintyNotes: List<CertaintyNote>,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPauseByExploring: () -> Unit,
    onOpenReader: (String) -> Unit,
    onExit: (clearBookmark: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography
    val currentStepNumber = active.state.flatIndex + 1
    val totalSteps = active.state.totalSteps
    val isFinalStep = !active.state.canGoNext

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(SeerahTheme.radius.xl),
        color = colors.surfaceCard,
        shadowElevation = 6.dp,
        border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.s4),
            verticalArrangement = Arrangement.spacedBy(spacing.s2),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = active.story.title,
                        style = typography.label,
                        color = colors.textAccent,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(
                            R.string.story_step_counter,
                            currentStepNumber.toArabicIndicDigits(),
                            totalSteps.toArabicIndicDigits(),
                        ),
                        style = typography.supporting,
                        color = colors.textSecondary,
                    )
                }
                SeerahTextButton(
                    label = stringResource(R.string.story_exit),
                    onClick = { onExit(isFinalStep) },
                )
            }

            SeerahProgressBar(
                progress = currentStepNumber.toFloat() / totalSteps.coerceAtLeast(1).toFloat(),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing.s2),
            ) {
                if (active.step.panel.titleCard) {
                    val headingText = sceneTitle ?: chapterTitle ?: active.story.title
                    val dateLabel = when (val stepTime = active.step.time) {
                        is StepTime.At -> formatTimelinePoint(context, stepTime.point)

                        is StepTime.TimeLapse -> stringResource(
                            R.string.story_time_lapse_range,
                            formatHijriYearLabel(context, stepTime.from),
                            formatHijriYearLabel(context, stepTime.to),
                        )
                    }
                    Text(
                        text = headingText,
                        style = typography.subtitle,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = dateLabel,
                        style = typography.supporting,
                        color = colors.textSecondary,
                    )
                }

                active.step.panel.linkingSentence?.let { sentence ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(SeerahTheme.radius.md),
                        color = colors.surfaceSunken,
                        border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
                    ) {
                        Text(
                            text = sentence,
                            style = typography.bodySmall,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(spacing.s3),
                        )
                    }
                }

                texts.forEach { text ->
                    val style = when (text.kind) {
                        TextKind.QURAN -> typography.quranVerse
                        TextKind.EDITORIAL -> typography.bodySmall
                        else -> typography.narration
                    }
                    Text(
                        text = text.body,
                        style = style,
                        color = colors.textPrimary,
                    )
                    val citation = text.source
                    if (text.kind != TextKind.EDITORIAL && citation != null && corpus != null) {
                        val work = corpus.sources[citation.sourceWorkId]
                        Text(
                            text = formatSourceCitation(context, citation, work),
                            style = typography.supporting,
                            color = colors.textAccent,
                        )
                    }
                }

                active.sceneEventId?.let { sceneEventId ->
                    SeerahTextButton(
                        label = stringResource(R.string.story_read_event),
                        onClick = { onOpenReader(sceneEventId) },
                        icon = SeerahIcons.Book,
                    )
                }

                if (certaintyNotes.isNotEmpty()) {
                    CertaintyNotesList(notes = certaintyNotes, highlightFirstAsBanner = false)
                }

                if (active.step.panel.exploreHere) {
                    SeerahLayerHiddenBanner(
                        message = stringResource(R.string.story_explore_here_prompt),
                        actionLabel = stringResource(R.string.story_explore_here_action),
                        onAction = onPauseByExploring,
                    )
                }

                if (isFinalStep) {
                    SeerahInfoBanner(message = stringResource(R.string.story_end_title))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.s2),
            ) {
                SeerahSecondaryButton(
                    label = stringResource(R.string.story_previous),
                    onClick = onPrevious,
                    enabled = active.state.canGoBack,
                    modifier = Modifier.weight(1f),
                )
                if (isFinalStep) {
                    SeerahPrimaryButton(
                        label = stringResource(R.string.story_end_exit),
                        onClick = { onExit(true) },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    SeerahPrimaryButton(
                        label = stringResource(R.string.story_next),
                        onClick = onNext,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** Banner shown when an active story was paused for free exploration or another year. */
@Composable
fun StoryPausedBanner(
    storyTitle: String,
    onReturnToStory: () -> Unit,
    onExitStory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SeerahTheme.spacing.s1)) {
        SeerahLayerHiddenBanner(
            message = stringResource(R.string.story_paused_banner, storyTitle),
            actionLabel = stringResource(R.string.story_return_action),
            onAction = onReturnToStory,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            SeerahTextButton(
                label = stringResource(R.string.story_exit),
                onClick = onExitStory,
            )
        }
    }
}

/** Cold-start prompt offering to continue a saved story bookmark without auto-starting playback. */
@Composable
fun ResumeStorySheet(
    suspended: FollowAlongSession.Suspended,
    onResume: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography
    val totalSteps = suspended.story.chapters.sumOf { ch -> ch.scenes.sumOf { sc -> sc.steps.size } }.coerceAtLeast(1)
    val stepNum = (suspended.state.bookmark.fallbackStepIndex + 1).coerceIn(1, totalSteps)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = SeerahTheme.radius.xl, topEnd = SeerahTheme.radius.xl),
        color = colors.surfaceCard,
        shadowElevation = 8.dp,
        border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SeerahSheetHeader(
                title = stringResource(R.string.story_resume_title),
                closeDescription = stringResource(R.string.action_close),
                onClose = onDismiss,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.s6, vertical = spacing.s3),
                verticalArrangement = Arrangement.spacedBy(spacing.s3),
            ) {
                Text(
                    text = suspended.story.title,
                    style = typography.subtitle,
                    color = colors.textPrimary,
                )
                Text(
                    text = stringResource(
                        R.string.story_resume_subtitle,
                        suspended.story.title,
                        stepNum.toArabicIndicDigits(),
                        totalSteps.toArabicIndicDigits(),
                    ),
                    style = typography.bodySmall,
                    color = colors.textSecondary,
                )
                SeerahPrimaryButton(
                    label = stringResource(R.string.story_resume_action),
                    onClick = onResume,
                    modifier = Modifier.fillMaxWidth(),
                    icon = SeerahIcons.Story,
                )
                SeerahTextButton(
                    label = stringResource(R.string.story_resume_later),
                    onClick = onDismiss,
                )
            }
        }
    }
}
