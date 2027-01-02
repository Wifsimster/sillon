package ovh.battistella.sillon.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import ovh.battistella.sillon.R
import ovh.battistella.sillon.playback.PlayerUiState
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.Spinner

/** What the play button shows. A track that loads can be paused; the spinner waits, so a quick start doesn't flash. */
@Composable
fun PlayPauseIcon(state: PlayerUiState, size: Dp = 20.dp) {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(state.isBuffering) {
        if (state.isBuffering) delay(SLOW_MS)
        slow = state.isBuffering
    }
    val pause = stringResource(R.string.player_pause)
    when {
        state.isBuffering && slow -> Spinner(Modifier.semantics { contentDescription = pause }.size(size))
        state.isPlaying || state.isBuffering -> Icon(Lucide.Pause, pause, Modifier.size(size))
        else -> Icon(Lucide.Play, stringResource(R.string.player_play), Modifier.size(size))
    }
}

private const val SLOW_MS = 400L
