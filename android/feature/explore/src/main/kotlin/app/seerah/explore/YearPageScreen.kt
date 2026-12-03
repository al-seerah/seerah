package app.seerah.explore

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.seerah.designsystem.SeerahEventCompactCard
import app.seerah.designsystem.SeerahIcons
import app.seerah.designsystem.SeerahListRow
import app.seerah.designsystem.SeerahOptionRow
import app.seerah.designsystem.SeerahPrimaryButton
import app.seerah.designsystem.SeerahScreenTopBar
import app.seerah.designsystem.SeerahSecondaryButton
import app.seerah.designsystem.SeerahTextButton
import app.seerah.designsystem.SeerahTheme
import app.seerah.domain.YearBucket
import app.seerah.model.CalendarAxis
import app.seerah.model.ExplorationCorpus
import app.seerah.model.Phase
import app.seerah.model.TimelinePoint
import app.seerah.ui.formatEndOfYearLabel
import app.seerah.ui.formatHijriYearLabel
import app.seerah.ui.formatHistoricalDate
import app.seerah.ui.toArabicIndicDigits

private val STATS_CARD_PADDING = 12.dp
private val JUMP_ROW_HEIGHT = 48.dp

/** Full-year inspection panel showing events, map changes, and unlocated items (Penpot `Year / Year page`). */
@Composable
fun YearPageScreen(
    year: Int,
    corpus: ExplorationCorpus?,
    onBack: () -> Unit,
    onChangeYear: () -> Unit,
    onOpenEvent: (String) -> Unit,
    onShowYearOnMap: (TimelinePoint) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val point = TimelinePoint.fromContinuousYear(year)
    val summary = corpus?.let { YearChangesResolver.resolve(it, point) }
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfacePage),
    ) {
        SeerahScreenTopBar(
            title = stringResource(R.string.year_page_title),
            backDescription = stringResource(R.string.action_back),
            onBack = onBack,
            actions = {
                SeerahTextButton(
                    label = stringResource(R.string.year_page_change_year),
                    onClick = onChangeYear,
                )
            },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.s6, vertical = spacing.s2),
            verticalArrangement = Arrangement.spacedBy(spacing.s4),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.s1),
            ) {
                val phaseTitle = summary?.phaseTitle
                if (!phaseTitle.isNullOrBlank()) {
                    Text(
                        text = phaseTitle,
                        style = typography.supporting,
                        color = colors.textAccent,
                    )
                }
                Text(
                    text = formatHijriYearLabel(context, point),
                    style = typography.headline,
                    color = colors.textPrimary,
                )
                Text(
                    text = stringResource(R.string.year_page_end_of_year_note),
                    style = typography.supporting,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }

            if (summary != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(SeerahTheme.radius.lg),
                    color = colors.surfaceCard,
                    border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(STATS_CARD_PADDING),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        YearStatCell(
                            value = summary.events.size.toArabicIndicDigits(),
                            label = stringResource(R.string.year_page_stat_events),
                        )
                        YearStatCell(
                            value = summary.mapChanges.size.toArabicIndicDigits(),
                            label = stringResource(R.string.year_page_stat_map_changes),
                        )
                        YearStatCell(
                            value = summary.unlocatedEvents.size.toArabicIndicDigits(),
                            label = stringResource(R.string.year_page_stat_unlocated),
                        )
                    }
                }

                if (summary.events.isNotEmpty()) {
                    YearSectionHeader(
                        title = stringResource(R.string.year_page_section_events),
                        count = summary.events.size.toArabicIndicDigits(),
                    )
                    summary.events.forEach { event ->
                        SeerahEventCompactCard(
                            title = event.title,
                            metadata = formatHistoricalDate(context, event.date),
                            icon = eventIcon(event.kind),
                            onClick = { onOpenEvent(event.id) },
                        )
                    }
                }

                if (summary.mapChanges.isNotEmpty()) {
                    YearSectionHeader(
                        title = stringResource(R.string.year_page_section_map_changes),
                        count = summary.mapChanges.size.toArabicIndicDigits(),
                    )
                    summary.mapChanges.forEach { change ->
                        val subtitle = when (change) {
                            is YearMapChange.PlaceRenamed -> stringResource(R.string.year_page_place_rename_subtitle)

                            is YearMapChange.PlaceAppeared -> stringResource(
                                R.string.year_page_landmark_appeared_subtitle,
                            )

                            is YearMapChange.AreaChanged -> stringResource(R.string.year_page_area_changed_subtitle)
                        }
                        SeerahListRow(
                            title = change.label,
                            subtitle = subtitle,
                            leadingIcon = if (change is YearMapChange.PlaceAppeared) {
                                SeerahIcons.Landmark
                            } else {
                                SeerahIcons.Place
                            },
                            onClick = { onShowYearOnMap(point) },
                        )
                    }
                }

                if (summary.unlocatedEvents.isNotEmpty()) {
                    YearSectionHeader(
                        title = stringResource(R.string.year_page_section_other),
                        count = summary.unlocatedEvents.size.toArabicIndicDigits(),
                    )
                    summary.unlocatedEvents.forEach { event ->
                        SeerahListRow(
                            title = event.title,
                            subtitle = stringResource(R.string.year_page_unlocated_subtitle),
                            leadingIcon = SeerahIcons.MapPinUncertain,
                            onClick = { onOpenEvent(event.id) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(spacing.s2))
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.surfaceCard,
            border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.s6, vertical = spacing.s3),
            ) {
                SeerahPrimaryButton(
                    label = stringResource(R.string.year_page_show_on_map),
                    onClick = { onShowYearOnMap(point) },
                    modifier = Modifier.fillMaxWidth(),
                    icon = SeerahIcons.Place,
                )
            }
        }
    }
}

