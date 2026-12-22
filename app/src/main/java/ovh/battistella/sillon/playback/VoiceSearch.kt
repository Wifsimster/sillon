package ovh.battistella.sillon.playback

import android.os.Bundle
import android.provider.MediaStore
import ovh.battistella.sillon.data.plex.PlexHub
import ovh.battistella.sillon.data.plex.PlexMetadata
import java.text.Normalizer
import java.util.Locale

data class VoiceRequest(
    val query: String = "",
    val focus: VoiceFocus = VoiceFocus.Any,
    val artist: String? = null,
    val album: String? = null,
    val title: String? = null,
    val playlist: String? = null,
    val genre: String? = null,
    val sentence: String? = null,
) {
    val isEmpty: Boolean
        get() = query.isBlank() && listOf(artist, album, title, playlist, genre).all { it.isNullOrBlank() }

    companion object {
        fun from(query: String?, extras: Bundle?): VoiceRequest {
            fun field(key: String) = extras?.getString(key)?.trim()?.takeIf { it.isNotEmpty() }
            val request = VoiceRequest(
                query = query.orEmpty().trim(),
                focus = VoiceFocus.of(field(MediaStore.EXTRA_MEDIA_FOCUS)),
                artist = field(MediaStore.EXTRA_MEDIA_ARTIST),
                album = field(MediaStore.EXTRA_MEDIA_ALBUM),
                title = field(MediaStore.EXTRA_MEDIA_TITLE),
                playlist = field(EXTRA_PLAYLIST),
                genre = field(MediaStore.EXTRA_MEDIA_GENRE),
            )
            return request.splitBy()
        }
    }

    private fun splitBy(): VoiceRequest {
        if (focus != VoiceFocus.Any || listOf(artist, album, title).any { it != null }) return this
        val parts = query.split(BY, limit = 2)
        if (parts.size != 2 || parts.any { it.isBlank() }) return this
        return copy(title = parts[0].trim(), artist = parts[1].trim(), sentence = query)
    }
}

private val BY = Regex("\\s+by\\s+", RegexOption.IGNORE_CASE)

const val EXTRA_PLAYLIST = "android.intent.extra.playlist"
const val PLAYLIST_CONTENT_TYPE = "vnd.android.cursor.item/playlist"

enum class VoiceFocus {
    Any, Artist, Album, Track, Playlist, Genre;

    companion object {
        fun of(focus: String?): VoiceFocus = when (focus) {
            MediaStore.Audio.Artists.ENTRY_CONTENT_TYPE -> Artist
            MediaStore.Audio.Albums.ENTRY_CONTENT_TYPE -> Album
            MediaStore.Audio.Media.ENTRY_CONTENT_TYPE -> Track
            PLAYLIST_CONTENT_TYPE -> Playlist
            MediaStore.Audio.Genres.ENTRY_CONTENT_TYPE -> Genre
            else -> Any
        }
    }
}

sealed interface VoicePick {
    data object None : VoicePick
    data class Artist(val key: String) : VoicePick
    data class Album(val key: String) : VoicePick
    data class Playlist(val key: String) : VoicePick
    data class Tracks(val tracks: List<PlexMetadata>) : VoicePick
}

object VoiceSearch {
    fun term(request: VoiceRequest): String = when (request.focus) {
        VoiceFocus.Artist -> request.artist ?: request.query
        VoiceFocus.Album -> request.album ?: request.query
        VoiceFocus.Track -> request.title ?: request.query
        VoiceFocus.Playlist -> request.playlist ?: request.query
        VoiceFocus.Genre -> request.genre ?: request.query
        VoiceFocus.Any -> request.title ?: request.album ?: request.artist ?: request.query
    }

    fun wantsPlaylist(request: VoiceRequest): Boolean =
        request.focus == VoiceFocus.Playlist || (request.focus == VoiceFocus.Any && request.playlist != null)

    fun playlist(request: VoiceRequest, playlists: List<PlexMetadata>): VoicePick =
        best(playlists, term(request)) { it.title }?.let { VoicePick.Playlist(it.ratingKey) } ?: VoicePick.None

