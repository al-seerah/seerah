package app.seerah.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

private const val TITLE = "عنوان"
private const val SUBTITLE = "وصف مختصر"
private const val BODY = "نص تجريبي"
private const val ACTION = "اختيار"
private const val BACK = "رجوع"
private const val CLOSE = "إغلاق"
private const val PREVIOUS = "السابق"
private const val NEXT = "التالي"
private const val EMPTY = "اكتب نصًا"
private const val FIELD = "حقل النص"
private const val READ = "قراءة النص"

internal const val BUTTON_PRESS_TAG = "primary-press"
internal const val ROW_PRESS_TAG = "row-press"
internal const val FIELD_FOCUS_TAG = "field-focus"
internal const val GALLERY_END_TAG = "gallery-end"

private val noAction: () -> Unit = {}
private val ignoreToggle: (Boolean) -> Unit = {}

@Composable
internal fun IconGallery() {
    val spacing = SeerahTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
        for (row in SeerahIcons.entries.chunked(4)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.s1)) {
                for (icon in row) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(spacing.s1),
                    ) {
                        SeerahIcon(icon, contentDescription = null)
                        SpecimenCaption(icon.name)
                    }
                }
                repeat(4 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
internal fun ButtonGallery() {
    val spacing = SeerahTheme.spacing
    Column(Modifier.padding(horizontal = spacing.s5), verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s2), verticalAlignment = Alignment.CenterVertically) {
            SeerahIconButton(SeerahIcons.Book, ACTION, noAction)
            SeerahIconButton(SeerahIcons.Search, ACTION, noAction, enabled = false)
            SeerahStoryProgressButton(0f, ACTION, noAction)
            SeerahStoryProgressButton(0.4f, ACTION, noAction)
            SeerahIndexWithStoryProgressButton(0.75f, ACTION, noAction)
            SeerahIndexWithStoryProgressButton(1f, ACTION, noAction, enabled = false)
        }
        SeerahPrimaryButton(
            ACTION,
            noAction,
            Modifier.fillMaxWidth().testTag(BUTTON_PRESS_TAG),
            icon = SeerahIcons.Place,
        )
        SeerahSecondaryButton(ACTION, noAction, Modifier.fillMaxWidth(), icon = SeerahIcons.Book)
        SeerahPrimaryButton(ACTION, noAction, Modifier.fillMaxWidth(), enabled = false)
        SeerahSecondaryButton(ACTION, noAction, Modifier.fillMaxWidth(), enabled = false)
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s2)) {
            SeerahTextButton(ACTION, noAction)
            SeerahTextButton(ACTION, noAction, enabled = false)
        }
    }
}

@Composable
internal fun RowGallery() {
    Column {
        SeerahListRow(TITLE, noAction, Modifier.testTag(ROW_PRESS_TAG), subtitle = SUBTITLE)
        SeerahListRow(TITLE, noAction)
        Column(Modifier.selectableGroup()) {
            SeerahOptionRow(TITLE, true, noAction, subtitle = SUBTITLE)
            SeerahOptionRow(TITLE, false, noAction, subtitle = SUBTITLE)
        }
        SeerahToggleRow(TITLE, true, ignoreToggle)
        SeerahToggleRow(TITLE, false, ignoreToggle, enabled = false)
        SeerahListRow(TITLE, noAction, subtitle = SUBTITLE, leadingIcon = SeerahIcons.Book)
        SeerahListRow(TITLE, noAction, subtitle = SUBTITLE, enabled = false)
    }
}

@Composable
internal fun ReaderGallery() {
    val spacing = SeerahTheme.spacing
    val colors = SeerahTheme.colors
    val type = SeerahTheme.typography
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
        SeerahExcerptBadge(SUBTITLE)
        SeerahUncertainPlaceBadge(SUBTITLE)
        SeerahReaderSource(TITLE, BODY, reference = SUBTITLE)
        SeerahFullNarrationLink(READ, noAction)
        SeerahFullNarrationLink(READ, noAction, enabled = false)
        SeerahExpandableSection(TITLE, false, "مغلق", ignoreToggle) {
            Text(BODY, color = colors.textSecondary, style = type.body)
        }
        SeerahExpandableSection(TITLE, true, "مفتوح", ignoreToggle) {
            Text(TITLE, color = colors.textPrimary, style = type.label)
            Text("$BODY $BODY $BODY", color = colors.textSecondary, style = type.body)
        }
        SeerahExpandableSection(TITLE, false, "مغلق", ignoreToggle, enabled = false) {}
    }
}

@Composable
internal fun BarGallery() {
    val spacing = SeerahTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
        SeerahScreenTopBar(TITLE, BACK, noAction)
        SeerahReaderTopBar(SUBTITLE, BACK, noAction) {
            SeerahToolbarButton(SeerahIcons.Copy, "نسخ", noAction)
            SeerahToolbarButton(SeerahIcons.Share, "مشاركة", noAction)
            SeerahToolbarButton(SeerahIcons.TextSize, "حجم النص", noAction)
        }
        SeerahSheetHeader(TITLE, CLOSE, noAction)
        SeerahReaderStepBar("٢ من ٤", PREVIOUS, NEXT, noAction, noAction, previousEnabled = false)
    }
}

@Composable
internal fun InputGallery() {
    val spacing = SeerahTheme.spacing
    val descriptions = listOf("صغير", "عادي", "كبير", "أكبر")
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s3)) {
            SeerahSwitch(true, TITLE, ignoreToggle)
            SeerahSwitch(false, TITLE, ignoreToggle)
            SeerahSwitch(true, TITLE, ignoreToggle, enabled = false)
            SeerahSwitch(false, TITLE, ignoreToggle, enabled = false)
        }
        SeerahMultilineField(rememberTextFieldState(), EMPTY, FIELD, Modifier.testTag(FIELD_FOCUS_TAG))
        SeerahMultilineField(rememberTextFieldState("$BODY\n$BODY"), EMPTY, FIELD)
        SeerahMultilineField(rememberTextFieldState(BODY), EMPTY, FIELD, enabled = false)
        SeerahProgressBar(0.55f)
        SeerahTextSizeControl("أ", descriptions, 1, {})
        SeerahTextSizeControl("أ", descriptions, 3, {}, enabled = false)
    }
}

@Composable
internal fun CardGallery() {
    Column(verticalArrangement = Arrangement.spacedBy(SeerahTheme.spacing.s4)) {
        SeerahEventCompactCard(TITLE, SUBTITLE, SeerahIcons.Book, noAction)
        SeerahSituationCard(TITLE, SUBTITLE, "$BODY $BODY", READ, noAction, uncertainPlaceLabel = SUBTITLE)
        SeerahInfoBanner("$BODY $BODY")
        SeerahLayerHiddenBanner(BODY, ACTION, noAction)
        SeerahLayerHiddenBanner(BODY, ACTION, noAction, actionEnabled = false)
    }
}

@Composable
internal fun OverlayGallery() {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
        Text("تحميل", style = SeerahTheme.typography.label, color = colors.textPrimary)
        SeerahReaderLoadingSkeleton(TITLE)
        Text("طبقة", style = SeerahTheme.typography.label, color = colors.textPrimary)
        Box(Modifier.fillMaxWidth().height(spacing.s8).background(colors.surfaceSelected)) {
            SeerahScrim(Modifier.matchParentSize())
        }
        Text("تدرّج", style = SeerahTheme.typography.label, color = colors.textPrimary)
        Box(Modifier.fillMaxWidth().background(colors.surfaceSelected)) {
            SeerahScrollFade()
        }
    }
}
