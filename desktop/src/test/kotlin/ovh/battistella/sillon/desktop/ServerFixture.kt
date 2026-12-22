package ovh.battistella.sillon.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import ovh.battistella.sillon.data.jellyfin.JellyfinApi
import ovh.battistella.sillon.data.local.DownloadEntity
import ovh.battistella.sillon.data.local.DownloadState
import ovh.battistella.sillon.data.network.NetworkMonitor
import ovh.battistella.sillon.data.plex.PlexApi
import ovh.battistella.sillon.data.plex.PlexDevice
import ovh.battistella.sillon.data.plex.ServerEndpoint
import ovh.battistella.sillon.data.plex.ServerKind
import ovh.battistella.sillon.data.rating.Rater
import ovh.battistella.sillon.data.rating.RatingStore
import ovh.battistella.sillon.data.repository.PlexRepository
import ovh.battistella.sillon.data.session.SelectedServer
import ovh.battistella.sillon.data.session.SessionStore
import ovh.battistella.sillon.data.settings.FiveStarsCache
import ovh.battistella.sillon.data.settings.SettingsStore
import ovh.battistella.sillon.data.wear.SleeveWearCache
import ovh.battistella.sillon.desktop.platform.DesktopStorage
import ovh.battistella.sillon.desktop.platform.JsonDownloadDao
import ovh.battistella.sillon.desktop.platform.NoTrackCache
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

class ServerFixture(folder: File, private val answer: (path: String) -> MockResponse?) {
    val storage = DesktopStorage(File(folder, "data"), File(folder, "local"), installRoot = null)
    val server = MockWebServer()
    val requests = CopyOnWriteArrayList<Pair<String, String>>()
    @Volatile var reachable = true

    private val client = OkHttpClient()
    private val device = PlexDevice("Sillon", "1.0.0", "11", "Windows")
    private val network = object : NetworkMonitor {
        override fun isMetered() = false
        override fun isOnline() = reachable
        override val online = MutableStateFlow(true)
    }
    private val ratings = RatingStore(storage)
    private val fiveStars = FiveStarsCache(storage)
    private val session = SessionStore(storage)
    val settings = SettingsStore(storage)
    val downloads = JsonDownloadDao(File(storage.filesDir, "downloads.json"))
    val repository = PlexRepository(
        api = PlexApi(client, device),
        sessionStore = session,
        downloads = downloads,
        settings = settings,
        network = network,
        jellyfin = JellyfinApi(client, device),
        sleeveWearCache = SleeveWearCache(storage),
        fiveStarsCache = fiveStars,
        listeningCache = NoTrackCache(),
        ratings = ratings,
    )
    val rater = Rater(repository, ratings, fiveStars, network)

    init {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl?.encodedPath.orEmpty()
                requests += path to request.body.readUtf8()
                if (!reachable) return MockResponse().setResponseCode(503)
                return answer(path) ?: MockResponse().setResponseCode(204)
            }
        }
        server.start()
    }

    fun endpoint(kind: ServerKind) = ServerEndpoint(server.url("/").toString().trimEnd('/'), "token", kind, "user-1")

    fun signIn(kind: ServerKind) = runBlocking {
        session.signInJellyfin(SelectedServer(SERVER_ID, "Home", endpoint(kind)))
    }

    fun downloaded(key: String, file: File) = runBlocking {
        downloads.insert(
            listOf(
                DownloadEntity(
                    serverId = SERVER_ID, ratingKey = key, title = "Title $key", artist = null, album = null, albumKey = null,
                    albumArtist = null, trackNumber = null, discNumber = null, durationMs = 10_000, partKey = "/part/$key", thumb = null,
                    state = DownloadState.DONE, filePath = file.absolutePath,
                ),
            ),
        )
    }

    fun close() = server.shutdown()

    companion object {
        const val SERVER_ID = "server"
    }
}
