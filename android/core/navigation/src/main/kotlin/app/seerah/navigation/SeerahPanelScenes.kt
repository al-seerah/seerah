package app.seerah.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import app.seerah.designsystem.SeerahTheme

/** Window width threshold (v1-app-shell-spec "Panels and navigation") switching sheet vs start-edge pane. */
val WIDE_PANEL_BREAKPOINT = 600.dp

/** Start-edge tablet floating panel width from the approved Tablet Penpot boards (`430 px`). */
val TABLET_SIDE_PANE_WIDTH = 430.dp

/** Vertical offset under the tablet header (`24 + 60 + 12 = 96 dp`) from Penpot Tablet boards. */
val TABLET_SIDE_PANE_TOP_OFFSET = 96.dp
val TABLET_SIDE_PANE_MARGIN = 24.dp

/** Maximum fraction of viewport height a compact non-modal sheet may occupy while leaving the map interactive. */
const val COMPACT_SHEET_MAX_HEIGHT_FRACTION = 0.62f

const val TAG_SIDE_PANE = "seerah_side_pane"
const val TAG_BOTTOM_SHEET = "seerah_bottom_sheet"
const val TAG_FULL_READER = "seerah_full_reader"

private const val PANEL_PRESENTATION_KEY = "app.seerah.navigation.panel_presentation"
private val SHEET_SHADOW_ELEVATION = 8.dp
private val SIDE_PANE_SHADOW_ELEVATION = 6.dp

/** How a destination presents on compact windows (`< 600.dp`). Wide windows always use the start-edge pane. */
enum class PanelPresentation {
    /** Non-modal bottom sheet keeping the map above it visible and interactive. */
    SHEET,

    /** Full-screen reader covering the map visually and hiding the underlying map from TalkBack. */
    FULL_READER,
}

/** Builds Navigation 3 entry metadata selecting compact [presentation]. */
fun panelPresentationMetadata(presentation: PanelPresentation): Map<String, Any> =
    mapOf(PANEL_PRESENTATION_KEY to presentation)

internal fun NavEntry<*>.panelPresentation(): PanelPresentation =
    metadata[PANEL_PRESENTATION_KEY] as? PanelPresentation ?: PanelPresentation.SHEET

/** Common interface for adaptive Seerah panel scenes over the persistent map. */
sealed interface SeerahPanelScene : Scene<NavKey> {
    /** True when this panel completely covers the map on screen so TalkBack must hide map markers behind it. */
    val coversMap: Boolean
}

/** Adaptive Navigation 3 [SceneStrategy] rendering panels as a compact sheet/reader or tablet start-edge pane. */
class SeerahPanelSceneStrategy(
    private val isWideWindow: Boolean,
    private val onCoverMapChange: (Boolean) -> Unit = {},
) : SceneStrategy<NavKey> {
    override fun SceneStrategyScope<NavKey>.calculateScene(entries: List<NavEntry<NavKey>>): Scene<NavKey>? =
        selectScene(entries)

    internal fun selectScene(entries: List<NavEntry<NavKey>>): SeerahPanelScene? {
        val topEntry = entries.lastOrNull() ?: return null
        val previous = entries.dropLast(1)
        return if (isWideWindow) {
            SeerahSidePaneScene(
                key = topEntry.contentKey,
                entry = topEntry,
                previousEntries = previous,
                onCoverMapChange = onCoverMapChange,
            )
        } else if (topEntry.panelPresentation() == PanelPresentation.FULL_READER) {
            SeerahFullReaderScene(
                key = topEntry.contentKey,
                entry = topEntry,
                previousEntries = previous,
                onCoverMapChange = onCoverMapChange,
            )
        } else {
            SeerahBottomSheetScene(
                key = topEntry.contentKey,
                entry = topEntry,
                previousEntries = previous,
                onCoverMapChange = onCoverMapChange,
            )
        }
    }
}

private data class SeerahSidePaneScene(
    override val key: Any,
    private val entry: NavEntry<NavKey>,
    override val previousEntries: List<NavEntry<NavKey>>,
    private val onCoverMapChange: (Boolean) -> Unit,
) : SeerahPanelScene {
    override val coversMap: Boolean = false
    override val entries: List<NavEntry<NavKey>> = listOf(entry)

    override val content: @Composable () -> Unit = {
        LaunchedEffect(entry.contentKey) {
            onCoverMapChange(false)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(
                    start = TABLET_SIDE_PANE_MARGIN,
                    top = TABLET_SIDE_PANE_TOP_OFFSET,
                    bottom = TABLET_SIDE_PANE_MARGIN,
                ),
            contentAlignment = Alignment.TopStart,
        ) {
            Surface(
                modifier = Modifier
                    .width(TABLET_SIDE_PANE_WIDTH)
                    .testTag(TAG_SIDE_PANE),
                shape = RoundedCornerShape(SeerahTheme.radius.xl),
                color = SeerahTheme.colors.surfacePage,
                shadowElevation = SIDE_PANE_SHADOW_ELEVATION,
                border = BorderStroke(SeerahTheme.borderWidths.hairline, SeerahTheme.colors.borderSubtle),
            ) {
                entry.Content()
            }
        }
    }
}

private data class SeerahBottomSheetScene(
    override val key: Any,
    private val entry: NavEntry<NavKey>,
    override val previousEntries: List<NavEntry<NavKey>>,
    private val onCoverMapChange: (Boolean) -> Unit,
) : SeerahPanelScene {
    override val coversMap: Boolean = false
    override val entries: List<NavEntry<NavKey>> = listOf(entry)

    override val content: @Composable () -> Unit = {
        LaunchedEffect(entry.contentKey) {
            onCoverMapChange(false)
        }
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val maxSheetHeight = maxHeight * COMPACT_SHEET_MAX_HEIGHT_FRACTION
            val corner = SeerahTheme.radius.xl
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .testTag(TAG_BOTTOM_SHEET),
                shape = RoundedCornerShape(topStart = corner, topEnd = corner),
                color = SeerahTheme.colors.surfacePage,
                shadowElevation = SHEET_SHADOW_ELEVATION,
                border = BorderStroke(SeerahTheme.borderWidths.hairline, SeerahTheme.colors.borderSubtle),
            ) {
                Box(Modifier.navigationBarsPadding()) {
                    entry.Content()
                }
            }
        }
    }
}

private data class SeerahFullReaderScene(
    override val key: Any,
    private val entry: NavEntry<NavKey>,
    override val previousEntries: List<NavEntry<NavKey>>,
    private val onCoverMapChange: (Boolean) -> Unit,
) : SeerahPanelScene {
    override val coversMap: Boolean = true
    override val entries: List<NavEntry<NavKey>> = listOf(entry)

    override val content: @Composable () -> Unit = {
        LaunchedEffect(entry.contentKey) {
            onCoverMapChange(true)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SeerahTheme.colors.surfacePage)
                .safeDrawingPadding()
                .testTag(TAG_FULL_READER),
        ) {
            entry.Content()
        }
    }
}
