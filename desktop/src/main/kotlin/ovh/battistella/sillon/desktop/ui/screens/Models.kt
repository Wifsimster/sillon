package ovh.battistella.sillon.desktop.ui.screens

import java.time.LocalDate
import kotlin.math.ln
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ovh.battistella.sillon.data.genres.Genres
import ovh.battistella.sillon.data.local.DownloadEntity
import ovh.battistella.sillon.data.local.DownloadState
import ovh.battistella.sillon.data.plex.PlexHttpException
import ovh.battistella.sillon.data.plex.PlexMetadata
import ovh.battistella.sillon.data.plex.ServerEndpoint
import ovh.battistella.sillon.data.rating.withoutOneStarDownloads
import ovh.battistella.sillon.data.repository.LibraryShuffle
import ovh.battistella.sillon.data.repository.Station
import ovh.battistella.sillon.data.repository.isPlayableOffline
import ovh.battistella.sillon.data.repository.toPlayable
import ovh.battistella.sillon.data.search.SearchEntry
import ovh.battistella.sillon.data.search.SearchIndex
import ovh.battistella.sillon.data.search.SearchKind
import ovh.battistella.sillon.data.search.SearchPage
import ovh.battistella.sillon.data.settings.FiveStarsCache
import ovh.battistella.sillon.desktop.AppGraph
import ovh.battistella.sillon.desktop.ui.components.Load
import ovh.battistella.sillon.desktop.ui.components.TileUi
import ovh.battistella.sillon.desktop.ui.components.TrackUi
import ovh.battistella.sillon.desktop.ui.components.toFailed
import ovh.battistella.sillon.playback.PlayableTrack

const val TILE_ART_PX = 400
const val HEADER_ART_PX = 900

fun popularityOf(tracks: List<PlexMetadata>): Map<String, Float> {
    val counts = tracks.mapNotNull { t -> t.ratingCount?.takeIf { it > 0 }?.let { t.ratingKey to ln(it.toDouble()) } }
    if (counts.isEmpty()) return emptyMap()
    val low = counts.minOf { it.second }
    val high = counts.maxOf { it.second }
    val range = high - low
    return counts.associate { (key, value) -> key to if (range <= 0.0) 1f else ((value - low) / range).toFloat() }
}

fun PlexMetadata.toTrackUi(number: Int?, artist: String?, popularity: Map<String, Float> = emptyMap()) =
    TrackUi(ratingKey, number, title, artist, duration, popularity[ratingKey], userRating, plays = viewCount)

data class DeleteFailure(val refused: Boolean, val message: String)

fun Throwable.toDeleteFailure() = DeleteFailure(
    refused = this is PlexHttpException && (code == 401 || code == 403),
    message = message ?: javaClass.simpleName,
)

suspend fun AppGraph.deleteTrack(trackKey: String) {
    repository.deleteTrack(trackKey)
    playback.dropUpcoming { it.ratingKey == trackKey }
    runCatching { downloader.delete(repository.currentServerId(), listOf(trackKey)) }
}

data class SectionGridUi(val sectionTitle: String?, val tiles: List<TileUi>?)

class SectionGridModel(
    private val graph: AppGraph,
    private val scope: CoroutineScope,
    private val subtitle: (PlexMetadata) -> String? = { null },
    private val fetch: suspend (String) -> List<PlexMetadata>,
    private val onFetched: (String, List<PlexMetadata>) -> Unit = { _, _ -> },
) {
    private val repository = graph.repository
    private val _state = MutableStateFlow<Load<SectionGridUi>>(Load.Loading)
    val state = _state.asStateFlow()
    private var job: Job? = null

    init {
        load()
        scope.launch { repository.musicSectionKey.drop(1).collect { load() } }
    }

    fun load() {
        job?.cancel()
        _state.value = Load.Loading
        job = scope.launch {
            _state.value = try {
                val section = repository.currentMusicSection()
                if (section == null) {
                    Load.Ready(SectionGridUi(null, null))
                } else {
                    val server = repository.endpoint()
                    val tiles = withContext(Dispatchers.Default) {
                        fetch(section.key).also { onFetched(section.key, it) }.map {
                            TileUi(it.ratingKey, it.title, subtitle(it), repository.artworkUrl(server, it.thumb, TILE_ART_PX))
                        }
                    }
                    Load.Ready(SectionGridUi(section.title, tiles))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.toFailed()
            }
        }
    }
}

class PlaylistsModel(private val graph: AppGraph, private val scope: CoroutineScope) {
    private val repository = graph.repository
    private val _state = MutableStateFlow<Load<List<TileUi>>>(Load.Loading)
    val state = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.value = Load.Loading
        scope.launch {
            _state.value = runCatching {
                val server = repository.endpoint()
                Load.Ready(
                    repository.playlists().map {
                        TileUi(it.ratingKey, it.title, it.leafCount?.toString(), repository.artworkUrl(server, it.artwork, TILE_ART_PX))
                    },
                )
            }.getOrElse { it.toFailed() }
        }
    }
}

