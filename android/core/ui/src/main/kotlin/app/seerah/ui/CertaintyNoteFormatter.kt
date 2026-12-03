package app.seerah.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.seerah.designsystem.SeerahInfoBanner
import app.seerah.designsystem.SeerahTheme
import app.seerah.domain.CertaintyNote

private const val TARGET_NAME_SEPARATOR = "، "

/** Maps each resolved [CertaintyNote] to its explicit Arabic disclosure string. */
fun formatCertaintyNote(context: Context, note: CertaintyNote): String = when (note) {
    is CertaintyNote.EndOfYearView ->
        context.getString(R.string.certainty_end_of_year_view, formatHijriYearLabel(context, note.yearPoint))

    is CertaintyNote.DatePrecisionYearOnly ->
        context.getString(R.string.certainty_date_precision_year_only, formatHijriYearLabel(context, note.yearPoint))

    CertaintyNote.DateApproximate ->
        context.getString(R.string.certainty_date_approximate)

    CertaintyNote.DateUnknown ->
        context.getString(R.string.certainty_date_unknown)

    is CertaintyNote.DateDisputeNote ->
        context.getString(R.string.certainty_date_dispute_note, note.note)

    is CertaintyNote.GeneralPlaceSpotUnknown ->
        context.getString(
            R.string.certainty_general_place_spot_unknown,
            note.targetNames.joinToString(TARGET_NAME_SEPARATOR),
        )

    CertaintyNote.ExactSpotUnknownNoMarker ->
        context.getString(R.string.certainty_exact_spot_unknown_no_marker)

    CertaintyNote.OffMapLocation ->
        context.getString(R.string.certainty_off_map_location)

    is CertaintyNote.UndocumentedRouteStationsOnly ->
        context.getString(R.string.certainty_undocumented_route_stations_only)

    is CertaintyNote.EstimatedDistanceKm ->
        context.getString(R.string.certainty_estimated_distance_km, formatArabicDistanceKmNumber(note.distanceKm))

    is CertaintyNote.RouteAccuracyNote ->
        context.getString(R.string.certainty_route_accuracy_note, note.note)
}

/** Composable convenience returning the localized Arabic string for [this] certainty note. */
@Composable
fun CertaintyNote.displayText(): String = formatCertaintyNote(LocalContext.current, this)

/** Displays non-empty [notes] cleanly in RTL Arabic hierarchy. */
@Composable
fun CertaintyNotesList(
    notes: List<CertaintyNote>,
    modifier: Modifier = Modifier,
    highlightFirstAsBanner: Boolean = false,
) {
    if (notes.isEmpty()) return
    val context = LocalContext.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(SeerahTheme.spacing.s2)) {
        notes.forEachIndexed { index, note ->
            val text = formatCertaintyNote(context, note)
            if (highlightFirstAsBanner && index == 0) {
                SeerahInfoBanner(message = text)
            } else {
                Text(
                    text = text,
                    style = SeerahTheme.typography.bodySmall,
                    color = SeerahTheme.colors.textSecondary,
                )
            }
        }
    }
}
