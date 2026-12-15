package ovh.battistella.sillon.desktop

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import ovh.battistella.sillon.data.jellyfin.JellyfinApi
import ovh.battistella.sillon.data.plex.PlexApi
import ovh.battistella.sillon.data.plex.PlexDevice
import ovh.battistella.sillon.data.plex.PlexHttpException
import ovh.battistella.sillon.data.plex.ServerEndpoint
import ovh.battistella.sillon.data.plex.ServerKind
import ovh.battistella.sillon.desktop.ui.screens.toDeleteFailure

class DeleteRequestsTest {
    private val server = MockWebServer()
    private val device = PlexDevice("Sillon", "1.0.0", "11", "Windows")
    private val plex = PlexApi(OkHttpClient(), device)
    private val jellyfin = JellyfinApi(OkHttpClient(), device)
    private lateinit var plexServer: ServerEndpoint
    private lateinit var jellyfinServer: ServerEndpoint

    @Before
    fun setUp() {
        server.start()
        val uri = server.url("/").toString().trimEnd('/')
        plexServer = ServerEndpoint(uri, "token")
        jellyfinServer = ServerEndpoint(uri, "token", ServerKind.JELLYFIN, "user-1")
    }

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun `plex playlist items carry the entry to take out, not the track`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"MediaContainer": {"Metadata": [
                    {"ratingKey": "10", "title": "Twice", "playlistItemID": 501},
                    {"ratingKey": "10", "title": "Twice", "playlistItemID": 502},
                    {"ratingKey": "11", "title": "Smart"}
                ]}}""",
            ),
        )
        val items = plex.playlistItems("client", plexServer, "7")
        assertEquals(listOf("501", "502", null), items.map { it.playlistEntryId })

        server.enqueue(MockResponse())
        plex.removeFromPlaylist("client", plexServer, "7", "502")
        server.takeRequest()
        val removal = server.takeRequest()
        assertEquals("DELETE", removal.method)
        assertEquals("/playlists/7/items/502", removal.requestUrl!!.encodedPath)
    }

    @Test
    fun `plex deletes a playlist and a track at their own paths`() = runTest {
        server.enqueue(MockResponse())
        server.enqueue(MockResponse())
        plex.deletePlaylist("client", plexServer, "7")
        plex.deleteItem("client", plexServer, "10")
        server.takeRequest().let {
            assertEquals("DELETE", it.method)
            assertEquals("/playlists/7", it.requestUrl!!.encodedPath)
        }
        server.takeRequest().let {
            assertEquals("DELETE", it.method)
            assertEquals("/library/metadata/10", it.requestUrl!!.encodedPath)
        }
    }

    @Test
    fun `jellyfin takes an entry out of a playlist by its entry id`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"Items": [{"Id": "a", "Name": "One", "Type": "Audio", "PlaylistItemId": "e1"}, {"Id": "b", "Name": "Two", "Type": "Audio"}]}""",
            ),
        )
        val items = jellyfin.playlistItems(jellyfinServer, "device", "p1")
        assertEquals("e1", items[0].playlistEntryId)
        assertNull(items[1].playlistEntryId)

        server.enqueue(MockResponse().setResponseCode(204))
        jellyfin.removeFromPlaylist(jellyfinServer, "device", "p1", listOf("e1"))
        server.takeRequest()
        val removal = server.takeRequest()
        assertEquals("DELETE", removal.method)
        assertEquals("/Playlists/p1/Items", removal.requestUrl!!.encodedPath)
        assertEquals("e1", removal.requestUrl!!.queryParameter("entryIds"))
    }

    @Test
    fun `jellyfin deletes an item, and a refusal is told apart from a failure`() = runTest {
        server.enqueue(MockResponse().setResponseCode(204))
        jellyfin.deleteItem(jellyfinServer, "device", "a")
        server.takeRequest().let {
            assertEquals("DELETE", it.method)
            assertEquals("/Items/a", it.requestUrl!!.encodedPath)
        }

        server.enqueue(MockResponse().setResponseCode(403))
        try {
            jellyfin.deleteItem(jellyfinServer, "device", "a")
            fail("expected a refusal")
        } catch (e: PlexHttpException) {
            assertEquals(true, e.toDeleteFailure().refused)
        }
        assertEquals(false, IllegalStateException("offline").toDeleteFailure().refused)
    }
}