data class ArtistUi(val name: String, val artworkUrl: String?, val albums: List<TileUi>)

class ArtistModel(private val graph: AppGraph, private val scope: CoroutineScope, private val key: String) {
    private val repository = graph.repository
    private val _state = MutableStateFlow<Load<ArtistUi>>(Load.Loading)
    val state = _state.asStateFlow()
    private val _startingRadio = MutableStateFlow(false)
    val startingRadio = _startingRadio.asStateFlow()

    init {
        load()
    }

    fun playRadio() {
        if (_startingRadio.value) return
        _startingRadio.value = true
        scope.launch {
            val draw: suspend () -> List<PlayableTrack> = { repository.playable(repository.artistRadioTracks(key)) }
            runCatching { draw() }.onSuccess { if (it.isNotEmpty()) graph.playback.play(it, more = draw) }
            _startingRadio.value = false
        }
    }

    fun setHidden(name: String, hidden: Boolean) {
        scope.launch { graph.settings.setArtistHidden(name, hidden) }
    }

    fun load() {
        _state.value = Load.Loading
        scope.launch {
            _state.value = runCatching {
                coroutineScope {
                    val server = repository.endpoint()
                    val artist = async { repository.metadata(key) }
                    val albums = repository.albumsOf(key).sortedByDescending { it.year ?: 0 }.map {
                        TileUi(it.ratingKey, it.title, it.year?.toString(), repository.artworkUrl(server, it.thumb, TILE_ART_PX))
                    }
                    val a = artist.await()
                    Load.Ready(ArtistUi(a?.title.orEmpty(), repository.artworkUrl(server, a?.thumb, HEADER_ART_PX), albums))
                }
            }.getOrElse { it.toFailed() }
        }
    }
}

data class DownloadStatus(val total: Int = 0, val done: Int = 0, val active: Int = 0, val failed: Int = 0) {
    val isComplete: Boolean get() = total > 0 && done == total
    val isDownloading: Boolean get() = active > 0
    val isStarted: Boolean get() = done + active + failed > 0

    companion object {
        fun of(keys: List<String>, downloads: List<DownloadEntity>): DownloadStatus {
            val byKey = downloads.associateBy { it.ratingKey }
            val states = keys.mapNotNull { byKey[it]?.state }
            return DownloadStatus(
                total = keys.size,
                done = states.count { it == DownloadState.DONE },
                active = states.count { it == DownloadState.QUEUED || it == DownloadState.DOWNLOADING },
                failed = states.count { it == DownloadState.FAILED },
            )
        }
    }
}

data class CollectionUi(
    val title: String,
    val artist: String?,
    val artistKey: String?,
    val year: Int?,
    val artworkUrl: String?,
    val tracks: List<TrackUi>,
)

class Collection(val ui: CollectionUi, val tracks: List<PlexMetadata>, val fallbackArtworkUrl: String?)

enum class CollectionKind { ALBUM, PLAYLIST, FIVE_STARS }

