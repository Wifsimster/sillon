package ovh.battistella.sillon.data.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ovh.battistella.sillon.data.genres.GenreAlbum
import ovh.battistella.sillon.data.genres.Genres
import ovh.battistella.sillon.data.plex.PlexHub
import ovh.battistella.sillon.data.plex.PlexMetadata
import ovh.battistella.sillon.data.search.SearchKind.ALBUM
import ovh.battistella.sillon.data.search.SearchKind.ARTIST
import ovh.battistella.sillon.data.search.SearchKind.GENRE
import ovh.battistella.sillon.data.search.SearchKind.PLAYLIST
import ovh.battistella.sillon.data.search.SearchKind.TRACK

class SearchIndexTest {
    private fun album(title: String, artist: String, vararg genres: String) =
        GenreAlbum(key = "$artist/$title", title = title, artist = artist, artistKey = artist, genres = genres.toList())

    private val albums = listOf(
        album("Abbey Road", "The Beatles", "Rock"),
        album("Meet the Beatles!", "The Beatles", "Rock"),
        album("Homogenic", "Björk", "Electronic"),
        album("Back in Black", "AC/DC", "Hard Rock"),
        album("Cœur de pirate", "Cœur de pirate", "Chanson"),
        album("÷", "Ed Sheeran", "Pop"),
        album("Hits", "Various Artists", "Pop"),
        album("Music Has the Right to Children", "Boards of Canada", "Electronic"),
    )
    private val playlists = listOf(PlexMetadata(ratingKey = "p", type = "playlist", title = "Running rock", leafCount = 42))
    private val index = SearchIndex(SearchIndex.library(albums, Genres.group(albums), playlists))

    private fun find(query: String) = index.find(query).map { it.entry.kind to it.entry.title }
    private fun first(query: String) = find(query).firstOrNull()

    @Test
    fun `an artist comes before the albums that carry the name`() {
        assertEquals(listOf(ARTIST to "The Beatles", ALBUM to "Meet the Beatles!", ALBUM to "Abbey Road"), find("beatles"))
    }

    @Test
    fun `accents, ligatures, case and punctuation don't count`() {
        assertEquals(ARTIST to "Björk", first("BJORK"))
        assertEquals(ARTIST to "Cœur de pirate", first("coeur"))
        assertEquals(ARTIST to "AC/DC", first("acdc"))
        assertEquals(ARTIST to "AC/DC", first("ac dc"))
    }

    @Test
    fun `words come in any order, from the title and from the artist`() {
        assertEquals(ALBUM to "Abbey Road", first("beatles abbey"))
        assertEquals(ALBUM to "Abbey Road", first("road abb"))
        assertTrue(find("abbey homogenic").isEmpty())
    }

    @Test
    fun `a spelling mistake is forgiven only for want of better`() {
        assertEquals(ARTIST to "The Beatles", first("beetles"))
        assertEquals(ALBUM to "Homogenic", first("homogneic"))
        assertTrue(find("xyzzy").isEmpty())
        assertTrue(find("bja").isEmpty())
    }

    @Test
    fun `playlists and genres are found too, compilations are no artist`() {
        assertEquals(listOf(GENRE to "Rock", PLAYLIST to "Running rock", GENRE to "Hard Rock").toSet(), find("rock").toSet())
        assertEquals(GENRE to "Rock", first("rock"))
        assertTrue(find("various").none { it.first == ARTIST })
    }

    @Test
    fun `a title made of signs is found as written`() {
        assertEquals(ALBUM to "÷", first("÷"))
        assertTrue(find("  ").isEmpty())
    }

    @Test
    fun `what matches is marked where it was written`() {
        fun marked(query: String) = index.find(query).first().let { hit -> hit.matches.map { hit.entry.title.substring(it) } }
        assertEquals(listOf("Bjö"), marked("bjo"))
        assertEquals(listOf("AC/DC"), marked("acdc"))
        assertEquals(listOf("Cœur"), marked("coeur"))
        assertEquals(listOf("Abb", "Road"), marked("road abb"))
    }

    @Test
    fun `the server completes the library without repeating it`() {
        val local = index.find("beatles")
        val server = SearchIndex.fromServer(
            listOf(
                PlexHub(type = "artist", metadata = listOf(PlexMetadata(ratingKey = "The Beatles", type = "artist", title = "The Beatles"))),
                PlexHub(type = "track", metadata = listOf(PlexMetadata(ratingKey = "t", type = "track", title = "Beatles Medley"), PlexMetadata(ratingKey = "u", type = "track", title = "Get Back"))),
                PlexHub(type = "movie", metadata = listOf(PlexMetadata(ratingKey = "m", type = "movie", title = "Beatles"))),
            ),
        )
        val hits = SearchIndex.merge("beatles", local, server)
        assertEquals(1, hits.count { it.entry.kind == ARTIST })
        assertEquals(listOf("Beatles Medley", "Get Back"), hits.filter { it.entry.kind == TRACK }.map { it.entry.title })
        assertEquals("The Beatles", hits.first().entry.title)
        assertTrue(hits.none { it.entry.key == "m" })
    }

    @Test
    fun `the page opens on the best hit, then a few of each kind`() {
        val hits = (1..6).map { SearchHit(SearchEntry(ALBUM, "a$it", "Album $it"), 2.0 - it * 0.1) } + SearchHit(SearchEntry(ARTIST, "x", "Artist"), 1.0)
        val page = SearchPage("a", hits)
        assertEquals(listOf(ARTIST, ALBUM), page.kinds)
        val lines = page.lines(null)
        assertEquals("a1", (lines.first() as SearchLine.Top).hit.entry.key)
        assertEquals(listOf(SearchLine.Title(ARTIST, 1, more = false), SearchLine.Title(ALBUM, 5, more = true)), lines.filterIsInstance<SearchLine.Title>())
        assertEquals(listOf("x", "a2", "a3", "a4", "a5"), lines.filterIsInstance<SearchLine.Hit>().map { it.hit.entry.key })
        assertEquals(6, page.lines(ALBUM).size)
    }

    @Test
    fun `a big library answers between two key presses`() {
        val many = SearchIndex((1..30_000).map { SearchEntry(ALBUM, "$it", "Record number $it of the long shelf", "Artist ${it % 900}") })
        many.find("warm up")
        val start = System.nanoTime()
        val found = many.find("shelv artist")
        val ms = (System.nanoTime() - start) / 1_000_000
        assertEquals(SearchIndex.LIMIT, found.size)
        assertTrue("$ms ms", ms < 1_500)
    }
}
