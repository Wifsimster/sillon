package ovh.battistella.sillon.ui.screens.queue

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ovh.battistella.sillon.R
import ovh.battistella.sillon.playback.PlayableTrack
import ovh.battistella.sillon.ui.kit.DropdownMenu
import ovh.battistella.sillon.ui.kit.DropdownMenuItem
import ovh.battistella.sillon.ui.kit.IconButton
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.Separator

/** Queues tracks and says so: the toast is read by TalkBack too. */
@Composable
fun rememberQueueTracks(viewModel: QueueEditViewModel = hiltViewModel()): (QueuePlace, suspend () -> List<PlayableTrack>) -> Unit {
    val context = LocalContext.current
    val next = stringResource(R.string.queue_added_next)
    val end = stringResource(R.string.queue_added)
    return remember(viewModel, next, end) {
        { place: QueuePlace, tracks: suspend () -> List<PlayableTrack> ->
            viewModel.add(place, tracks) {
                Toast.makeText(context, if (place == QueuePlace.NEXT) next else end, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

/** The album's (or playlist's) overflow menu in the top bar. */
@Composable
fun QueueMenuAction(
    onQueue: (QueuePlace) -> Unit,
    onAddToPlaylist: (() -> Unit)? = null,
    onDeletePlaylist: (() -> Unit)? = null,
    viewModel: QueueEditViewModel = hiltViewModel(),
) {
    val canPlayNext by viewModel.canPlayNext.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Lucide.EllipsisVertical, contentDescription = stringResource(R.string.action_more))
        }
        QueueMenu(
            open,
            canPlayNext,
            onDismiss = { open = false },
            onQueue = onQueue,
            onAddToPlaylist = onAddToPlaylist,
            remove = onDeletePlaylist?.let { R.string.playlist_delete to it },
        )
    }
}

/** A track's menu, opened by its button or a long press on its row. */
@Composable
fun TrackQueueMenu(
    onQueue: (QueuePlace) -> Unit,
    onAddToPlaylist: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    viewModel: QueueEditViewModel = hiltViewModel(),
    row: @Composable (openMenu: () -> Unit) -> Unit,
) {
    val canPlayNext by viewModel.canPlayNext.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    Box {
        row { open = true }
        // Under the row's menu button rather than against the other edge of the screen.
        Box(Modifier.align(Alignment.BottomEnd).padding(end = 8.dp)) {
            QueueMenu(
                open,
                canPlayNext,
                onDismiss = { open = false },
                onQueue = onQueue,
                onAddToPlaylist = onAddToPlaylist,
                remove = onRemoveFromPlaylist?.let { R.string.playlist_remove to it },
            )
        }
    }
}

@Composable
private fun QueueMenu(
    open: Boolean,
    canPlayNext: Boolean,
    onDismiss: () -> Unit,
    onQueue: (QueuePlace) -> Unit,
    onAddToPlaylist: (() -> Unit)?,
    remove: Pair<Int, () -> Unit>?,
) {
    DropdownMenu(expanded = open, onDismissRequest = onDismiss) {
        if (canPlayNext) DropdownMenuItem(
            stringResource(R.string.queue_play_next),
            icon = Lucide.ListStart,
            onClick = {
                onDismiss()
                onQueue(QueuePlace.NEXT)
            },
        )
        DropdownMenuItem(
            stringResource(R.string.queue_add),
            icon = Lucide.ListPlus,
            onClick = {
                onDismiss()
                onQueue(QueuePlace.END)
            },
        )
        if (onAddToPlaylist != null) {
            DropdownMenuItem(
                stringResource(R.string.playlist_add),
                icon = Lucide.ListMusic,
                onClick = {
                    onDismiss()
                    onAddToPlaylist()
                },
            )
        }
        if (remove != null) {
            Separator(Modifier.padding(vertical = 4.dp))
            DropdownMenuItem(
                stringResource(remove.first),
                icon = Lucide.Trash2,
                destructive = true,
                onClick = {
                    onDismiss()
                    remove.second()
                },
            )
        }
    }
}
