package ovh.battistella.sillon.ui.screens.playlist

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ovh.battistella.sillon.R
import ovh.battistella.sillon.data.repository.PlexRepository
import ovh.battistella.sillon.ui.components.Artwork
import ovh.battistella.sillon.ui.components.Load
import ovh.battistella.sillon.ui.components.toFailed
import ovh.battistella.sillon.ui.kit.Button
import ovh.battistella.sillon.ui.kit.ButtonVariant
import ovh.battistella.sillon.ui.kit.Input
import ovh.battistella.sillon.ui.kit.Item
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.Spinner
import ovh.battistella.sillon.ui.screens.library.TILE_ART_PX
import ovh.battistella.sillon.ui.screens.library.TileUi
import javax.inject.Inject

@HiltViewModel
class PlaylistPickerViewModel @Inject constructor(
    private val repository: PlexRepository,
) : ViewModel() {
    private val _playlists = MutableStateFlow<Load<List<TileUi>>>(Load.Loading)
    val playlists = _playlists.asStateFlow()

    private val _saving = MutableStateFlow(false)
    val saving = _saving.asStateFlow()

    fun load() {
        _playlists.value = Load.Loading
        viewModelScope.launch {
            _playlists.value = runCatching {
                val server = repository.endpoint()
                Load.Ready(
                    repository.playlists().filterNot { it.isSmartPlaylist }.map {
                        TileUi(it.ratingKey, it.title, null, repository.artworkUrl(server, it.artwork, TILE_ART_PX), it.leafCount)
                    },
                )
            }.getOrElse {
                if (it is CancellationException) throw it
                it.toFailed()
            }
        }
    }

    fun add(playlist: TileUi, trackKeys: List<String>, onDone: (Boolean) -> Unit) =
        save(onDone) { repository.addToPlaylist(playlist.key, trackKeys) }

    fun create(title: String, trackKeys: List<String>, onDone: (Boolean) -> Unit) =
        save(onDone) { repository.createPlaylist(title.trim(), trackKeys) }

    private fun save(onDone: (Boolean) -> Unit, change: suspend () -> Unit) {
        if (_saving.value) return
        _saving.value = true
        viewModelScope.launch {
            val done = try {
                change()
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            } finally {
                _saving.value = false
            }
            onDone(done)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistPicker(trackKeys: List<String>, onDismiss: () -> Unit, viewModel: PlaylistPickerViewModel = hiltViewModel()) {
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) { viewModel.load() }
    fun done(title: String): (Boolean) -> Unit = { worked ->
        val text = if (worked) context.getString(R.string.playlist_added, title) else context.getString(R.string.playlist_failed)
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        if (worked) onDismiss()
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        PlaylistPickerContent(
            playlists = playlists,
            saving = saving,
            onRetry = viewModel::load,
            onPick = { viewModel.add(it, trackKeys, done(it.title)) },
            onCreate = { viewModel.create(it, trackKeys, done(it.trim())) },
        )
    }
}

@Composable
fun PlaylistPickerContent(
    playlists: Load<List<TileUi>>,
    saving: Boolean,
    onRetry: () -> Unit,
    onPick: (TileUi) -> Unit,
    onCreate: (String) -> Unit,
) {
    var naming by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(bottom = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.playlist_add),
                Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            if (saving) Spinner(Modifier.size(18.dp))
        }
        if (naming) {
            NewPlaylist(saving, onCreate)
        } else {
            Item(
                title = { Text(stringResource(R.string.playlist_new)) },
                media = { Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Icon(Lucide.ListPlus, null) } },
                modifier = Modifier.clickable(enabled = !saving, role = Role.Button) { naming = true },
            )
        }
        when (playlists) {
            Load.Loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { Spinner() }
            is Load.Failed -> Column(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.playlist_load_failed), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onRetry, variant = ButtonVariant.OUTLINE) { Text(stringResource(R.string.action_retry)) }
            }
            is Load.Ready -> LazyColumn {
                items(playlists.value, key = { it.key }) { playlist ->
                    Item(
                        title = { Text(playlist.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        description = playlist.trackCount?.let { count ->
                            { Text(pluralStringResource(R.plurals.album_tracks, count, count)) }
                        },
                        media = { Artwork(playlist.artworkUrl, Modifier.size(44.dp), cornerRadius = 6.dp) },
                        modifier = Modifier.clickable(enabled = !saving, role = Role.Button) { onPick(playlist) },
                    )
                }
            }
        }
    }
}

@Composable
private fun NewPlaylist(saving: Boolean, onCreate: (String) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val ready = title.isNotBlank() && !saving
    LaunchedEffect(focus) { focus.requestFocus() }
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Input(
            value = title,
            onValueChange = { title = it },
            label = stringResource(R.string.playlist_name),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (ready) onCreate(title) }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        Button(onClick = { onCreate(title) }, enabled = ready, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.playlist_create))
        }
    }
}