/** Year selection screen supporting direct year/era entry and grouped phase rows (Penpot `Year / Year picker`). */
@Composable
fun YearPickerContent(
    buckets: List<YearBucket>,
    corpus: ExplorationCorpus?,
    selectedTime: TimelinePoint?,
    onBack: () -> Unit,
    onSelectYear: (TimelinePoint) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography

    val jumpState = rememberTextFieldState()
    var selectedAxis by rememberSaveable {
        mutableStateOf(selectedTime?.axis ?: CalendarAxis.HIJRI)
    }

    val targetJumpPoint = parseYearNumber(jumpState.text.toString())?.let { yearNum ->
        val candidate = TimelinePoint(axis = selectedAxis, year = yearNum)
        buckets.firstOrNull { it.yearPoint.continuousYear == candidate.continuousYear }?.yearPoint
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfacePage),
    ) {
        SeerahScreenTopBar(
            title = stringResource(R.string.year_picker_title),
            backDescription = stringResource(R.string.action_back),
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.s6, vertical = spacing.s2),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(JUMP_ROW_HEIGHT)
                    .background(colors.surfaceSunken, RoundedCornerShape(SeerahTheme.radius.md))
                    .border(
                        SeerahTheme.borderWidths.hairline,
                        colors.borderSubtle,
                        RoundedCornerShape(SeerahTheme.radius.md),
                    )
                    .padding(horizontal = spacing.s3),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.s2),
            ) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (jumpState.text.isEmpty()) {
                        Text(
                            text = stringResource(R.string.year_picker_jump_placeholder),
                            style = typography.body,
                            color = colors.textMuted,
                        )
                    }
                    BasicTextField(
                        state = jumpState,
                        inputTransformation = InputTransformation.maxLengthReject(4),
                        lineLimits = TextFieldLineLimits.SingleLine,
                        textStyle = typography.body.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.focus),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Go,
                        ),
                        onKeyboardAction = { targetJumpPoint?.let(onSelectYear) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                EraTogglePill(
                    selectedAxis = selectedAxis,
                    onSelectAxis = { selectedAxis = it },
                )

                if (targetJumpPoint != null) {
                    SeerahTextButton(
                        label = stringResource(R.string.year_picker_jump_go),
                        onClick = { onSelectYear(targetJumpPoint) },
                    )
                }
            }

            Text(
                text = stringResource(R.string.year_picker_hint),
                style = typography.supporting,
                color = colors.textSecondary,
            )

            val grouped = groupBucketsByPhase(buckets, corpus)
            grouped.forEach { (phase, phaseBuckets) ->
                if (phase != null) {
                    val rangeStart = formatHijriYearLabel(context, phaseBuckets.first().yearPoint)
                    val rangeEnd = formatHijriYearLabel(context, phaseBuckets.last().yearPoint)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = spacing.s2),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(text = phase.title, style = typography.label, color = colors.textAccent)
                        Text(text = "$rangeStart – $rangeEnd", style = typography.supporting, color = colors.textMuted)
                    }
                }
                phaseBuckets.forEach { bucket ->
                    val eventsInYear = corpus?.events?.filter {
                        it.date.timelinePointOrNull?.continuousYear == bucket.yearPoint.continuousYear
                    }.orEmpty()
                    val subtitle = if (eventsInYear.isEmpty()) {
                        stringResource(R.string.year_picker_empty_subtitle)
                    } else {
                        eventsInYear.joinToString(" · ") { it.title }
                    }
                    val isSelected = selectedTime?.continuousYear == bucket.yearPoint.continuousYear
                    SeerahOptionRow(
                        title = formatEndOfYearLabel(context, bucket.yearPoint),
                        subtitle = subtitle,
                        selected = isSelected,
                        onClick = { onSelectYear(bucket.yearPoint) },
                    )
                }
            }

            Text(
                text = stringResource(R.string.year_picker_footer_note),
                style = typography.supporting,
                color = colors.textSecondary,
                modifier = Modifier.padding(vertical = spacing.s2),
            )
        }
    }
}

