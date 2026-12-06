package app.seerah.designsystem

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource

/** Icons from Penpot, drawn in their intended RTL orientation. */
enum class SeerahIcons(internal val drawable: Int) {
    Book(R.drawable.ic_book),
    Search(R.drawable.ic_search),
    Layers(R.drawable.ic_layers),
    Place(R.drawable.ic_place),
    Route(R.drawable.ic_route),
    Compass(R.drawable.ic_compass),
    Back(R.drawable.ic_back),
    Next(R.drawable.ic_next),
    Close(R.drawable.ic_close),
    Battle(R.drawable.ic_battle),
    Download(R.drawable.ic_download),
    Settings(R.drawable.ic_settings),
    Copy(R.drawable.ic_copy),
    Share(R.drawable.ic_share),
    Down(R.drawable.ic_down),
    ChevronUp(R.drawable.ic_chevron_up),
    ChevronForward(R.drawable.ic_chevron_forward),
    Minus(R.drawable.ic_minus),
    Check(R.drawable.ic_check),
    Moon(R.drawable.ic_moon),
    Sun(R.drawable.ic_sun),
    Refresh(R.drawable.ic_refresh),
    Info(R.drawable.ic_info),
    Device(R.drawable.ic_device),
    TextSize(R.drawable.ic_text_size),
    Station(R.drawable.ic_station),
    MapPinUncertain(R.drawable.ic_map_pin_uncertain),
    Landmark(R.drawable.ic_landmark),
    Story(R.drawable.ic_story),
    Feedback(R.drawable.ic_feedback),
}

/** Draws [icon] in [tint]. Pass a null [contentDescription] for decorative icons. */
@Composable
fun SeerahIcon(
    icon: SeerahIcons,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = SeerahTheme.colors.iconPrimary,
) {
    Icon(
        painter = painterResource(icon.drawable),
        contentDescription = contentDescription,
        modifier = modifier.size(SeerahTheme.sizes.icon),
        tint = tint,
    )
}
