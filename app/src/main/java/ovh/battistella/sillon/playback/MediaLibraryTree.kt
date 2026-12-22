package ovh.battistella.sillon.playback

import android.content.Context
import android.os.Bundle
import android.os.Process
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ovh.battistella.sillon.R
import ovh.battistella.sillon.data.continuity.ContinuityMerge
import ovh.battistella.sillon.data.continuity.RemotePlaybackState
import ovh.battistella.sillon.data.plex.PlexMetadata
import ovh.battistella.sillon.data.repository.NEVER_PLAYED_ALBUMS_STATION
import ovh.battistella.sillon.data.repository.NEVER_PLAYED_STATION
import ovh.battistella.sillon.data.repository.NeverPlayedMode
import ovh.battistella.sillon.data.repository.PlexRepository
import ovh.battistella.sillon.data.repository.Station
import ovh.battistella.sillon.data.repository.neverPlayedModeOf
import ovh.battistella.sillon.data.settings.PlaybackStateStore
import ovh.battistella.sillon.data.settings.SavedQueue
import ovh.battistella.sillon.data.settings.SettingsStore
import ovh.battistella.sillon.playback.mystery.MysteryResume
import ovh.battistella.sillon.playback.mystery.MysterySession
import ovh.battistella.sillon.playback.mystery.SleeveArt
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaLibraryTree @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: PlexRepository,
    private val playbackState: PlaybackStateStore,
    private val neverPlayed: NeverPlayedRadio,
    private val mystery: MysterySession,
    private val sleeve: SleeveArt,
    private val settings: SettingsStore,
    private val sides: SideSession,
) {
    private val cache = mutableMapOf<String, Pair<Long, List<MediaItem>>>()
    private val cacheLock = Mutex()

    fun isCallerTrusted(caller: MediaSession.ControllerInfo): Boolean {
        if (caller.uid == Process.myUid() || caller.uid == Process.SYSTEM_UID) return true
        return caller.packageName in TRUSTED_BROWSER_PACKAGES
    }

    fun root(): MediaItem = folder(BrowseNode.Root, context.getString(R.string.app_name), MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)

    @OptIn(UnstableApi::class)
    fun rootParams(): LibraryParams = LibraryParams.Builder()
        .setExtras(
            Bundle().apply {
                putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
                putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
            },
        )
        .build()

    suspend fun children(parentId: String, page: Int, pageSize: Int): List<MediaItem> {
        val scope = runCatching { repository.endpoint().uri }.getOrDefault("") + "|" + repository.musicSectionKey.first()
        val all = cached("$scope|$parentId") { listChildren(BrowseIds.parse(parentId)) }
        if (pageSize <= 0 || pageSize == Int.MAX_VALUE) return all
        return all.drop(page * pageSize).take(pageSize)
    }

    suspend fun item(mediaId: String): MediaItem? = when (val node = BrowseIds.parse(mediaId)) {
        BrowseNode.Root -> root()
        BrowseNode.Artists, BrowseNode.Albums, BrowseNode.Playlists, BrowseNode.FiveStars, BrowseNode.Radios ->
            topLevel().firstOrNull { it.mediaId == mediaId }
        is BrowseNode.Station -> children(BrowseIds.RADIOS, 0, Int.MAX_VALUE).firstOrNull { it.mediaId == mediaId }
        is BrowseNode.Artist, is BrowseNode.Album, is BrowseNode.Playlist ->
            repository.metadata(keyOf(node))?.let { folderFor(node, it) }
        is BrowseNode.Track -> repository.metadata(node.key)?.let { trackItem(node.parent, it) }
        BrowseNode.Resume -> resumeItem()
        BrowseNode.Recent, null -> null
    }

    @OptIn(UnstableApi::class)
    suspend fun resolve(items: List<MediaItem>, startIndex: Int, startPositionMs: Long): MediaItemsWithStartPosition {
        val single = items.singleOrNull()
        if (single != null && isVoiceRequest(single)) {
            return voice(VoiceRequest.from(single.requestMetadata.searchQuery, single.requestMetadata.extras))
        }
        val node = single?.let { BrowseIds.parse(it.mediaId) }
        if (node == BrowseNode.Resume) return resumption()
        if (node is BrowseNode.Station) {
            neverPlayedModeOf(node.key)?.let { return neverPlayedStart(it) }
            val tracks = playable(repository.stationTracks(Station(node.key, null)))
            return MediaItemsWithStartPosition(tracks, 0, C.TIME_UNSET)
        }
        if (node is BrowseNode.Track) {
            val metadata = tracksOf(node.parent)
            val tracks = playable(metadata)
            val albumSides = if (node.parent is BrowseNode.Album && settings.listenBySide.first()) {
                AlbumSides.of(metadata)
            } else {
                emptyList()
            }
            sides.setPlan(SidePlan.of(albumSides, tracks.map { it.mediaId }))
            val index = tracks.indexOfFirst { it.mediaId == node.key }.coerceAtLeast(0)
            return MediaItemsWithStartPosition(tracks, index, C.TIME_UNSET)
        }
        val resolved = resolveEach(items)
        val start = if (startIndex == C.INDEX_UNSET) 0 else startIndex.coerceIn(0, (resolved.size - 1).coerceAtLeast(0))
        return MediaItemsWithStartPosition(resolved, start, startPositionMs)
    }

    @OptIn(UnstableApi::class)
    private suspend fun neverPlayedStart(mode: NeverPlayedMode): MediaItemsWithStartPosition {
        val tracks = (neverPlayed.start(mode) as? RadioStart.Ready)?.tracks.orEmpty().map(MediaItems::from)
        return MediaItemsWithStartPosition(tracks, 0, C.TIME_UNSET)
    }

    suspend fun recentRoot(): MediaItem? =
        playbackState.load()?.let { folder(BrowseNode.Recent, context.getString(R.string.app_name), MediaMetadata.MEDIA_TYPE_FOLDER_MIXED) }

    @OptIn(UnstableApi::class)
    suspend fun resumption(proceed: () -> Boolean = { true }): MediaItemsWithStartPosition {
        val saved = playbackState.load() ?: return MediaItemsWithStartPosition(emptyList(), 0, 0L)
        return resumption(saved, proceed)
    }

    @OptIn(UnstableApi::class)
    suspend fun resumption(saved: SavedQueue, proceed: () -> Boolean = { true }): MediaItemsWithStartPosition {
        val tracks = repository.restoreQueue(saved.keys)
        return itemsOf(saved, tracks, proceed)
    }

    @OptIn(UnstableApi::class)
    suspend fun remoteResumption(remote: RemotePlaybackState, proceed: () -> Boolean = { true }): MediaItemsWithStartPosition {
        val tracks = repository.restoreQueue(remote.keys)
        val resolved = ContinuityMerge.resolve(remote, tracks.map { it.ratingKey }.toSet())
            ?: return MediaItemsWithStartPosition(emptyList(), 0, 0L)
        val saved = remote.toSavedQueue().copy(keys = resolved.keys, index = resolved.index, positionMs = resolved.positionMs)
        val kept = resolved.keys.toSet()
        return itemsOf(saved, tracks.filter { it.ratingKey in kept }, proceed)
    }

    @OptIn(UnstableApi::class)
    private suspend fun itemsOf(
        saved: SavedQueue,
        tracks: List<PlayableTrack>,
        proceed: () -> Boolean,
    ): MediaItemsWithStartPosition {
        if (!proceed()) return MediaItemsWithStartPosition(emptyList(), 0, 0L)
        val items = MysteryResume.restore(saved.mystery, tracks, sleeve.labels(), mystery)
        val current = saved.keys.getOrNull(saved.index)
        val index = items.indexOfFirst { it.mediaId == current }
        return if (index >= 0) {
            MediaItemsWithStartPosition(items, index, saved.positionMs)
        } else {
            MediaItemsWithStartPosition(items, 0, 0L)
        }
    }

    suspend fun sidePlanOf(items: List<MediaItem>): SidePlan? {
        if (items.isEmpty() || !settings.listenBySide.first()) return null
        val albumKeys = items.map { it.mediaMetadata.extras?.getString(MediaItems.EXTRA_ALBUM_KEY) }.distinct()
        val albumKey = albumKeys.singleOrNull()?.takeIf { it.isNotBlank() } ?: return null
        val sides = AlbumSides.of(repository.tracksOf(albumKey))
        return SidePlan.of(sides, items.map { it.mediaId })
    }

    private suspend fun resumeItem(): MediaItem? {
        val saved = playbackState.load() ?: return null
        val metadata = MediaMetadata.Builder()
            .setTitle(saved.title.ifBlank { context.getString(R.string.app_name) })
            .setArtist(saved.artist)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .build()
        return MediaItem.Builder().setMediaId(BrowseIds.RESUME).setMediaMetadata(metadata).build()
    }

    suspend fun resolveEach(items: List<MediaItem>): List<MediaItem> {
        fun keyOf(item: MediaItem): String? = when (val node = BrowseIds.parse(item.mediaId)) {
            is BrowseNode.Track -> node.key
            null -> item.mediaId.takeIf { it.isNotBlank() }
            else -> null
        }
        val missing = items.filter { it.localConfiguration == null }.mapNotNull(::keyOf)
        val fetched = if (missing.isEmpty()) {
            emptyMap()
        } else {
            val metadata = missing.mapNotNull { runCatching { repository.metadata(it) }.getOrNull() }
            playable(metadata).associateBy { it.mediaId }
        }
        return items.mapNotNull { item ->
            if (item.localConfiguration != null) item else keyOf(item)?.let { fetched[it] }
        }
    }

    private suspend fun listChildren(node: BrowseNode?): List<MediaItem> = when (node) {
        BrowseNode.Root -> topLevel()
        BrowseNode.Artists -> repository.currentMusicSection()?.let { section ->
            repository.artists(section.key).map { folderFor(BrowseNode.Artist(it.ratingKey), it) }
        }.orEmpty()
        BrowseNode.Albums -> repository.currentMusicSection()?.let { section ->
            repository.albums(section.key).map { folderFor(BrowseNode.Album(it.ratingKey), it) }
        }.orEmpty()
        BrowseNode.Playlists -> repository.playlists().map { folderFor(BrowseNode.Playlist(it.ratingKey), it) }
        BrowseNode.Radios -> (neverPlayedStations() + runCatching { repository.stations() }.getOrDefault(emptyList())).map { station ->
            val metadata = MediaMetadata.Builder()
                .setTitle(station.title ?: context.getString(R.string.radio_library))
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                .build()
            MediaItem.Builder().setMediaId(BrowseIds.of(BrowseNode.Station(station.key))).setMediaMetadata(metadata).build()
        }
        is BrowseNode.Artist -> repository.albumsOf(node.key).map { folderFor(BrowseNode.Album(it.ratingKey), it) }
        is BrowseNode.Album, is BrowseNode.Playlist, BrowseNode.FiveStars -> tracksOf(node).map { trackItem(node, it) }
        BrowseNode.Recent -> listOfNotNull(resumeItem())
        BrowseNode.Resume, is BrowseNode.Track, is BrowseNode.Station, null -> emptyList()
    }

    private fun neverPlayedStations(): List<Station> = listOf(
        Station(NEVER_PLAYED_STATION, context.getString(R.string.never_played)),
        Station(NEVER_PLAYED_ALBUMS_STATION, context.getString(R.string.never_played_albums)),
    )

    private suspend fun topLevel(): List<MediaItem> = listOf(
        folder(
            BrowseNode.FiveStars,
            context.getString(if (repository.isJellyfin.first()) R.string.five_stars_jellyfin else R.string.five_stars),
            MediaMetadata.MEDIA_TYPE_PLAYLIST,
        ),
        folder(BrowseNode.Artists, context.getString(R.string.library_artists), MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS),
        folder(BrowseNode.Albums, context.getString(R.string.library_albums), MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
        folder(BrowseNode.Playlists, context.getString(R.string.library_playlists), MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
        folder(BrowseNode.Radios, context.getString(R.string.radios), MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS),
    )

    private suspend fun tracksOf(parent: BrowseNode): List<PlexMetadata> = when (parent) {
        is BrowseNode.Album -> repository.tracksOf(parent.key)
        is BrowseNode.Playlist -> repository.playlistItems(parent.key)
        BrowseNode.FiveStars -> repository.fiveStarTracks()
        else -> emptyList()
    }

    private fun isVoiceRequest(item: MediaItem): Boolean =
        item.localConfiguration == null &&
            item.requestMetadata.mediaUri == null &&
            (item.requestMetadata.searchQuery != null || item.mediaId.isBlank())

    @OptIn(UnstableApi::class)
    private suspend fun voice(request: VoiceRequest): MediaItemsWithStartPosition {
        if (request.isEmpty) {
            val resumed = resumption()
            if (resumed.mediaItems.isNotEmpty()) return resumed
            return MediaItemsWithStartPosition(playable(repository.libraryShuffleTracks()), 0, C.TIME_UNSET)
        }
        val pick = if (VoiceSearch.wantsPlaylist(request)) {
            VoiceSearch.playlist(request, repository.playlists())
        } else {
            val section = repository.currentMusicSection()
                ?: return MediaItemsWithStartPosition(emptyList(), 0, C.TIME_UNSET)
            request.sentence?.let { VoiceSearch.exact(it, repository.search(section.key, it)) }
                ?: VoiceSearch.pick(request, repository.search(section.key, VoiceSearch.term(request)))
        }
        val tracks = when (pick) {
            is VoicePick.Artist -> repository.artistRadioTracks(pick.key)
                .ifEmpty { repository.albumsOf(pick.key).firstOrNull()?.let { repository.tracksOf(it.ratingKey) }.orEmpty() }
            is VoicePick.Album -> repository.tracksOf(pick.key)
            is VoicePick.Playlist -> repository.playlistItems(pick.key)
            is VoicePick.Tracks -> pick.tracks
            VoicePick.None -> emptyList()
        }
        return MediaItemsWithStartPosition(playable(tracks), 0, C.TIME_UNSET)
    }

    suspend fun search(query: String): List<MediaItem> {
        if (query.isBlank()) return emptyList()
        val scope = runCatching { repository.endpoint().uri }.getOrDefault("") + "|" + repository.musicSectionKey.first()
        return cached("$scope|search|${VoiceSearch.normalize(query)}") {
            val section = repository.currentMusicSection() ?: return@cached emptyList()
            val hubs = repository.search(section.key, query.trim())
            fun of(type: String) = hubs.filter { it.type == type }.flatMap { it.metadata }
            val artists = of("artist").map { grouped(folderFor(BrowseNode.Artist(it.ratingKey), it), R.string.library_artists) }
            val albums = of("album").map { grouped(folderFor(BrowseNode.Album(it.ratingKey), it), R.string.library_albums) }
            val tracks = of("track").map { track ->
                val item = track.parentRatingKey?.takeIf { it.isNotBlank() }
                    ?.let { trackItem(BrowseNode.Album(it), track) }
                    ?: looseTrack(track)
                grouped(item, R.string.library_tracks)
            }
            tracks + albums + artists
        }
    }

    private fun looseTrack(track: PlexMetadata): MediaItem {
        val item = trackItem(BrowseNode.Album(""), track)
        return item.buildUpon().setMediaId(track.ratingKey).build()
    }

    @OptIn(UnstableApi::class)
    private fun grouped(item: MediaItem, group: Int): MediaItem {
        val extras = Bundle().apply {
            putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, context.getString(group))
        }
        return item.buildUpon()
            .setMediaMetadata(item.mediaMetadata.buildUpon().setExtras(extras).build())
            .build()
    }

    private suspend fun playable(tracks: List<PlexMetadata>): List<MediaItem> =
        repository.playable(tracks).map(MediaItems::from)

    private fun folderFor(node: BrowseNode, item: PlexMetadata): MediaItem {
        val type = when (node) {
            is BrowseNode.Artist -> MediaMetadata.MEDIA_TYPE_ARTIST
            is BrowseNode.Playlist -> MediaMetadata.MEDIA_TYPE_PLAYLIST
            else -> MediaMetadata.MEDIA_TYPE_ALBUM
        }
        val subtitle = when (node) {
            is BrowseNode.Album -> listOfNotNull(item.parentTitle, item.year?.toString()).joinToString(" · ")
            else -> null
        }
        return folder(node, item.title, type, subtitle, ArtworkProvider.uriFor(item.artwork))
    }

    private fun folder(
        node: BrowseNode,
        title: String,
        type: Int,
        subtitle: String? = null,
        artwork: android.net.Uri? = null,
    ): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle?.takeIf { it.isNotBlank() })
            .setArtworkUri(artwork)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(type)
            .build()
        return MediaItem.Builder().setMediaId(BrowseIds.of(node)).setMediaMetadata(metadata).build()
    }

    private fun trackItem(parent: BrowseNode, track: PlexMetadata): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.trackArtist)
            .setAlbumTitle(track.parentTitle)
            .setTrackNumber(track.index)
            .setArtworkUri(ArtworkProvider.uriFor(track.artwork))
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .build()
        return MediaItem.Builder()
            .setMediaId(BrowseIds.of(BrowseNode.Track(parent, track.ratingKey)))
            .setMediaMetadata(metadata)
            .build()
    }

    private fun keyOf(node: BrowseNode): String = when (node) {
        is BrowseNode.Artist -> node.key
        is BrowseNode.Album -> node.key
        is BrowseNode.Playlist -> node.key
        is BrowseNode.Track -> node.key
        else -> ""
    }

    private suspend fun cached(key: String, load: suspend () -> List<MediaItem>): List<MediaItem> {
        val now = System.currentTimeMillis()
        cacheLock.withLock { cache[key]?.takeIf { now - it.first < CACHE_MS }?.let { return it.second } }
        val items = load()
        cacheLock.withLock { cache[key] = now to items }
        return items
    }

    private companion object {
        const val CACHE_MS = 5 * 60_000L

        val TRUSTED_BROWSER_PACKAGES = setOf(
            "com.google.android.projection.gearhead",
            "com.google.android.autosimulator",
            "com.google.android.carassistant",
            "com.google.android.googlequicksearchbox",
            "com.google.android.wearable.app",
            "com.android.systemui",
            "com.google.android.bluetooth",
        )
    }
}
