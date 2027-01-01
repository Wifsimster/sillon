package ovh.battistella.sillon.ui.screens.search

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ovh.battistella.sillon.data.genres.GenreRepository
import ovh.battistella.sillon.data.genres.GenreView
import ovh.battistella.sillon.data.genres.Genres
import ovh.battistella.sillon.data.home.CachedHome
import ovh.battistella.sillon.data.home.HomeAlbum
import ovh.battistella.sillon.data.home.SearchHome
import ovh.battistella.sillon.data.home.SearchHomeRepository
import ovh.battistella.sillon.data.local.DownloadEntity
import ovh.battistella.sillon.data.network.NetworkMonitor
import ovh.battistella.sillon.data.plex.PlexMetadata
import ovh.battistella.sillon.data.plex.ServerEndpoint
import ovh.battistella.sillon.data.repository.PlexRepository
import ovh.battistella.sillon.data.repository.isPlayableOffline
import ovh.battistella.sillon.data.repository.toPlayable
import ovh.battistella.sillon.data.search.SearchEntry
import ovh.battistella.sillon.data.search.SearchIndex
import ovh.battistella.sillon.data.search.SearchKind
import ovh.battistella.sillon.data.search.SearchPage
import ovh.battistella.sillon.data.session.Session
import ovh.battistella.sillon.data.settings.SettingsStore
import ovh.battistella.sillon.data.sort.TrackOrder
import ovh.battistella.sillon.data.sort.decodeTrackOrder
import ovh.battistella.sillon.data.sort.sortedBy
import ovh.battistella.sillon.data.wear.SleeveWearRepository
import ovh.battistella.sillon.download.DownloadManager
import ovh.battistella.sillon.playback.PlayableTrack
import ovh.battistella.sillon.playback.PlaybackConnection
import ovh.battistella.sillon.ui.screens.library.TILE_ART_PX
import ovh.battistella.sillon.ui.screens.library.TileUi
import ovh.battistella.sillon.ui.screens.library.TrackUi
import ovh.battistella.sillon.ui.screens.library.toTrackUi

