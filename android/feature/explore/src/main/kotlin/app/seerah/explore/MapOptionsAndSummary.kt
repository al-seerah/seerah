package app.seerah.explore

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.seerah.designsystem.SeerahIcon
import app.seerah.designsystem.SeerahIcons
import app.seerah.designsystem.SeerahListRow
import app.seerah.designsystem.SeerahPrimaryButton
import app.seerah.designsystem.SeerahSecondaryButton
import app.seerah.designsystem.SeerahSheetHeader
import app.seerah.designsystem.SeerahTextButton
import app.seerah.designsystem.SeerahTheme
import app.seerah.designsystem.SeerahToggleRow
import app.seerah.designsystem.SeerahToolbarButton
import app.seerah.model.ContentText
import app.seerah.model.EventKind
import app.seerah.model.SourceWork
import app.seerah.session.StoryReplacePrompt
import app.seerah.ui.SourceCitationText
import app.seerah.ui.formatEndOfYearLabel
import app.seerah.ui.toArabicIndicDigits

private val SHEET_SHADOW = 8.dp
private val MAX_MODAL_HEIGHT = 640.dp

/** Overlay sheet for map layer toggles, event introductions option, and marker legend (`Map / Map options`). */
@Composable
fun MapOptionsSheet(
    state: ExploreUiState,
    onSetEventsVisible: (Boolean) -> Unit,
    onSetPlacesVisible: (Boolean) -> Unit,
    onSetShowIntroductions: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: (() -> Unit)? = null,
) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography
    val corner = SeerahTheme.radius.xl

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = MAX_MODAL_HEIGHT),
            shape = RoundedCornerShape(topStart = corner, topEnd = corner),
            color = colors.surfacePage,
            shadowElevation = SHEET_SHADOW,
            border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
            ) {
                SeerahSheetHeader(
                    title = stringResource(R.string.map_options_title),
                    closeDescription = stringResource(R.string.action_close),
                    onClose = onDismiss,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = spacing.s6, vertical = spacing.s2),
                    verticalArrangement = Arrangement.spacedBy(spacing.s3),
                ) {
                    Text(
                        text = stringResource(R.string.map_options_elements_section),
                        style = typography.supporting,
                        color = colors.textSecondary,
                    )
                    SeerahToggleRow(
                        title = stringResource(R.string.map_options_events_toggle),
                        checked = state.showEventsLayer,
                        onCheckedChange = onSetEventsVisible,
                    )
                    SeerahToggleRow(
                        title = stringResource(R.string.map_options_places_toggle),
                        checked = state.showPlacesLayer,
                        onCheckedChange = onSetPlacesVisible,
                    )
                    if (state.openedEvent != null) {
                        Text(
                            text = state.openedEvent.title,
                            style = typography.supporting,
                            color = colors.textSecondary,
                        )
                        SeerahToggleRow(
                            title = stringResource(R.string.map_options_introductions_toggle),
                            checked = state.showIntroductions,
                            onCheckedChange = onSetShowIntroductions,
                        )
                        Text(
                            text = stringResource(R.string.map_options_introductions_hint),
                            style = typography.supporting,
                            color = colors.textSecondary,
                        )
                    }
                    Text(
                        text = stringResource(R.string.map_options_legend_title),
                        style = typography.supporting,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(top = spacing.s1),
                    )
                    LegendRow(SeerahIcons.Place, stringResource(R.string.map_options_legend_place))
                    LegendRow(SeerahIcons.Station, stringResource(R.string.map_options_legend_station))
                    LegendRow(SeerahIcons.Battle, stringResource(R.string.map_options_legend_battle))
                    LegendRow(SeerahIcons.Landmark, stringResource(R.string.map_options_legend_landmark))
                    LegendRow(SeerahIcons.MapPinUncertain, stringResource(R.string.map_options_legend_approximate))

                    Text(
                        text = stringResource(R.string.map_options_preserve_note),
                        style = typography.supporting,
                        color = colors.textSecondary,
                    )
                    if (onOpenSettings != null) {
                        SeerahListRow(
                            title = stringResource(R.string.map_options_open_settings),
                            leadingIcon = SeerahIcons.Settings,
                            onClick = {
                                onDismiss()
                                onOpenSettings()
                            },
                        )
                    }
                    SeerahPrimaryButton(
                        label = stringResource(R.string.map_options_done),
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(spacing.s2))
                }
            }
        }
    }
}

