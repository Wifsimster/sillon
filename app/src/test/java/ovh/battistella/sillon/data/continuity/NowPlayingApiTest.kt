package ovh.battistella.sillon.data.continuity

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.Instant
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ovh.battistella.sillon.data.jellyfin.JellyfinApi
import ovh.battistella.sillon.data.plex.PlexDevice
import ovh.battistella.sillon.data.plex.PlexHttpException
import ovh.battistella.sillon.data.plex.PlexJson
import ovh.battistella.sillon.data.plex.ServerEndpoint
import ovh.battistella.sillon.data.plex.ServerKind
import ovh.battistella.sillon.data.settings.SavedQueue

class NowPlayingApiTest {
    private val server = MockWebServer()
    private val api = JellyfinApi(OkHttpClient(), PlexDevice("Sillon", "1.0.0", "15", "Pixel"))
    private lateinit var endpoint: ServerEndpoint

    private val state = RemotePlayback.from(
        SavedQueue(listOf("a", "b", "c"), 1, 92_000),
        playing = false,
        deviceId = "pixel",
        deviceName = "Pixel",
        updatedAt = 1_800_000_000_000,
        previousRev = 3,
    )!!

    @Before
    fun setUp() {
        server.start()
        endpoint = ServerEndpoint(server.url("/jf").toString().trimEnd('/'), "tok", ServerKind.JELLYFIN, "user-1")
    }

    @After
    fun tearDown() = server.shutdown()

    private fun prefsWith(value: String?): String =
        buildJsonObject {
            put("Id", "8c1c8e2b")
            put("Client", RemotePlayback.CLIENT)
            put(
                "CustomPrefs",
                buildJsonObject {
                    put("chromecastVersion", "stable")
                    put("homesection0", "smalllibrarytiles")
                    if (value != null) put(RemotePlayback.PREFS_KEY, value)
                },
            )
        }.toString()

    @Test
    fun `reads the state from the user's display preferences`() = runTest {
        server.enqueue(MockResponse().setBody(prefsWith(RemotePlayback.encode(state))))

        val read = api.nowPlaying(endpoint, "pixel")

        assertEquals(state, read)
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/jf/DisplayPreferences/sillon-nowplaying", request.requestUrl!!.encodedPath)
        assertEquals("sillon", request.requestUrl!!.queryParameter("client"))
        assertNull(request.requestUrl!!.queryParameter("userId"))
        assertTrue(request.getHeader("Authorization")!!.contains("Token=\"tok\""))
    }

    @Test
    fun `no state yet reads as nothing`() = runTest {
        server.enqueue(MockResponse().setBody(prefsWith(null)))

        assertNull(api.nowPlaying(endpoint, "pixel"))
    }

    @Test
    fun `a state from another schema reads as nothing`() = runTest {
        server.enqueue(MockResponse().setBody(prefsWith(RemotePlayback.encode(state.copy(schema = 2)))))

        assertNull(api.nowPlaying(endpoint, "pixel"))
    }

    @Test
    fun `display preferences without custom prefs read as nothing`() = runTest {
        server.enqueue(MockResponse().setBody("""{"Id": "x", "Client": "sillon"}"""))

        assertNull(api.nowPlaying(endpoint, "pixel"))
    }

    @Test
    fun `writes the state as one custom pref of its own client`() = runTest {
        server.enqueue(MockResponse().setResponseCode(204))

        api.putNowPlaying(endpoint, "pixel", state)

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/jf/DisplayPreferences/sillon-nowplaying", request.requestUrl!!.encodedPath)
        assertEquals("sillon", request.requestUrl!!.queryParameter("client"))
        val body = PlexJson.parseToJsonElement(request.body.readUtf8()).jsonObject
        val custom = body["CustomPrefs"]!!.jsonObject
        assertEquals(setOf(RemotePlayback.PREFS_KEY), custom.keys)
        assertEquals(state, RemotePlayback.decode(custom[RemotePlayback.PREFS_KEY]!!.jsonPrimitive.content))
        assertFalse(body.containsKey("SortBy"))
    }

    @Test
    fun `a refused write is reported`() = runTest {
        server.enqueue(MockResponse().setResponseCode(401))

        val error = runCatching { api.putNowPlaying(endpoint, "pixel", state) }.exceptionOrNull()

        assertTrue(error is PlexHttpException && error.isUnauthorized)
    }

    @Test
    fun `measures the offset of the server clock`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"RequestReceptionTime": "2027-01-15T08:00:05.000Z", "ResponseTransmissionTime": "2027-01-15T08:00:05.000Z"}""",
            ),
        )
        val local = Instant.parse("2027-01-15T08:00:00.000Z").toEpochMilli()
        val clock = sequenceOf(local, local).iterator()

        val offset = api.serverClockOffsetMs(endpoint, "pixel") { clock.next() }

        assertEquals(5_000L, offset)
        assertEquals("/jf/GetUtcTime", server.takeRequest().requestUrl!!.encodedPath)
    }
}