class CollectionModel(
    private val graph: AppGraph,
    private val scope: CoroutineScope,
    private val kind: CollectionKind,
    private val key: String,
    private val fiveStarsTitle: (jellyfin: Boolean) -> String = { "" },
) {
    private val repository = graph.repository
    private val playback = graph.playback
    private val _state = MutableStateFlow<Load<CollectionUi>>(Load.Loading)
    val state = _state.asStateFlow()
    private val _downloadStatus = MutableStateFlow(DownloadStatus())
    val downloadStatus = _downloadStatus.asStateFlow()
    private val tracks = MutableStateFlow<List<PlexMetadata>>(emptyList())
    private var playable: List<PlayableTrack> = emptyList()
    private val _deleteFailure = MutableStateFlow<DeleteFailure?>(null)
    val deleteFailure = _deleteFailure.asStateFlow()

    init {
        load()
        scope.launch {
            val serverId = runCatching { repository.currentServerId() }.getOrNull() ?: return@launch
            combine(tracks, graph.downloader.observe(serverId)) { list, rows ->
                DownloadStatus.of(list.map { it.ratingKey }, rows)
            }.collect { _downloadStatus.value = it }
        }
    }

    fun load() {
        _state.value = Load.Loading
        scope.launch {
            _state.value = runCatching {
                val collection = fetch()
                tracks.value = collection.tracks
                playable = repository.playable(collection.tracks, collection.fallbackArtworkUrl)
                Load.Ready(collection.ui)
            }.getOrElse { it.toFailed() }
        }
    }

    private suspend fun fetch(): Collection = coroutineScope {
        val server = repository.endpoint()
        when (kind) {
            CollectionKind.ALBUM -> {
                val album = async { repository.metadata(key) }
                val list = repository.tracksOf(key)
                val a = album.await()
                val art = repository.artworkUrl(server, a?.thumb, HEADER_ART_PX)
                val pop = popularityOf(list)
                Collection(
                    CollectionUi(a?.title.orEmpty(), a?.parentTitle, a?.parentRatingKey, a?.year, art, list.map { it.toTrackUi(it.index, it.originalTitle, pop) }),
                    list,
                    art,
                )
            }
            CollectionKind.PLAYLIST -> {
                val playlist = async { repository.metadata(key) }
                val list = repository.playlistItems(key)
                val p = playlist.await()
                val pop = popularityOf(list)
                Collection(
                    CollectionUi(
                        p?.title.orEmpty(), null, null, null, repository.artworkUrl(server, p?.artwork, HEADER_ART_PX),
                        playlistRows(list, pop),
                    ),
                    list,
                    null,
                )
            }
            CollectionKind.FIVE_STARS -> {
                val list = repository.fiveStarTracks()
                runCatching { graph.fiveStars.save(repository.currentServerId(), list.map { it.ratingKey }) }
                val pop = popularityOf(list)
                Collection(
                    CollectionUi(
                        fiveStarsTitle(repository.isJellyfin.first()), null, null, null,
                        list.firstNotNullOfOrNull { repository.artworkUrl(server, it.artwork, HEADER_ART_PX) },
                        list.map { it.toTrackUi(null, listOfNotNull(it.trackArtist, it.parentTitle).joinToString(" · "), pop) },
                    ),
                    list,
                    null,
                )
            }
        }
    }

    private fun playlistRows(list: List<PlexMetadata>, popularity: Map<String, Float>): List<TrackUi> =
        list.mapIndexed { i, t -> t.toTrackUi(i + 1, t.trackArtist, popularity).copy(entryId = t.playlistEntryId) }

    private suspend fun fresh(): List<PlayableTrack> =
        runCatching { repository.playable(tracks.value) }.getOrDefault(playable).ifEmpty { playable }

    fun removeFromPlaylist(entryId: String, onRemoved: () -> Unit = {}) {
        if (kind != CollectionKind.PLAYLIST) return
        scope.launch {
            runCatching { repository.removeFromPlaylist(key, entryId) }
                .onSuccess {
                    keep { it.playlistEntryId != entryId }
                    onRemoved()
                }
                .onFailure { _deleteFailure.value = it.toDeleteFailure() }
        }
    }

    fun deleteTrack(trackKey: String, onDeleted: () -> Unit = {}) {
        scope.launch {
            runCatching { graph.deleteTrack(trackKey) }
                .onSuccess {
                    keep { it.ratingKey != trackKey }
                    onDeleted()
                }
                .onFailure { _deleteFailure.value = it.toDeleteFailure() }
        }
    }

    fun deletePlaylist(onDeleted: () -> Unit) {
        if (kind != CollectionKind.PLAYLIST) return
        scope.launch {
            runCatching { repository.deletePlaylist(key) }
                .onSuccess { onDeleted() }
                .onFailure { _deleteFailure.value = it.toDeleteFailure() }
        }
    }

    fun dismissDeleteFailure() {
        _deleteFailure.value = null
    }

    private fun keep(matches: (PlexMetadata) -> Boolean) {
        val kept = tracks.value.filter(matches)
        val gone = tracks.value.filterNot(matches).map { it.ratingKey }.toSet() - kept.map { it.ratingKey }.toSet()
        tracks.value = kept
        playable = playable.filter { it.ratingKey !in gone }
        val ui = (_state.value as? Load.Ready)?.value ?: return
        val rows = if (kind == CollectionKind.PLAYLIST) {
            playlistRows(kept, ui.tracks.associate { it.key to it.popularity }.filterNotNullValues())
        } else {
            val keys = kept.map { it.ratingKey }.toSet()
            ui.tracks.filter { it.key in keys }
        }
        _state.value = Load.Ready(ui.copy(tracks = rows))
    }

    private fun <K, V : Any> Map<K, V?>.filterNotNullValues(): Map<K, V> =
        mapNotNull { (k, v) -> v?.let { k to it } }.toMap()

    /** Plays the collection; [order] (track keys, as shown on screen) overrides the server order, e.g. when sorted by stars. */
    fun play(trackKey: String?, order: List<String>? = null, copy: Int = 0) {
        scope.launch {
            val list = fresh().inOrder(order)
            val copies = list.indices.filter { list[it].ratingKey == trackKey }
            val start = copies.getOrNull(copy) ?: copies.firstOrNull() ?: 0
            playback.play(list, start, pickStart = trackKey == null)
        }
    }

    fun shuffle() {
        scope.launch { playback.play(fresh(), shuffle = true) }
    }

    fun playNext(trackKey: String?) {
        scope.launch { playback.playNext(queueable(trackKey)) }
    }

    fun addToQueue(trackKey: String?) {
        scope.launch { playback.addToQueue(queueable(trackKey)) }
    }

    private fun List<PlayableTrack>.inOrder(order: List<String>?): List<PlayableTrack> {
        if (order == null) return this
        val rank = HashMap<String, Int>(order.size)
        order.forEachIndexed { i, key -> rank.putIfAbsent(key, i) }
        return sortedBy { rank[it.ratingKey] ?: Int.MAX_VALUE }
    }

    private suspend fun queueable(trackKey: String?): List<PlayableTrack> {
        val list = fresh()
        return if (trackKey == null) list else list.filter { it.ratingKey == trackKey }.take(1)
    }

    fun download() {
        val wanted = tracks.value
        graph.scope.launch { runCatching { graph.downloader.download(wanted) } }
    }

    fun removeDownload() {
        val unwanted = tracks.value.map { it.ratingKey }
        graph.scope.launch { runCatching { graph.downloader.delete(repository.currentServerId(), unwanted) } }
    }
}