    fun pick(request: VoiceRequest, hubs: List<PlexHub>): VoicePick {
        val artists = hubs.of("artist")
        val albums = hubs.of("album")
        val tracks = hubs.of("track")
        val term = term(request)
        return when (request.focus) {
            VoiceFocus.Artist -> artistPick(artists, term)
            VoiceFocus.Album -> albumPick(albums, term, request.artist)
            VoiceFocus.Track -> trackPick(tracks, term, request.artist)
            VoiceFocus.Playlist, VoiceFocus.Genre -> anyPick(artists, albums, tracks, term, request.artist)
            VoiceFocus.Any -> when {
                request.title != null -> trackPick(tracks, term, request.artist)
                request.album != null -> albumPick(albums, term, request.artist)
                request.artist != null -> artistPick(artists, term)
                else -> anyPick(artists, albums, tracks, term, null)
            }
        }
    }

    fun exact(sentence: String, hubs: List<PlexHub>): VoicePick? {
        val wanted = normalize(sentence)
        val named = hubs.map { hub -> hub.copy(metadata = hub.metadata.filter { normalize(it.title) == wanted }) }
        return anyPick(named.of("artist"), named.of("album"), named.of("track"), sentence, null).takeIf { it != VoicePick.None }
    }

    private fun anyPick(
        artists: List<PlexMetadata>,
        albums: List<PlexMetadata>,
        tracks: List<PlexMetadata>,
        term: String,
        artist: String?,
    ): VoicePick {
        val wanted = normalize(term)
        artists.firstOrNull { normalize(it.title) == wanted }?.let { return VoicePick.Artist(it.ratingKey) }
        albums.firstOrNull { normalize(it.title) == wanted }?.let { return VoicePick.Album(it.ratingKey) }
        if (tracks.any { normalize(it.title) == wanted }) return trackPick(tracks, term, artist)
        return when {
            tracks.isNotEmpty() -> trackPick(tracks, term, artist)
            albums.isNotEmpty() -> albumPick(albums, term, artist)
            artists.isNotEmpty() -> artistPick(artists, term)
            else -> VoicePick.None
        }
    }

    private fun artistPick(artists: List<PlexMetadata>, term: String): VoicePick =
        best(artists, term) { it.title }?.let { VoicePick.Artist(it.ratingKey) } ?: VoicePick.None

    private fun albumPick(albums: List<PlexMetadata>, term: String, artist: String?): VoicePick {
        val byArtist = artist?.let { name -> albums.filter { matches(it.parentTitle, name) } }.orEmpty()
        val album = best(byArtist.ifEmpty { albums }, term) { it.title }
        return album?.let { VoicePick.Album(it.ratingKey) } ?: VoicePick.None
    }

    private fun trackPick(tracks: List<PlexMetadata>, term: String, artist: String?): VoicePick {
        val byArtist = artist?.let { name -> tracks.filter { matches(it.trackArtist, name) || matches(it.grandparentTitle, name) } }.orEmpty()
        val pool = byArtist.ifEmpty { tracks }
        if (pool.isEmpty()) return VoicePick.None
        val wanted = normalize(term)
        val ranked = pool.sortedBy { rank(normalize(it.title), wanted) }
        return VoicePick.Tracks(ranked)
    }

    private fun <T> best(items: List<T>, term: String, name: (T) -> String): T? {
        val wanted = normalize(term)
        return items.withIndex().minByOrNull { (index, item) -> rank(normalize(name(item)), wanted) * items.size + index }?.value
    }

    private fun rank(name: String, wanted: String): Int = when {
        name == wanted -> 0
        name.startsWith(wanted) || wanted.startsWith(name) -> 1
        name.contains(wanted) || wanted.contains(name) -> 2
        else -> 3
    }

    private fun matches(name: String?, wanted: String): Boolean {
        val a = normalize(name ?: return false)
        val b = normalize(wanted)
        return a.isNotEmpty() && b.isNotEmpty() && (a == b || a.contains(b) || b.contains(a))
    }

    private fun List<PlexHub>.of(type: String): List<PlexMetadata> =
        filter { it.type == type }.flatMap { it.metadata }

    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(DIACRITICS, "")
            .lowercase(Locale.ROOT)
            .replace(PUNCTUATION, " ")
            .trim()
            .replace(SPACES, " ")

    private val DIACRITICS = Regex("\\p{Mn}+")
    private val PUNCTUATION = Regex("[^\\p{L}\\p{N}]+")
    private val SPACES = Regex("\\s+")
}
