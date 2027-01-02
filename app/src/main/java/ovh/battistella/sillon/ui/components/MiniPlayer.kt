package ovh.battistella.sillon.ui.components

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ovh.battistella.sillon.R
import ovh.battistella.sillon.playback.PlayerUiState
import ovh.battistella.sillon.ui.kit.Card
import ovh.battistella.sillon.ui.kit.IconButton
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.Progress

@Composable
fun MiniPlayer(
    state: PlayerUiState,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    onPrevious: (() -> Unit)? = null,
) {
    val openLabel = stringResource(R.string.player_open)
    val skip = rememberSwipe(Orientation.Horizontal, onBackward = onNext.takeIf { state.hasNext }, onForward = onPrevious)
    val open = rememberSwipe(Orientation.Vertical, onBackward = onOpen, threshold = 32.dp)
    Card(modifier.fillMaxWidth().then(skip.drag).then(open.drag), onClick = onOpen, onClickLabel = openLabel, shape = MaterialTheme.shapes.medium) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(state.artworkUri, Modifier.size(44.dp), cornerRadius = 6.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).clipToBounds().then(skip.shift)) {
                Text(state.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    state.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onPlayPause) {
                PlayPauseIcon(state)
            }
            IconButton(onClick = onNext, enabled = state.hasNext) {
                Icon(Lucide.SkipForward, stringResource(R.string.player_next))
            }
        }
        Progress(
            progress = {
                if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
            },
            modifier = Modifier.fillMaxWidth().height(2.dp),
        )
    }
}