enum class ListenTile { SHUFFLE, FIVE_STARS, NEVER_PLAYED, POPULAR, MOST_PLAYED }

enum class ListenNotice { SHUFFLE_FROM_DOWNLOADS, FIVE_STARS_FROM_DOWNLOADS, NO_FIVE_STARS, NOTHING, FAILED }

class ListenModel(private val graph: AppGraph, private val scope: CoroutineScope) {
    private val repository = graph.repository
    private val playback = graph.playback

    val online: StateFlow<Boolean> = graph.network.online.stateIn(scope, SharingStarted.Eagerly, graph.network.isOnline())
    val isJellyfin: StateFlow<Boolean> = repository.isJellyfin.stateIn(scope, SharingStarted.Eagerly, false)
    private val rows = MutableStateFlow<List<DownloadEntity>>(emptyList())
    private val fiveStarKeys = MutableStateFlow<Set<String>>(emptySet())
    private val _stations = MutableStateFlow<List<Station>>(emptyList())
    val stations = _stations.asStateFlow()
    private val _starting = MutableStateFlow<String?>(null)
    val starting = _starting.asStateFlow()
    private val _notice = MutableStateFlow<ListenNotice?>(null)
    val notice = _notice.asStateFlow()

    init {
        scope.launch {
            val serverId = runCatching { repository.currentServerId() }.getOrNull() ?: return@launch
            launch { graph.downloader.observe(serverId).collect { rows.value = it } }
            launch { graph.fiveStars.observe(serverId).collect { fiveStarKeys.value = it?.keys.orEmpty() } }
            launch { _stations.value = runCatching { repository.stations() }.getOrDefault(emptyList()) }
            val cached = graph.fiveStars.observe(serverId).first()
            if (FiveStarsCache.isStale(cached, System.currentTimeMillis())) {
                runCatching { repository.fiveStarTracks() }.getOrNull()?.let { tracks ->
                    graph.fiveStars.save(serverId, tracks.map { it.ratingKey })
                }
            }
        }
    }

    fun shuffle() = start(ListenTile.SHUFFLE.name) {
        val draw: suspend () -> List<PlayableTrack> = { repository.playable(repository.libraryShuffleTracks()) }
        val fromServer = serverOrNull { draw().takeIf { it.isNotEmpty() } }
        if (fromServer != null) {
            playback.play(fromServer, more = draw)
            return@start null
        }
        if (playDownloads { true }) ListenNotice.SHUFFLE_FROM_DOWNLOADS else ListenNotice.FAILED
    }

