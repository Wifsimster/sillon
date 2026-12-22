package ovh.battistella.sillon.playback

import android.app.Application
import android.os.Bundle
import android.provider.MediaStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ovh.battistella.sillon.data.plex.PlexHub
import ovh.battistella.sillon.data.plex.PlexMetadata

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class VoiceSearchTest {
    private val artist = PlexMetadata(ratingKey = "ar1", type = "artist", title = "Synthetic Band")
    private val otherArtist = PlexMetadata(ratingKey = "ar2", type = "artist", title = "Synthetic Band Tribute")
    private val album = PlexMetadata(ratingKey = "al1", type = "album", title = "Night Drive", parentTitle = "Synthetic Band")
    private val cover = PlexMetadata(ratingKey = "al2", type = "album", title = "Night Drive", parentTitle = "Cover Crew")
    private val song = PlexMetadata(ratingKey = "t1", type = "track", title = "Night Drive", grandparentTitle = "Synthetic Band")
    private val coverSong = PlexMetadata(ratingKey = "t2", type = "track", title = "Night Drive", grandparentTitle = "Cover Crew")
    private val bandSong = PlexMetadata(ratingKey = "t3", type = "track", title = "Synthetic Bandwagon", grandparentTitle = "Someone Else")

    private fun hubs(vararg items: PlexMetadata) =
        items.groupBy { it.type }.map { (type, metadata) -> PlexHub(type = type, metadata = metadata) }

    private fun extras(vararg pairs: Pair<String, String>) = Bundle().apply { pairs.forEach { putString(it.first, it.second) } }

    @Test
    fun `an empty request is empty, with or without a blank query`() {
        assertTrue(VoiceRequest.from(null, null).isEmpty)
        assertTrue(VoiceRequest.from("  ", Bundle()).isEmpty)
    }

    @Test
    fun `the assistant's separate fields are read`() {
        val request = VoiceRequest.from(
            "night drive synthetic band",
            extras(
                MediaStore.EXTRA_MEDIA_FOCUS to MediaStore.Audio.Media.ENTRY_CONTENT_TYPE,
                MediaStore.EXTRA_MEDIA_TITLE to "Night Drive",
                MediaStore.EXTRA_MEDIA_ARTIST to "Synthetic Band",
            ),
        )
        assertEquals(VoiceFocus.Track, request.focus)
        assertEquals("Night Drive", VoiceSearch.term(request))
        assertEquals("Synthetic Band", request.artist)
    }

    @Test
    fun `a title by an artist is split when the assistant sends only the sentence`() {
        val request = VoiceRequest.from("Night Drive by Synthetic Band", null)
        assertEquals("Night Drive", request.title)
        assertEquals("Synthetic Band", request.artist)
        assertEquals("Night Drive", VoiceSearch.term(request))
    }

    @Test
    fun `a title with by in it is found whole before being cut in two`() {
        val request = VoiceRequest.from("Stand By Me", null)
        val whole = PlexMetadata(ratingKey = "t9", type = "track", title = "Stand by Me", grandparentTitle = "Synthetic Band")
        assertEquals("Stand By Me", request.sentence)
        assertEquals(VoicePick.Tracks(listOf(whole)), VoiceSearch.exact("Stand By Me", hubs(whole, song)))
        assertEquals(null, VoiceSearch.exact("Night Drive by Synthetic Band", hubs(song, album, artist)))
    }

    @Test
    fun `a song with an artist plays that artist's version first`() {
        val request = VoiceRequest.from("Night Drive by Synthetic Band", null)
        val pick = VoiceSearch.pick(request, hubs(song, coverSong))
        assertEquals(listOf("t1"), (pick as VoicePick.Tracks).tracks.map { it.ratingKey })
    }

    @Test
    fun `an artist's name plays the artist, not tracks that share a word with it`() {
        val pick = VoiceSearch.pick(VoiceRequest.from("synthetic band", null), hubs(otherArtist, artist, bandSong))
        assertEquals(VoicePick.Artist("ar1"), pick)
    }

    @Test
    fun `an artist focus picks the closest artist name`() {
        val request = VoiceRequest.from(
            "synthetic band",
            extras(MediaStore.EXTRA_MEDIA_FOCUS to MediaStore.Audio.Artists.ENTRY_CONTENT_TYPE),
        )
        assertEquals(VoicePick.Artist("ar1"), VoiceSearch.pick(request, hubs(otherArtist, artist, song)))
    }

    @Test
    fun `an album focus prefers the album of the named artist`() {
        val request = VoiceRequest.from(
            "night drive",
            extras(
                MediaStore.EXTRA_MEDIA_FOCUS to MediaStore.Audio.Albums.ENTRY_CONTENT_TYPE,
                MediaStore.EXTRA_MEDIA_ALBUM to "Night Drive",
                MediaStore.EXTRA_MEDIA_ARTIST to "Synthetic Band",
            ),
        )
        assertEquals(VoicePick.Album("al1"), VoiceSearch.pick(request, hubs(cover, album)))
    }

    @Test
    fun `free text matching an album title exactly plays the album`() {
        val pick = VoiceSearch.pick(VoiceRequest.from("Night Drive", null), hubs(album, artist))
        assertEquals(VoicePick.Album("al1"), pick)
    }

    @Test
    fun `free text with only partial matches still plays tracks`() {
        val pick = VoiceSearch.pick(VoiceRequest.from("bandwagon", null), hubs(bandSong))
        assertEquals(listOf("t3"), (pick as VoicePick.Tracks).tracks.map { it.ratingKey })
    }

    @Test
    fun `nothing found picks nothing`() {
        assertEquals(VoicePick.None, VoiceSearch.pick(VoiceRequest.from("unknown", null), emptyList()))
    }

    @Test
    fun `a playlist request is matched on the playlists`() {
        val request = VoiceRequest.from(
            "road trip",
            extras(MediaStore.EXTRA_MEDIA_FOCUS to PLAYLIST_CONTENT_TYPE),
        )
        val playlists = listOf(
            PlexMetadata(ratingKey = "p1", type = "playlist", title = "Morning"),
            PlexMetadata(ratingKey = "p2", type = "playlist", title = "Road Trip"),
        )
        assertTrue(VoiceSearch.wantsPlaylist(request))
        assertEquals(VoicePick.Playlist("p2"), VoiceSearch.playlist(request, playlists))
    }

    @Test
    fun `accents and punctuation do not matter`() {
        assertEquals(VoiceSearch.normalize("Beyonce - Deja vu"), VoiceSearch.normalize("Beyoncé: Déjà Vu!"))
    }
}