/** The rows shown while nothing is typed. [loading] is true only while there is nothing to show yet. */
data class SearchHomeUi(
    val recent: List<TileUi> = emptyList(),
    val classics: List<TileUi> = emptyList(),
    val online: Boolean = true,
    val loading: Boolean = false,
    val classicsNeedWear: Boolean = false,
    val genres: List<GenreTileUi> = emptyList(),
    val moreGenres: Boolean = false,
) {
    val isEmpty: Boolean get() = recent.isEmpty() && classics.isEmpty() && genres.isEmpty()
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val repository: PlexRepository,
    private val playback: PlaybackConnection,
    private val searchHome: SearchHomeRepository,
    private val genres: GenreRepository,
    private val downloads: DownloadManager,
    private val settings: SettingsStore,
    network: NetworkMonitor,
    sleeveWear: SleeveWearRepository,
) : ViewModel() {
    private val _query = MutableStateFlow("")
    val query = _query.asStateFlow()

    private val _page = MutableStateFlow(SearchPage())
    val page = _page.asStateFlow()

    private val _filter = MutableStateFlow<SearchKind?>(null)
    val filter = _filter.asStateFlow()

    private val _tracks = MutableStateFlow<Map<String, TrackUi>>(emptyMap())
    val tracks = _tracks.asStateFlow()

    val history: StateFlow<List<String>> = settings.searchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private var search: Job? = null

    val nowPlaying = playback.state

    private var trackResults: List<PlexMetadata> = emptyList()

    /** Sort of the track results, shared by every search and remembered between visits. */
    val order: StateFlow<TrackOrder?> = settings.trackSort(SEARCH_SORT)
        .map(::decodeTrackOrder)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setOrder(order: TrackOrder?) {
        viewModelScope.launch { settings.setTrackSort(SEARCH_SORT, order?.encode()) }
    }

    val online: StateFlow<Boolean> = network.online.stateIn(viewModelScope, SharingStarted.Eagerly, network.isOnline())

    private val refreshing = MutableStateFlow(false)

    /** Downloaded albums, with the cover saved next to them. */
    private val onPhone: Flow<Map<String, String?>> = repository.session
        .map { (it as? Session.Ready)?.server?.machineId }
        .distinctUntilChanged()
        .flatMapLatest { serverId -> if (serverId == null) flowOf<List<DownloadEntity>>(emptyList()) else downloads.observe(serverId) }
        .map { rows -> downloadedAlbums(rows) }
        .flowOn(Dispatchers.IO)

    private val playlists = MutableStateFlow<List<PlexMetadata>>(emptyList())
    private val server = MutableStateFlow<ServerEndpoint?>(null)

    private val library: StateFlow<Library> = combine(
        combine(genres.cached, searchHome.cached) { cached, home ->
            val hidden = searchHome.hidden(home?.sealed.orEmpty())
            cached?.albums.orEmpty().filter { it.key !in hidden }
        },
        genres.view,
        playlists,
    ) { albums, view, lists ->
        if (view.online) {
            Library(SearchIndex(SearchIndex.library(albums, view.genres, lists)), view.onPhone)
        } else {
            val rows = downloadedRows()
            val onPhone = rows.groupBy { it.albumKey }.filterKeys { it != null }.map { (key, own) ->
                SearchEntry(SearchKind.ALBUM, key!!, own.first().album.orEmpty(), own.first().albumArtist ?: own.first().artist)
            }
            val songs = rows.map { SearchEntry(SearchKind.TRACK, it.ratingKey, it.title, listOfNotNull(it.artist, it.album).joinToString(" · ")) }
            val covers = rows.mapNotNull { row -> view.onPhone[row.albumKey]?.let { row.ratingKey to it } }
            Library(SearchIndex(onPhone + songs + SearchIndex.library(emptyList(), view.genres)), view.onPhone + covers)
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, Library())

    val home: StateFlow<SearchHomeUi> = combine(
        combine(searchHome.cached, onPhone, online, refreshing, settings.sleeveWear) { cached, phone, isOnline, busy, wearOn ->
            homeUi(cached, phone, isOnline, busy, wearOn)
        },
        genres.view,
    ) { rows, view -> withGenres(rows, view) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SearchHomeUi(loading = true))

    init {
        viewModelScope.launch {
            online.filter { it }.collect { refreshHome() }
        }
        viewModelScope.launch {
            repository.musicSectionKey.distinctUntilChanged().drop(1).collect {
                retry()
                refreshHome()
            }
        }
        viewModelScope.launch {
            // Listening keeps sleeve wear counting; each new count may change the classics.
            sleeveWear.levels.distinctUntilChanged().collect { runCatching { searchHome.refreshClassics() } }
        }
        viewModelScope.launch {
            library.drop(1).collect { if (_query.value.isNotBlank()) run(_query.value) }
        }
    }

    fun onQueryChange(value: String) {
        _query.value = value
        run(value)
    }

    fun setFilter(kind: SearchKind?) {
        _filter.value = kind
    }

    fun retry() = run(_query.value)

    private fun run(raw: String) {
        search?.cancel()
        val asked = raw.trim()
        if (asked.isEmpty()) {
            _page.value = SearchPage()
            _filter.value = null
            return
        }
        search = viewModelScope.launch {
            val local = withContext(Dispatchers.Default) { library.value.index.find(asked) }
            val ask = online.value && asked.length >= MIN_QUERY_LENGTH
            _page.value = SearchPage(asked, local, searching = ask)
            if (!ask) return@launch
            delay(DEBOUNCE_MS)
            _page.value = try {
                val answer = askServer(asked)
                SearchPage(asked, withContext(Dispatchers.Default) { SearchIndex.merge(asked, local, answer) })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SearchPage(asked, local, failure = e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private suspend fun askServer(query: String): List<SearchEntry> {
        val section = repository.currentMusicSection() ?: return emptyList()
        if (server.value == null) server.value = repository.endpoint()
        val hubs = repository.search(section.key, query)
        trackResults = hubs.filter { it.type == "track" }.flatMap { it.metadata }
        _tracks.value = trackResults.associate {
            it.ratingKey to it.toTrackUi(null, listOfNotNull(it.trackArtist, it.parentTitle).joinToString(" · "))
        }
        return SearchIndex.fromServer(hubs)
    }

    fun artworkUrl(entry: SearchEntry): String? =
        library.value.covers[entry.key]?.let { Uri.fromFile(File(it)).toString() }
            ?: server.value?.let { repository.artworkUrl(it, entry.thumb, TILE_ART_PX) }

    fun remember() {
        val asked = _query.value
        viewModelScope.launch { settings.rememberSearch(asked) }
    }

    fun forget(query: String) {
        viewModelScope.launch { settings.forgetSearch(query) }
    }

    fun forgetAll() {
        viewModelScope.launch { settings.forgetSearches() }
    }

    fun playTrack(key: String, shown: List<String>) {
        viewModelScope.launch {
            val rank = shown.withIndex().associate { (i, k) -> k to i }
            val known = trackResults.filter { it.ratingKey in rank }.sortedBy { rank.getValue(it.ratingKey) }
            val fromServer = if (online.value) runCatching { repository.playable(known) }.getOrDefault(emptyList()) else emptyList()
            val tracks = fromServer.ifEmpty {
                val mode = settings.loudness.first()
                downloadedRows().filter { it.ratingKey in rank }.sortedBy { rank.getValue(it.ratingKey) }.map { it.toPlayable(mode) }
            }
            if (tracks.isNotEmpty()) playback.play(tracks, tracks.indexOfFirst { it.ratingKey == key }.coerceAtLeast(0))
        }
    }

    /** A long press: plays the album from the server, or from the downloads without a connection. */
    fun playAlbum(key: String) {
        viewModelScope.launch {
            val fromServer = if (online.value) {
                runCatching { repository.playable(repository.tracksOf(key)) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val tracks = fromServer.ifEmpty { downloadedTracks(key) }
            if (tracks.isNotEmpty()) playback.play(tracks, 0, pickStart = true)
        }
    }

    private suspend fun refreshHome() {
        refreshing.value = true
        try {
            runCatching { searchHome.refreshRecent() }
            runCatching { searchHome.refreshClassics() }
            runCatching { genres.refresh() }
            runCatching { server.value = repository.endpoint() }
            runCatching { playlists.value = repository.playlists() }
        } finally {
            refreshing.value = false
        }
    }

    private suspend fun downloadedTracks(albumKey: String): List<PlayableTrack> {
        val mode = settings.loudness.first()
        return downloadedRows()
            .filter { it.albumKey == albumKey }
            .sortedWith(compareBy({ it.discNumber ?: 0 }, { it.trackNumber ?: 0 }))
            .map { it.toPlayable(mode) }
    }

    private suspend fun downloadedRows(): List<DownloadEntity> {
        val serverId = runCatching { repository.currentServerId() }.getOrNull() ?: return emptyList()
        return downloads.observe(serverId).first().filter { it.isPlayableOffline() }
    }

    private suspend fun homeUi(
        cached: CachedHome?,
        phone: Map<String, String?>,
        isOnline: Boolean,
        busy: Boolean,
        wearOn: Boolean,
    ): SearchHomeUi {
        val server = runCatching { repository.endpoint() }.getOrNull()
        val hidden = searchHome.hidden(cached?.sealed.orEmpty())
        val (recent, classics) = SearchHome.rows(cached, hidden)
        fun tiles(albums: List<HomeAlbum>) =
            (if (isOnline) albums else SearchHome.offline(albums, phone.keys)).map { tile(it, server, phone) }
        val recentTiles = tiles(recent)
        val classicTiles = tiles(classics)
        return SearchHomeUi(
            recent = recentTiles,
            classics = classicTiles,
            online = isOnline,
            loading = busy && recentTiles.isEmpty() && classicTiles.isEmpty(),
            classicsNeedWear = !wearOn && classics.isEmpty() && searchHome.classicKeys() == null,
        )
    }

    private fun withGenres(rows: SearchHomeUi, view: GenreView): SearchHomeUi {
        val tiles = view.genres.map { it.toTile() }.withGridColors()
        val shown = rows.copy(genres = tiles.take(Genres.VISIBLE), moreGenres = tiles.size > Genres.VISIBLE)
        // The spinner is for a first visit with nothing to show yet; genres count as something to show.
        return if (tiles.isEmpty()) shown else shown.copy(loading = false)
    }

    private fun tile(album: HomeAlbum, server: ServerEndpoint?, phone: Map<String, String?>): TileUi {
        val local = phone[album.key]?.let { Uri.fromFile(File(it)).toString() }
        val remote = server?.let { repository.artworkUrl(it, album.thumb, TILE_ART_PX) }
        return TileUi(album.key, album.title, album.artist, local ?: remote)
    }

    private class Library(val index: SearchIndex = SearchIndex(), val covers: Map<String, String?> = emptyMap())

    private companion object {
        const val MIN_QUERY_LENGTH = 2
        const val DEBOUNCE_MS = 300L
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

/** Albums with at least one track that plays without a connection, with their saved cover if any. */
internal fun downloadedAlbums(rows: List<DownloadEntity>): Map<String, String?> =
    rows.filter { it.albumKey != null && it.isPlayableOffline() }
        .groupBy { it.albumKey!! }
        .mapValues { (_, tracks) -> tracks.firstNotNullOfOrNull { it.artworkPath?.takeIf { p -> File(p).isFile } } }

private const val SEARCH_SORT = "search"