    fun fiveStars() = start(ListenTile.FIVE_STARS.name) {
        val fromServer = serverOrNull {
            val tracks = repository.fiveStarTracks()
            runCatching { graph.fiveStars.save(repository.currentServerId(), tracks.map { it.ratingKey }) }
            repository.playable(tracks)
        }
        when {
            fromServer == null -> {
                val keys = fiveStarKeys.value
                if (playDownloads { it.ratingKey in keys }) ListenNotice.FIVE_STARS_FROM_DOWNLOADS else ListenNotice.FAILED
            }
            fromServer.isEmpty() -> ListenNotice.NO_FIVE_STARS
            else -> {
                playback.play(fromServer, shuffle = true)
                null
            }
        }
    }

    fun neverPlayed() = radio(ListenTile.NEVER_PLAYED.name) { repository.playable(repository.neverPlayedTracks()) }

    fun popular() = radio(ListenTile.POPULAR.name) { repository.playable(repository.popularTracks()) }

    fun mostPlayed() = radio(ListenTile.MOST_PLAYED.name) { repository.playable(repository.mostPlayedTracks()) }

    fun station(station: Station) = radio(station.key) { repository.playable(repository.stationTracks(station)) }

    private fun radio(id: String, draw: suspend () -> List<PlayableTrack>) = start(id) {
        val tracks = draw()
        if (tracks.isEmpty()) {
            ListenNotice.NOTHING
        } else {
            playback.play(tracks, more = draw)
            null
        }
    }

    fun dismissNotice() {
        _notice.value = null
    }

    private suspend fun playDownloads(keep: (DownloadEntity) -> Boolean): Boolean {
        val mode = graph.settings.loudness.first()
        val ratings = repository.ratingBook()
        val local = withContext(Dispatchers.IO) {
            LibraryShuffle.offline(ratings.withoutOneStarDownloads(rows.value.filter { keep(it) && it.isPlayableOffline() }))
        }.map { it.toPlayable(mode) }
        if (local.isEmpty()) return false
        playback.play(local)
        return true
    }

    private suspend fun <T> serverOrNull(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun start(id: String, block: suspend () -> ListenNotice?) {
        if (_starting.value != null) return
        _starting.value = id
        _notice.value = null
        scope.launch {
            _notice.value = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ListenNotice.FAILED
            }
            _starting.value = null
        }
    }
}

data class ShelfUi(val shelf: Shelf, val tiles: List<TileUi>)

class SearchModel(private val graph: AppGraph, private val scope: CoroutineScope) {
    private val repository = graph.repository
    private val _query = MutableStateFlow("")
    val query = _query.asStateFlow()
    private val _page = MutableStateFlow(SearchPage())
    val page = _page.asStateFlow()
    private val _filter = MutableStateFlow<SearchKind?>(null)
    val filter = _filter.asStateFlow()

    private val _tracks = MutableStateFlow<Map<String, TrackUi>>(emptyMap())
    val tracks = _tracks.asStateFlow()
    val history = graph.settings.searchHistory
    private var index = SearchIndex()
    private var server: ServerEndpoint? = null
    private val _recent = MutableStateFlow<List<TileUi>>(emptyList())
    val recent = _recent.asStateFlow()
    private var job: Job? = null
    private var found: List<PlexMetadata> = emptyList()
    private val _deleteFailure = MutableStateFlow<DeleteFailure?>(null)
    val deleteFailure = _deleteFailure.asStateFlow()
    private val _shelves = MutableStateFlow<List<ShelfUi>>(emptyList())
    val shelves = _shelves.asStateFlow()
    private val _startingShelf = MutableStateFlow<String?>(null)
    val startingShelf = _startingShelf.asStateFlow()

