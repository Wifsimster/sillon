package ovh.battistella.sillon.ui.screens.library

import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ovh.battistella.sillon.R
import ovh.battistella.sillon.ui.components.Load
import ovh.battistella.sillon.ui.components.LoadContent
import ovh.battistella.sillon.ui.components.Message
import ovh.battistella.sillon.ui.components.TileGridSkeleton
import ovh.battistella.sillon.ui.kit.Button
import ovh.battistella.sillon.ui.kit.ButtonVariant
import ovh.battistella.sillon.ui.kit.Dialog

/** The playlists only. The one-tap tiles and the radios live on Listen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsScreen(
    onPlaylist: (String) -> Unit,
    contentPadding: PaddingValues,
    viewModel: PlaylistsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.library_playlists)) },
                actions = { LibraryMenu() },
            )
        },
    ) { padding ->
        LoadContent(state, onRetry = viewModel::load, modifier = Modifier.padding(padding), loading = { TileGridSkeleton(it) }) { playlists ->
            if (playlists.isEmpty()) {
                Message(stringResource(R.string.playlists_empty), Modifier.padding(padding))
            } else {
                TileGrid(
                    tiles = playlists,
                    onClick = onPlaylist,
                    modifier = Modifier.padding(top = padding.calculateTopPadding()),
                    contentPadding = contentPadding,
                )
            }
        }
    }
}

@Composable
fun PlaylistScreen(
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    viewModel: PlaylistViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var deleting by remember { mutableStateOf(false) }
    LaunchedEffect(viewModel) {
        viewModel.problems.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
    TrackCollectionRoute(
        viewModel,
        onBack,
        contentPadding,
        onRemoveTrack = viewModel::remove,
        onDelete = { deleting = true },
    )
    if (deleting) {
        DeletePlaylistDialog(
            title = (state as? Load.Ready)?.value?.title.orEmpty(),
            onDismiss = { deleting = false },
            onDelete = {
                deleting = false
                viewModel.delete(onBack)
            },
        )
    }
}

@Composable
fun FiveStarsScreen(
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    viewModel: FiveStarsViewModel = hiltViewModel(),
) {
    TrackCollectionRoute(viewModel, onBack, contentPadding)
}

@Composable
fun DeletePlaylistDialog(title: String, onDismiss: () -> Unit, onDelete: () -> Unit) {
    Dialog(
        title = stringResource(R.string.playlist_delete_title),
        onDismiss = onDismiss,
        actions = {
            Button(onClick = onDismiss, variant = ButtonVariant.OUTLINE) { Text(stringResource(R.string.together_cancel)) }
            Button(onClick = onDelete, variant = ButtonVariant.DESTRUCTIVE) { Text(stringResource(R.string.playlist_delete_confirm)) }
        },
    ) {
        Text(stringResource(R.string.playlist_delete_body, title))
    }
}