@Composable
private fun EraTogglePill(selectedAxis: CalendarAxis, onSelectAxis: (CalendarAxis) -> Unit) {
    val colors = SeerahTheme.colors
    val shape = RoundedCornerShape(SeerahTheme.radius.sm)
    Row(
        modifier = Modifier
            .background(colors.surfaceCard, shape)
            .border(SeerahTheme.borderWidths.hairline, colors.borderSubtle, shape)
            .selectableGroup()
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        EraChip(
            label = stringResource(R.string.year_picker_era_hijri),
            selected = selectedAxis == CalendarAxis.HIJRI,
            onClick = { onSelectAxis(CalendarAxis.HIJRI) },
        )
        EraChip(
            label = stringResource(R.string.year_picker_era_pre_hijra),
            selected = selectedAxis == CalendarAxis.PRE_HIJRA,
            onClick = { onSelectAxis(CalendarAxis.PRE_HIJRA) },
        )
    }
}

@Composable
private fun EraChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = SeerahTheme.colors
    val shape = RoundedCornerShape(SeerahTheme.radius.sm)
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 36.dp, minHeight = 32.dp)
            .background(if (selected) colors.textPrimary else colors.surfaceCard, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = SeerahTheme.typography.supporting,
            color = if (selected) colors.surfacePage else colors.textSecondary,
        )
    }
}

@Composable
private fun YearStatCell(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, style = SeerahTheme.typography.subtitle, color = SeerahTheme.colors.textPrimary)
        Text(text = label, style = SeerahTheme.typography.supporting, color = SeerahTheme.colors.textSecondary)
    }
}

@Composable
private fun YearSectionHeader(title: String, count: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = SeerahTheme.typography.subtitle, color = SeerahTheme.colors.textPrimary)
        Text(text = count, style = SeerahTheme.typography.supporting, color = SeerahTheme.colors.textSecondary)
    }
}

internal fun parseYearNumber(raw: String): Int? {
    val normalized = raw.trim().map { ch ->
        when (ch) {
            in '0'..'9' -> ch
            in '\u0660'..'\u0669' -> ('0'.code + (ch.code - 0x0660)).toChar()
            else -> ' '
        }
    }.joinToString("").trim()
    return normalized.toIntOrNull()?.takeIf { it >= 1 }
}

private fun groupBucketsByPhase(
    buckets: List<YearBucket>,
    corpus: ExplorationCorpus?,
): List<Pair<Phase?, List<YearBucket>>> {
    if (corpus == null || buckets.isEmpty()) return listOf(null to buckets)
    val phasesById = corpus.phases.associateBy { it.id }
    val yearToPhase = mutableMapOf<Int, Phase>()
    for (event in corpus.events) {
        val cYear = event.date.timelinePointOrNull?.continuousYear ?: continue
        val phase = phasesById[event.phaseId] ?: continue
        yearToPhase.putIfAbsent(cYear, phase)
    }
    var lastPhase: Phase? = corpus.phases.minByOrNull { it.order }
    val groups = mutableListOf<Pair<Phase?, MutableList<YearBucket>>>()
    for (bucket in buckets) {
        val phase = yearToPhase[bucket.yearPoint.continuousYear] ?: lastPhase
        lastPhase = phase
        val tail = groups.lastOrNull()
        if (tail != null && tail.first?.id == phase?.id) {
            tail.second += bucket
        } else {
            groups += phase to mutableListOf(bucket)
        }
    }
    return groups.map { it.first to it.second }
}