    init {
        scope.launch {
            runCatching { server = repository.endpoint() }
            val playlists = async { runCatching { repository.playlists() }.getOrDefault(emptyList()) }
            val albums = runCatching { graph.genres.albums() }.getOrDefault(emptyList())
            index = withContext(Dispatchers.Default) { SearchIndex(SearchIndex.library(albums, Genres.group(albums), playlists.await())) }
            if (_query.value.isNotBlank()) setQuery(_query.value)
        }
        scope.launch {
            _recent.value = runCatching {
                val server = repository.endpoint()
                repository.recentAlbums().map { TileUi(it.key, it.title, it.artist, repository.artworkUrl(server, it.thumb, TILE_ART_PX)) }
            }.getOrDefault(emptyList())
        }
        scope.launch {
            _shelves.value = runCatching {
                val server = repository.endpoint()
                val albums = graph.genres.shelfAlbums()
                withContext(Dispatchers.Default) {
                    Shelves.of(albums, LocalDate.now()).map { shelf ->
                        ShelfUi(
                            shelf,
                            shelf.albums.map { TileUi(it.key, it.title, it.artist, repository.artworkUrl(server, it.thumb, TILE_ART_PX)) },
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }

    fun playShelf(shelf: Shelf) {
        if (_startingShelf.value != null) return
        _startingShelf.value = shelf.id
        scope.launch {
            runCatching {
                val drawn = coroutineScope {
                    shelf.albums.shuffled().take(SHELF_ALBUMS).map { album ->
                        async { runCatching { repository.tracksOf(album.key) }.getOrDefault(emptyList()) }
                    }.awaitAll().flatten()
                }
                repository.playable(repository.withoutOneStar(drawn).shuffled().take(SHELF_TRACKS))
            }.onSuccess { if (it.isNotEmpty()) graph.playback.play(it) }
            _startingShelf.value = null
        }
    }

    fun setQuery(value: String) {
        _query.value = value
        job?.cancel()
        val asked = value.trim()
        if (asked.isEmpty()) {
            _page.value = SearchPage()
            _filter.value = null
            return
        }
        job = scope.launch {
            val local = withContext(Dispatchers.Default) { index.find(asked) }
            _page.value = SearchPage(asked, local, searching = true)
            delay(DEBOUNCE_MS)
            _page.value = try {
                val answer = search(asked)
                SearchPage(asked, withContext(Dispatchers.Default) { SearchIndex.merge(asked, local, answer) })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SearchPage(asked, local, failure = e.toFailed().message)
            }
        }
    }

    fun setFilter(kind: SearchKind?) {
        _filter.value = kind
    }

    fun retry() = setQuery(_query.value)

    fun remember() {
        val asked = _query.value
        graph.scope.launch { graph.settings.rememberSearch(asked) }
    }

    fun forget(query: String) {
        scope.launch { graph.settings.forgetSearch(query) }
    }

    fun forgetAll() {
        scope.launch { graph.settings.forgetSearches() }
    }

    fun artworkUrl(thumb: String?): String? = server?.let { repository.artworkUrl(it, thumb, TILE_ART_PX) }

    private suspend fun search(query: String): List<SearchEntry> {
        val section = repository.currentMusicSection() ?: return emptyList()
        if (server == null) server = repository.endpoint()
        val hubs = repository.search(section.key, query)
        found = hubs.filter { it.type == "track" }.flatMap { it.metadata }
        _tracks.value = found.associate { it.ratingKey to it.toTrackUi(null, listOfNotNull(it.trackArtist, it.parentTitle).joinToString(" · ")) }
        return SearchIndex.fromServer(hubs)
    }

    fun playAlbum(albumKey: String) {
        scope.launch { runCatching { graph.playback.play(repository.playable(repository.tracksOf(albumKey))) } }
    }

    private suspend fun playable(trackKey: String): List<PlayableTrack> =
        repository.playable(found.filter { it.ratingKey == trackKey })

    fun play(trackKey: String) {
        scope.launch { runCatching { graph.playback.play(playable(trackKey)) } }
    }

    fun playNext(trackKey: String) {
        scope.launch { runCatching { graph.playback.playNext(playable(trackKey)) } }
    }

    fun addToQueue(trackKey: String) {
        scope.launch { runCatching { graph.playback.addToQueue(playable(trackKey)) } }
    }

    fun deleteTrack(trackKey: String) {
        scope.launch {
            runCatching { graph.deleteTrack(trackKey) }
                .onSuccess {
                    found = found.filter { it.ratingKey != trackKey }
                    _page.update { page -> page.copy(hits = page.hits.filterNot { it.entry.kind == SearchKind.TRACK && it.entry.key == trackKey }) }
                }
                .onFailure { _deleteFailure.value = it.toDeleteFailure() }
        }
    }

    fun dismissDeleteFailure() {
        _deleteFailure.value = null
    }

    private companion object {
        const val DEBOUNCE_MS = 300L
        const val SHELF_ALBUMS = 12
        const val SHELF_TRACKS = 100
    }
}
