package ovh.battistella.sillon.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.jetbrains.skia.EncodedImageFormat
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import ovh.battistella.sillon.data.plex.ServerEndpoint
import ovh.battistella.sillon.data.plex.ServerKind
import ovh.battistella.sillon.data.search.SearchKind
import ovh.battistella.sillon.data.session.SelectedServer
import ovh.battistella.sillon.data.session.SessionStore
import ovh.battistella.sillon.desktop.AppGraph
import ovh.battistella.sillon.desktop.i18n.FrenchStrings
import ovh.battistella.sillon.desktop.i18n.LocalStrings
import ovh.battistella.sillon.desktop.platform.DesktopStorage
import ovh.battistella.sillon.desktop.player.Mpv
import ovh.battistella.sillon.desktop.player.PlayerEngine
import ovh.battistella.sillon.desktop.ui.screens.SearchModel
import ovh.battistella.sillon.desktop.ui.theme.Fraunces
import ovh.battistella.sillon.desktop.ui.theme.SillonTheme
import ovh.battistella.sillon.desktop.update.Release
import ovh.battistella.sillon.desktop.update.UpdateState
import ovh.battistella.sillon.playback.PlayableTrack
import ovh.battistella.sillon.ui.kit.StartupFrame

class DesktopRenders {
    @get:Rule val folder = TemporaryFolder()

    private val out = File("build/renders").apply { mkdirs() }
    private val server = MockWebServer()
    private lateinit var graph: AppGraph
    private lateinit var app: AppState

    @Before
    fun setUp() {
        assumeTrue("libmpv is not installed", Mpv.isAvailable(PlayerEngine.searchDirs()))
        System.setProperty("sillon.audio.output", "null")
        System.setProperty("sillon.update.version", "0.0.0")
        server.dispatcher = Library
        server.start()
        System.setProperty("sillon.update.feed", server.url("/updates").toString())
        val storage = DesktopStorage(File(folder.root, "data"), File(folder.root, "local"), installRoot = null)
        val endpoint = ServerEndpoint(server.url("/").toString().trimEnd('/'), "token", ServerKind.JELLYFIN, "user-1")
        runBlocking { SessionStore(storage).signInJellyfin(SelectedServer("server", "Home", endpoint)) }
        graph = AppGraph(storage)
        app = AppState(graph)
        SingletonImageLoader.setUnsafe { context ->
            ImageLoader.Builder(context).components { add(OkHttpNetworkFetcherFactory(callFactory = { graph.client })) }.build()
        }
    }

    @After
    fun tearDown() {
        if (::graph.isInitialized) {
            graph.close()
            server.shutdown()
        }
    }

    @Test
    fun `renders in dark`() = renderAll(dark = true)

    @Test
    fun `renders in light`() = renderAll(dark = false)

    @Test
    fun `renders on a wide screen`() = renderAll(dark = true, width = 1920, height = 1040, name = "wide")

