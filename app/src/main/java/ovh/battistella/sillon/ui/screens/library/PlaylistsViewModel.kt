package ovh.battistella.sillon.ui.screens.library

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import ovh.battistella.sillon.R
import ovh.battistella.sillon.data.repository.PlexRepository
import ovh.battistella.sillon.data.settings.SettingsStore
import ovh.battistella.sillon.download.DownloadManager
import ovh.battistella.sillon.playback.PlaybackConnection
import ovh.battistella.sillon.ui.components.Load
import ovh.battistella.sillon.ui.components.toFailed
import ovh.battistella.sillon.ui.navigation.Routes
import javax.inject.Inject

@HiltViewModel
class PlaylistsViewModel @Inject constructor(
    private val repository: PlexRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<Load<List<TileUi>>>(Load.Loading)
    val state = _state.asStateFlow()

    private var loading: Job? = null

    init {
        load()
    }

    fun load() {
        _state.value = Load.Loading
        loading?.cancel()
        loading = viewModelScope.launch {
            _state.value = runCatching { Load.Ready(tiles()) }.getOrElse {
                if (it is CancellationException) throw it
                it.toFailed()
            }
        }
    }

    fun refresh() {
        if (loading?.isActive == true) return
        loading = viewModelScope.launch { runCatching { tiles() }.onSuccess { _state.value = Load.Ready(it) } }
    }

    private suspend fun tiles(): List<TileUi> {
        val server = repository.endpoint()
        return repository.playlists().map {
            TileUi(
                key = it.ratingKey,
                title = it.title,
                subtitle = null,
                artworkUrl = repository.artworkUrl(server, it.artwork, TILE_ART_PX),
                trackCount = it.leafCount,
            )
        }
    }
}

@HiltViewModel
class PlaylistViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: PlexRepository,
    playback: PlaybackConnection,
    downloads: DownloadManager,
    settings: SettingsStore,
) : TrackCollectionViewModel(repository, playback, downloads, settings) {
    private val key: String = checkNotNull(savedStateHandle[Routes.ARG_KEY])

    override val sortList: String get() = "playlist_$key"

    private val _problems = MutableSharedFlow<Int>(extraBufferCapacity = 1)
    val problems = _problems.asSharedFlow()

    fun remove(entryId: String) = change {
        repository.removeFromPlaylist(key, entryId)
        dropEntry(entryId)
    }

    fun delete(onDeleted: () -> Unit) = change {
        repository.deletePlaylist(key)
        onDeleted()
    }

    private fun change(edit: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                edit()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _problems.tryEmit(R.string.playlist_failed)
            }
        }
    }

    init {
        start()
    }

    override suspend fun fetch(): TrackCollection = coroutineScope {
        val server = repository.endpoint()
        val playlist = async { repository.metadata(key) }
        val tracks = repository.playlistItems(key)
        val p = playlist.await()
        TrackCollection(
            ui = AlbumUi(
                title = p?.title.orEmpty(),
                artist = null,
                year = null,
                artworkUrl = repository.artworkUrl(server, p?.artwork, HEADER_ART_PX),
                tracks = popularityOf(tracks).let { pop -> tracks.mapIndexed { i, t -> t.toTrackUi(i + 1, t.trackArtist, pop) } },
            ),
            tracks = tracks,
            fallbackArtworkUrl = null,
        )
    }
}

@HiltViewModel
class FiveStarsViewModel @Inject constructor(
    private val repository: PlexRepository,
    playback: PlaybackConnection,
    downloads: DownloadManager,
    settings: SettingsStore,
    @ApplicationContext private val context: Context,
) : TrackCollectionViewModel(repository, playback, downloads, settings) {
    override val sortList: String get() = "five_stars"

    init {
        start()
    }

    override suspend fun fetch(): TrackCollection {
        val tracks = repository.fiveStarTracks()
        val pop = popularityOf(tracks)
        val server = repository.endpoint()
        return TrackCollection(
            ui = AlbumUi(
                title = context.getString(
                    if (repository.isJellyfin.first()) R.string.five_stars_jellyfin else R.string.five_stars,
                ),
                artist = null,
                year = null,
                artworkUrl = tracks.firstNotNullOfOrNull { repository.artworkUrl(server, it.artwork, HEADER_ART_PX) },
                tracks = tracks.map { it.toTrackUi(null, listOfNotNull(it.trackArtist, it.parentTitle).joinToString(" · "), pop) },
            ),
            tracks = tracks,
            fallbackArtworkUrl = null,
        )
    }
}
