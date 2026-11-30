package app.seerah

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import app.seerah.designsystem.SeerahTheme
import app.seerah.startup.StartupRoute
import app.seerah.startup.StartupUiState

/**
 * Root of the UI. For now it shows the startup state of the installed packages; the app shell (the map with panels
 * over it, ADR 0003) replaces it as the features land.
 */
@Composable
fun SeerahApp(modifier: Modifier = Modifier, previewControls: (@Composable (StartupUiState) -> Unit)? = null) {
    RightToLeft {
        SeerahTheme {
            StartupRoute(modifier, previewControls = previewControls)
        }
    }
}

/**
 * Lays out [content] right to left whatever the device language, because the app is
 * Arabic only (ADR 0003).
 */
@Composable
fun RightToLeft(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content)
}