    private fun renderAll(dark: Boolean, width: Int = 1280, height: Int = 820, name: String = if (dark) "dark" else "light") {
        val scene = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CompositionLocalProvider(LocalStrings provides FrenchStrings) {
                SillonTheme(darkTheme = dark) { SillonApp(app) }
            }
        }
        fun save(page: String) {
            val until = System.nanoTime() + SETTLE_NS
            while (System.nanoTime() < until) {
                scene.render(System.nanoTime())
                Thread.sleep(16)
            }
            val data = scene.render(System.nanoTime()).encodeToData(EncodedImageFormat.PNG)!!
            File(out, "$page-$name.png").writeBytes(data.bytes)
        }
        try {
            save("listen-idle")
            graph.playback.play(TRACKS, 1)
            save("listen")
            app.reset(Screen.Albums)
            save("albums")
            app.open(Screen.Album("album-2"))
            save("album")
            app.reset(Screen.Search)
            save("search")
            val search = app.current!!.model("search") { scope -> SearchModel(graph, scope) }
            search.setQuery("arti")
            save("search-results")
            search.setFilter(SearchKind.ALBUM)
            save("search-albums")
            search.setQuery("xyzzy")
            save("search-nothing")
            app.reset(Screen.Genres)
            save("genres")
            app.reset(Screen.Settings)
            save("settings")
            app.queueOpen = true
            save("queue")
            app.queueOpen = false
            app.playerOpen = true
            save("player")
        } finally {
            scene.close()
        }
    }

    @Test
    fun `renders the opening and the update`() {
        val release = Release("1.50.0", "", "https://example.invalid/1.50.0", null, null, 0)
        val notices = listOf(
            UpdateState.Downloading(release, 0.42f, quiet = false),
            UpdateState.Ready(release, File("x")),
            UpdateState.Failed(release),
            UpdateState.NotInstalled("1.50.0", ""),
            UpdateState.Idle,
        ).mapNotNull { updateNotice(it, release, restartFailed = false, FrenchStrings) }
        listOf(true, false).forEach { dark ->
            val name = if (dark) "dark" else "light"
            still("update-card-$name", 280, 760, dark) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerLow).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    notices.forEach { UpdateNoticeCard(it, {}, {}, {}, {}) }
                }
            }
            still("update-curtain-$name", 640, 400, dark) { UpdateCurtainFrame("1.50.0", { 40f }) }
            listOf(0f, 0.3f, 0.6f, 1f).forEachIndexed { i, at -> still("startup-$i-$name", 640, 480, dark) { StartupFrame({ at }, Fraunces) } }
        }
    }

    private fun still(name: String, width: Int, height: Int, dark: Boolean, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(width, height, Density(1f)) {
            CompositionLocalProvider(LocalStrings provides FrenchStrings) { SillonTheme(darkTheme = dark) { Surface { content() } } }
        }
        try {
            scene.render(0)
            File(out, "$name.png").writeBytes(scene.render(1_000_000_000).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        } finally {
            scene.close()
        }
    }

    private object Library : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
            val url = request.requestUrl ?: return MockResponse().setResponseCode(404)
            val path = url.encodedPath
            val types = url.queryParameter("includeItemTypes").orEmpty()
            return when {
                path.contains("/Images/") -> MockResponse().setHeader("Content-Type", "image/png").setBody(Buffer().write(cover(path)))
                path.startsWith("/stream/") -> MockResponse().setHeader("Content-Type", "audio/wav").setBody(Buffer().write(TONE))
                path.endsWith("/Views") || path.endsWith("UserViews") ->
                    items("""{"Id": "music", "Name": "Musique", "Type": "CollectionFolder", "CollectionType": "music"}""")
                path.endsWith("/Artists/AlbumArtists") -> items(*(0 until 8).map(::artist).toTypedArray())
                path.contains("/Items/album-") -> MockResponse().setBody(album(path.substringAfterLast('-').toInt()))
                url.queryParameter("searchTerm") != null -> if (url.queryParameter("searchTerm") == "xyzzy") items() else items(artist(0), album(2), *(0 until 6).map(::track).toTypedArray())
                path.endsWith("/Items") && types.contains("Playlist") -> items(playlist(0), playlist(1))
                path.endsWith("/Items") && types.contains("MusicAlbum") -> items(*(0 until 18).map(::album).toTypedArray())
                path.endsWith("/Items") -> items(*(0 until 10).map(::track).toTypedArray())
                else -> MockResponse().setResponseCode(404)
            }
        }

        private fun items(vararg json: String) =
            MockResponse().setBody("""{"Items": [${json.joinToString(",")}], "TotalRecordCount": ${json.size}}""")

        private fun artist(n: Int) = """{"Id": "artist-$n", "Name": "Artiste ${n + 1}", "Type": "MusicArtist", "ImageTags": {"Primary": "a"}}"""

        private fun playlist(n: Int) = """{"Id": "playlist-$n", "Name": "Playlist ${n + 1}", "Type": "Playlist", "MediaType": "Audio", "ChildCount": 24}"""

        private fun album(n: Int) =
            """{"Id": "album-$n", "Name": "${ALBUMS[n % ALBUMS.size]}", "Type": "MusicAlbum", "AlbumArtist": "Artiste ${n % 5 + 1}",
               "AlbumArtists": [{"Id": "artist-${n % 5}", "Name": "Artiste ${n % 5 + 1}"}],
               "ProductionYear": ${1971 + n * 3}, "Genres": ["${GENRES[n % GENRES.size]}"], "ImageTags": {"Primary": "a"}}"""

        private fun track(n: Int) =
            """{"Id": "track-$n", "Name": "${SONGS[n % SONGS.size]}", "Type": "Audio", "Album": "${ALBUMS[2]}", "AlbumId": "album-2",
               "AlbumArtist": "Artiste 3", "AlbumPrimaryImageTag": "a", "IndexNumber": ${n + 1}, "RunTimeTicks": ${(180 + n * 13) * 10_000_000L},
               "MediaType": "Audio", "Container": "flac", "UserData": {"IsFavorite": ${n == 2}, "PlayCount": ${n * 3}}}"""

        private fun cover(path: String): ByteArray {
            val hue = (path.substringBefore("/Images").substringAfterLast('-').toIntOrNull() ?: 0) * 0.137f % 1f
            val image = BufferedImage(300, 300, BufferedImage.TYPE_INT_RGB)
            val g = image.createGraphics()
            g.paint = GradientPaint(0f, 0f, Color.getHSBColor(hue, 0.5f, 0.75f), 300f, 300f, Color.getHSBColor((hue + 0.12f) % 1f, 0.7f, 0.35f))
            g.fillRect(0, 0, 300, 300)
            g.color = Color(255, 255, 255, 60)
            g.fillOval(90, 90, 120, 120)
            g.dispose()
            return ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
        }
    }

    private val TRACKS: List<PlayableTrack>
        get() = SONGS.mapIndexed { n, title ->
            PlayableTrack("track-$n", server.url("/stream/$n").toString(), title, "Artiste 3", ALBUMS[2], n + 1, 215_000, server.url("/Items/album-2/Images/Primary").toString())
        }

    private companion object {
        const val SETTLE_NS = 1_000_000_000L
        val TONE: ByteArray by lazy {
            val data = ByteArray(8_000 * 215) { if (it % 40 < 20) 20 else -20 }
            val sound = AudioInputStream(ByteArrayInputStream(data), AudioFormat(8_000f, 8, 1, false, false), data.size.toLong())
            ByteArrayOutputStream().also { AudioSystem.write(sound, AudioFileFormat.Type.WAVE, it) }.toByteArray()
        }
        val ALBUMS = listOf("Nuit blanche", "Les heures claires", "Face B", "Marée haute", "Dernier métro", "Papier carbone", "Contre-jour", "Sous les toits")
        val SONGS = listOf("Ouverture", "Le grand détour", "Pluie d'été", "Ligne 6", "Avant l'aube", "Un dimanche", "Retour simple", "Fin de bande")
        val GENRES = listOf("Rock", "Jazz", "Électro", "Chanson", "Soul", "Classique")
    }
}
