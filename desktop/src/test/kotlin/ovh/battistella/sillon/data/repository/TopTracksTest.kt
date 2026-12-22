package ovh.battistella.sillon.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test
import ovh.battistella.sillon.data.plex.PlexMetadata

class TopTracksTest {
    private fun track(key: String, title: String, albumArtist: String? = "Queen", performer: String? = null) =
        PlexMetadata(ratingKey = key, title = title, grandparentTitle = albumArtist, originalTitle = performer)

    private fun kept(vararg tracks: PlexMetadata) = TopTracks.withoutRepeats(tracks.toList()).map { it.ratingKey }

    @Test
    fun `a song on several albums is played once, at its best rank`() {
        assertEquals(
            listOf("1", "3"),
            kept(track("1", "Bohemian Rhapsody"), track("2", "Bohemian rhapsody "), track("3", "Radio Ga Ga"), track("4", "Bohemian Rhapsody")),
        )
    }

    @Test
    fun `a compilation and a remaster are the same song`() {
        assertEquals(
            listOf("1"),
            kept(
                track("1", "Under Pressure"),
                track("2", "Under Pressure", "Various Artists", "Queen & David Bowie"),
                track("3", "Under Pressure - Remastered 2011"),
                track("4", "Under Pressure (2011 Remaster)"),
                track("5", "Under Pressure [Remastered]"),
            ),
        )
    }

    @Test
    fun `other artists and other versions stay`() {
        assertEquals(
            listOf("1", "2", "3", "4"),
            kept(
                track("1", "Hurt"),
                track("2", "Hurt", "Johnny Cash"),
                track("3", "Hurt (Live)"),
                track("4", "Hurt - Remix"),
            ),
        )
    }

    @Test
    fun `tracks that cannot be told apart by name stay`() {
        assertEquals(
            listOf("1", "2", "3", "4", "5", "6"),
            kept(
                track("1", "Intro", null),
                track("2", "Intro", null),
                track("3", "Intro", "Various Artists"),
                track("4", "Intro", "Various Artists"),
                track("5", "???"),
                track("6", "..."),
            ),
        )
    }

    @Test
    fun `the queue is cut after the repeats are gone`() {
        val tracks = (0 until TopTracks.POOL).map { track("$it", "Song ${it / 2}") }
        val kept = TopTracks.withoutRepeats(tracks)
        assertEquals(TopTracks.BATCH, kept.size)
        assertEquals("198", kept.last().ratingKey)
    }
}
