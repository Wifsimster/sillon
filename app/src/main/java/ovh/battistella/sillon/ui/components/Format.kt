package ovh.battistella.sillon.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import ovh.battistella.sillon.R

fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1_000).coerceAtLeast(0)
    val hours = totalSeconds / 3_600
    val minutes = (totalSeconds % 3_600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

/** How long a whole album or playlist plays, or null when its tracks don't say. */
@Composable
fun totalLength(ms: Long): String? {
    val minutes = (ms + 30_000) / 60_000
    return when {
        minutes <= 0 -> null
        minutes < 60 -> stringResource(R.string.length_minutes, minutes)
        else -> stringResource(R.string.length_hours, minutes / 60, minutes % 60)
    }
}
