package app.seerah.explore

import android.provider.Settings
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.res.ResourcesCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.seerah.designsystem.R as DesignR
import app.seerah.designsystem.SeerahTheme
import app.seerah.map.MapColours
import app.seerah.map.MapSceneStyle
import app.seerah.map.SeerahMap
import app.seerah.map.ZoomRange
import app.seerah.map.toStyleSpec
import app.seerah.model.TimelinePoint

private const val RELIEF_FADE_START_ZOOM = 3.0
private const val RELIEF_FADE_END_ZOOM = 9.0

/** Connects [ExploreViewModel] to [ExploreScreen] and hosts the one live [SeerahMap] instance. */
@Composable
fun ExploreRoute(
    isWideWindow: Boolean,
    onOpenIndex: () -> Unit,
    onOpenStory: () -> Unit,
    onOpenYearPage: (TimelinePoint) -> Unit,
    onOpenReaderSituation: (String, String?) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: (() -> Unit)? = null,
    onOpenUpdates: (() -> Unit)? = null,
    viewModel: ExploreViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = SeerahTheme.colors

    val reducedMotion = remember(context) {
        try {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        } catch (_: Exception) {
            false
        }
    }
    LaunchedEffect(reducedMotion) {
        viewModel.onSetReducedMotion(reducedMotion)
    }

    val placeTypeface = remember(context) {
        ResourcesCompat.getFont(context, DesignR.font.ibm_plex_sans_arabic_semibold)
    }
    val regionTypeface = remember(context) {
        ResourcesCompat.getFont(context, DesignR.font.amiri_bold)
    }

    val mapColours = remember(colors) {
        MapColours(
            sea = colors.mapWater.toArgb(),
            land = colors.surfaceBase.toArgb(),
            coast = colors.borderSubtle.toArgb(),
            ink = colors.mapLabelPlace.toArgb(),
        )
    }
    val sceneStyle = remember(colors, placeTypeface, regionTypeface) {
        MapSceneStyle(
            markerSurface = colors.markerSurface.toArgb(),
            markerIcon = colors.markerIcon.toArgb(),
            markerSelected = colors.markerSelected.toArgb(),
            borderSubtle = colors.borderSubtle.toArgb(),
            routeColor = colors.mapRoute.toArgb(),
            areaTint = colors.textAccent.toArgb(),
            placeLabelColor = colors.mapLabelPlace.toArgb(),
            placeLabelHaloColor = colors.surfaceCard.toArgb(),
            regionLabelColor = colors.mapLabelRegion.toArgb(),
            ghostLabelColor = colors.textMuted.toArgb(),
            generalAreaColor = colors.accentMark.toArgb(),
            highlightedForegroundColor = colors.textOnAccent.toArgb(),
            eventLabelBackground = colors.surfaceCard.toArgb(),
            placeTypeface = placeTypeface,
            regionTypeface = regionTypeface,
        )
    }

    val callbacks = remember(
        viewModel,
        onOpenIndex,
        onOpenStory,
        onOpenYearPage,
        onOpenReaderSituation,
    ) {
        ExploreCallbacks(
            onOpenIndex = onOpenIndex,
            onOpenStory = onOpenStory,
            onOpenEvent = viewModel::onOpenEvent,
            onOpenYearPage = onOpenYearPage,
            onOpenReaderSituation = onOpenReaderSituation,
            onPickTime = viewModel::onPickTime,
            onJumpPrevEventYear = viewModel::onJumpPreviousEventYear,
            onJumpNextEventYear = viewModel::onJumpNextEventYear,
            onResetNorth = viewModel::onResetNorth,
            onFocusEventArea = viewModel::onFocusEventArea,
            onSetEventsLayerVisible = viewModel::onSetEventsLayerVisible,
            onSetPlacesLayerVisible = viewModel::onSetPlacesLayerVisible,
            onSetShowIntroductions = viewModel::onSetShowIntroductions,
            onOpenMapOptions = viewModel::onSetMapOptionsOpen,
            onOpenYearSummary = viewModel::onSetYearSummaryOpen,
            onOpenYearPicker = viewModel::onSetYearPickerOpen,
            onExploreSituations = viewModel::onSetExploringSituationsEventId,
            onOpenVerseDialog = viewModel::onSetVerseDialogTextId,
            onConfirmReplaceStory = viewModel::onConfirmReplaceStory,
            onDismissReplaceStory = viewModel::onDismissReplaceStory,
            onNextStoryStep = viewModel::onNextStoryStep,
            onPreviousStoryStep = viewModel::onPreviousStoryStep,
            onPauseStoryByExploring = viewModel::onPauseStoryByExploring,
            onReturnToStory = viewModel::onReturnToStory,
            onExitStory = viewModel::onExitStory,
            onResumeStoryOnLaunch = viewModel::onResumeStoryOnLaunch,
            onDismissResumeOffer = viewModel::onDismissResumeOffer,
            onDismissContentUpdatedNotice = viewModel::onDismissContentUpdatedNotice,
            onRetryUserData = viewModel::onRetryUserData,
            onContinueWithoutSavedSession = viewModel::onContinueWithoutSavedSession,
            onViewportPaddingChange = viewModel::onViewportPaddingChange,
            onOpenSettings = onOpenSettings,
            onOpenUpdates = onOpenUpdates,
        )
    }

    ExploreScreen(
        state = state,
        isWideWindow = isWideWindow,
        callbacks = callbacks,
        mapSlot = {
            val active = state.activeMap
            if (active != null) {
                SeerahMap(
                    files = active.files,
                    style = active.metadata.toStyleSpec(
                        colours = mapColours,
                        reliefFade = ZoomRange(RELIEF_FADE_START_ZOOM, RELIEF_FADE_END_ZOOM),
                    ),
                    limits = active.limits,
                    modifier = Modifier.fillMaxSize(),
                    scene = state.mapScene,
                    sceneStyle = sceneStyle,
                    cameraRequests = viewModel.cameraRequests,
                    onTap = viewModel::onMapTap,
                    onCameraChange = viewModel::onCameraChange,
                )
            }
        },
        modifier = modifier,
    )
}