/** Pull-up year summary sheet (`Map / Home · timeline pulled up (year summary)`). */
@Composable
fun YearSummarySheet(
    summary: YearSummaryData,
    canPrev: Boolean,
    canNext: Boolean,
    onPrevEventYear: () -> Unit,
    onNextEventYear: () -> Unit,
    onOpenEvent: (String) -> Unit,
    onOpenFullYearPage: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography
    val corner = SeerahTheme.radius.xl

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = MAX_MODAL_HEIGHT),
        shape = RoundedCornerShape(topStart = corner, topEnd = corner),
        color = colors.surfacePage,
        shadowElevation = SHEET_SHADOW,
        border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            SeerahSheetHeader(
                title = formatEndOfYearLabel(context, summary.yearPoint),
                closeDescription = stringResource(R.string.action_close),
                onClose = onDismiss,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.s6, vertical = spacing.s2),
                verticalArrangement = Arrangement.spacedBy(spacing.s2),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(
                            R.string.year_summary_counts,
                            summary.events.size.toArabicIndicDigits(),
                            summary.mapChanges.size.toArabicIndicDigits(),
                        ),
                        style = typography.supporting,
                        color = colors.textSecondary,
                    )
                    Row {
                        SeerahToolbarButton(
                            icon = SeerahIcons.Back,
                            contentDescription = stringResource(R.string.explore_prev_event_year_cd),
                            onClick = onPrevEventYear,
                            enabled = canPrev,
                        )
                        SeerahToolbarButton(
                            icon = SeerahIcons.Next,
                            contentDescription = stringResource(R.string.explore_next_event_year_cd),
                            onClick = onNextEventYear,
                            enabled = canNext,
                        )
                    }
                }
                summary.events.forEach { event ->
                    SeerahListRow(
                        title = event.title,
                        subtitle = stringResource(R.string.year_summary_event_here),
                        leadingIcon = if (event.kind == EventKind.MIGRATION) SeerahIcons.Route else SeerahIcons.Book,
                        onClick = { onOpenEvent(event.id) },
                    )
                }
                summary.mapChanges.forEach { change ->
                    SeerahListRow(
                        title = change.label,
                        subtitle = stringResource(R.string.year_summary_map_change),
                        leadingIcon = SeerahIcons.Place,
                        onClick = onOpenFullYearPage,
                    )
                }
                SeerahSecondaryButton(
                    label = stringResource(R.string.year_summary_full_page),
                    onClick = onOpenFullYearPage,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = spacing.s2, bottom = spacing.s3),
                    icon = SeerahIcons.ChevronUp,
                )
            }
        }
    }
}

/** Quran-and-place modal dialog matching Penpot `Map / Verse · Quran and place`. */
@Composable
fun VerseAndPlaceDialog(
    text: ContentText,
    sourceWork: SourceWork?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showExplanation by rememberSaveable(text.id) { mutableStateOf(false) }
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.s5),
            shape = RoundedCornerShape(SeerahTheme.radius.xl),
            color = colors.surfacePage,
            shadowElevation = SHEET_SHADOW,
            border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(spacing.s6),
                verticalArrangement = Arrangement.spacedBy(spacing.s3),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    SeerahToolbarButton(
                        icon = SeerahIcons.Close,
                        contentDescription = stringResource(R.string.action_close),
                        onClick = onDismiss,
                    )
                }
                Text(
                    text = stringResource(R.string.verse_dialog_title),
                    style = typography.subtitle,
                    color = colors.textAccent,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = text.body,
                    style = typography.quranVerse,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.verse_dialog_note),
                    style = typography.bodySmall,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
                val citation = text.source
                if (citation != null) {
                    SourceCitationText(
                        citation = citation,
                        work = sourceWork,
                        includeEdition = true,
                    )
                }
                val explanation = text.explanation
                if (!explanation.isNullOrBlank()) {
                    if (showExplanation) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surfaceSunken, RoundedCornerShape(SeerahTheme.radius.md))
                                .padding(spacing.s4),
                        ) {
                            Text(
                                text = explanation,
                                style = typography.bodySmall,
                                color = colors.textPrimary,
                            )
                        }
                    }
                    SeerahTextButton(
                        label = stringResource(
                            if (showExplanation) {
                                R.string.verse_dialog_hide_explanation
                            } else {
                                R.string.verse_dialog_show_explanation
                            },
                        ),
                        onClick = { showExplanation = !showExplanation },
                    )
                }
            }
        }
    }
}

/** Confirmation dialog when starting a new story would replace a saved different-story bookmark (D11). */
@Composable
fun StoryReplaceDialog(prompt: StoryReplacePrompt, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.explore_replace_story_title),
                style = SeerahTheme.typography.subtitle,
                color = SeerahTheme.colors.textPrimary,
            )
        },
        text = {
            Text(
                text = stringResource(
                    R.string.explore_replace_story_body,
                    prompt.currentStoryTitle,
                    prompt.nextStoryTitle,
                ),
                style = SeerahTheme.typography.body,
                color = SeerahTheme.colors.textSecondary,
            )
        },
        confirmButton = {
            SeerahPrimaryButton(
                label = stringResource(R.string.explore_replace_story_confirm),
                onClick = onConfirm,
            )
        },
        dismissButton = {
            SeerahTextButton(
                label = stringResource(R.string.explore_cancel),
                onClick = onDismiss,
            )
        },
        containerColor = SeerahTheme.colors.surfacePage,
    )
}

@Composable
private fun LegendRow(icon: SeerahIcons, label: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(SeerahTheme.spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SeerahIcon(icon, contentDescription = null, tint = SeerahTheme.colors.iconPrimary)
        Text(
            text = label,
            style = SeerahTheme.typography.bodySmall,
            color = SeerahTheme.colors.textPrimary,
        )
    }
}
