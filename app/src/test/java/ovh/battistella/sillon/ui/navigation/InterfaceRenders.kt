package ovh.battistella.sillon.ui.navigation

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ovh.battistella.sillon.R
import ovh.battistella.sillon.data.rating.RatingSend
import ovh.battistella.sillon.data.repository.PlexRepository
import ovh.battistella.sillon.data.settings.SettingsStore
import ovh.battistella.sillon.data.settings.StreamQuality
import ovh.battistella.sillon.data.storage.AndroidStorage
import ovh.battistella.sillon.download.DownloadManager
import ovh.battistella.sillon.playback.PlayerUiState
import ovh.battistella.sillon.ui.components.Load
import ovh.battistella.sillon.ui.components.MiniPlayer
import ovh.battistella.sillon.ui.components.TileGridSkeleton
import ovh.battistella.sillon.ui.components.TrackListSkeleton
import ovh.battistella.sillon.ui.screens.library.AlbumUi
import ovh.battistella.sillon.ui.screens.library.ArtistPage
import ovh.battistella.sillon.ui.screens.library.ArtistUi
import ovh.battistella.sillon.ui.screens.library.ArtistsScreen
import ovh.battistella.sillon.ui.screens.library.ArtistsViewModel
import ovh.battistella.sillon.ui.screens.library.DownloadAction
import ovh.battistella.sillon.ui.screens.library.DownloadStatus
import ovh.battistella.sillon.ui.screens.library.LibraryMenu
import ovh.battistella.sillon.ui.screens.library.LibraryMenuUi
import ovh.battistella.sillon.ui.screens.library.SectionGridUi
import ovh.battistella.sillon.ui.screens.library.TileUi
import ovh.battistella.sillon.ui.screens.library.TrackCollectionScreen
import ovh.battistella.sillon.ui.screens.library.TrackUi
import ovh.battistella.sillon.ui.screens.listen.ListenScreen
import ovh.battistella.sillon.ui.screens.listen.RecentSection
import ovh.battistella.sillon.ui.screens.player.PlayerContent
import ovh.battistella.sillon.ui.screens.player.PlayerControls
import ovh.battistella.sillon.ui.screens.player.RatingUi
import ovh.battistella.sillon.ui.screens.settings.SettingsScreen
import ovh.battistella.sillon.ui.screens.settings.SettingsViewModel
import ovh.battistella.sillon.ui.theme.SillonTheme

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "fr-w412dp-h915dp-xhdpi")
class InterfaceRenders {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(RegisterActivity()).around(compose)

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private val playing = PlayerUiState(
        isConnected = true,
        currentKey = "t1",
        title = "Synthetic Track",
        artist = "Demo Artist",
        album = "Demo Album",
        isPlaying = true,
        positionMs = 64_000,
        durationMs = 215_000,
        hasNext = true,
        hasPrevious = true,
    )

    @Test
    fun `the mini player floats above the bottom bar and opens the player`() {
        var opened = 0
        val fakes = ListenFakes()
        show(dark = true) {
            fakes.Provide {
                Scaffold(
                    bottomBar = {
                        Column(Modifier.background(MaterialTheme.colorScheme.background)) {
                            MiniPlayer(playing, { opened++ }, {}, {}, Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                            SillonNavigationBar(Routes.LISTEN) {}
                        }
                    },
                ) { ListenScreen(onFiveStarsList = {}, contentPadding = it) }
            }
        }
        save("mini-player-fr")

        compose.onNode(hasText("Synthetic Track") and hasClickAction()).performClick()

        assertEquals(1, opened)
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h640dp-xhdpi")
    fun `on a small screen the cover shrinks and every control stays on screen`() {
        show(dark = true) { Player(RatingUi("t1", 5, RatingSend.FAILED)) }

        listOf(R.string.player_previous, R.string.player_pause, R.string.player_next, R.string.auto_repeat_off, R.string.output_open, R.string.queue_open)
            .forEach { compose.onNodeWithContentDescription(context.getString(it)).assertIsDisplayed() }
        compose.onNodeWithText("Synthetic Track").assertIsDisplayed()
        save("player-small-fr")
    }

    @Test
    @Config(qualifiers = "fr-w915dp-h412dp-land-xhdpi")
    fun `in landscape every control stays on screen`() {
        show(dark = true) { Player(RatingUi("t1", 4)) }

        listOf(R.string.player_previous, R.string.player_pause, R.string.player_next, R.string.auto_repeat_off, R.string.queue_open)
            .forEach { compose.onNodeWithContentDescription(context.getString(it)).assertIsDisplayed() }
        val pause = compose.onNodeWithContentDescription(context.getString(R.string.player_pause)).fetchSemanticsNode().boundsInRoot
        assertTrue(pause.left > compose.onRoot().fetchSemanticsNode().size.width / 2)
        save("player-landscape-fr")
    }

    @Test
    fun `a quality is chosen in a dialog, and the settings show it`() {
        val repository = mockk<PlexRepository> { coEvery { currentServerId() } returns "s" }
        val downloads = mockk<DownloadManager>(relaxed = true) { every { observe("s") } returns flowOf(emptyList()) }
        val model = SettingsViewModel(SettingsStore(AndroidStorage(context)), downloads, repository)
        show(dark = false) { SettingsScreen(onBack = {}, onDownloads = {}, contentPadding = PaddingValues(), viewModel = model) }

        compose.onNodeWithText(context.getString(R.string.settings_quality_wifi)).performClick()
        save("settings-quality-fr")
        compose.onNodeWithText(context.getString(R.string.settings_quality_kbps, 192)).performClick()

        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            model.wifiQuality.value == StreamQuality.KBPS_192
        }
        compose.onNodeWithText(context.getString(R.string.settings_quality_kbps, 192)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.settings_quality_kbps, 128)).assertDoesNotExist()
    }

    @Test
    fun `the artists page opens an artist and goes back`() {
        val artists = (1..9).map { TileUi("a$it", "Demo Artist $it", null, null) }
        val model = mockk<ArtistsViewModel>(relaxed = true) {
            every { state } returns MutableStateFlow(Load.Ready(SectionGridUi("Music", artists)))
        }
        val done = mutableListOf<String>()
        val fakes = ListenFakes()
        show(dark = true) {
            fakes.Provide {
                ArtistsScreen(onArtist = { done += it }, onBack = { done += "back" }, contentPadding = PaddingValues(), viewModel = model)
            }
        }
        save("artists-fr")

        compose.onNodeWithText("Demo Artist 2").performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.action_back)).performClick()

        assertEquals(listOf("a2", "back"), done)
    }

    @Test
    fun `swipes on the mini player change the track and open the player`() {
        val done = mutableListOf<String>()
        show(dark = true) {
            MiniPlayer(playing, { done += "open" }, {}, { done += "next" }, Modifier.testTag("mini"), onPrevious = { done += "previous" })
        }

        compose.onNodeWithTag("mini").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onNodeWithTag("mini").performTouchInput { swipeRight() }
        compose.waitForIdle()
        compose.onNodeWithTag("mini").performTouchInput { swipeUp() }
        compose.waitForIdle()

        assertEquals(listOf("next", "previous", "open"), done)
    }

    @Test
    fun `the player closes with a swipe down and opens the artist and the album`() {
        val done = mutableListOf<String>()
        show(dark = true) {
            Player(RatingUi("t1", 4), onClose = { done += "close" }, onArtist = { done += "artist" }, onAlbum = { done += "album" })
        }
        save("player-fr")

        compose.onNodeWithText("Demo Artist").performClick()
        compose.onNodeWithText("Demo Album").performClick()
        compose.onRoot().performTouchInput { swipeDown() }
        compose.waitForIdle()

        assertEquals(listOf("artist", "album", "close"), done)
    }

    @Test
    fun `a track that loads can be paused`() {
        var pressed = 0
        show(dark = true) { MiniPlayer(playing.copy(isPlaying = false, isBuffering = true), {}, { pressed++ }, {}) }

        compose.onNodeWithContentDescription(context.getString(R.string.player_play)).assertDoesNotExist()
        compose.onNodeWithContentDescription(context.getString(R.string.player_pause)).performClick()

        assertEquals(1, pressed)
    }

    @Test
    fun `the artist page shows the artist, the radio and the albums`() {
        val done = mutableListOf<String>()
        val albums = (1..9).map { TileUi("a$it", "Demo Album $it", "${1990 + it}", null) }
        show(dark = true) {
            ArtistPage(
                state = Load.Ready(ArtistUi("Demo Artist", null, albums, listOf(1991, 1999))),
                hidden = false,
                startingRadio = false,
                onAlbum = { done += it },
                onBack = {},
                onRetry = {},
                onRadio = { done += "radio" },
                onHidden = { name, hidden -> done += "$name $hidden" },
                onShareCard = {},
                contentPadding = PaddingValues(),
            )
        }
        save("artist-fr")

        compose.onNodeWithText(context.getString(R.string.artist_radio)).performClick()
        compose.onNodeWithText("Demo Album 1").performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.action_more)).performClick()
        compose.onNodeWithText(context.getString(R.string.artist_hide)).performClick()

        assertEquals(listOf("radio", "a1", "Demo Artist true"), done)
    }

    @Test
    fun `an album keeps its name in the bar once scrolled, and opens its artist`() {
        val tracks = (1..30).map { TrackUi("t$it", it, "Synthetic track $it", null, 240_000, popularity = 0.5f, stars = 4f, plays = 12) }
        val opened = mutableListOf<String>()
        val fakes = ListenFakes()
        show(dark = false) {
            fakes.Provide {
                TrackCollectionScreen(
                    state = Load.Ready(AlbumUi("Demo Album", "Demo Artist", 1977, null, tracks, artistKey = "artist")),
                    nowPlayingKey = "t2",
                    onBack = {},
                    onRetry = {},
                    onPlay = {},
                    onShuffle = {},
                    contentPadding = PaddingValues(),
                    record = true,
                    onQueueTrack = { _, _ -> },
                    onAddToPlaylist = {},
                    onArtist = { opened += it },
                )
            }
        }
        save("album-fr")
        compose.onNodeWithText("Demo Artist").performClick()
        assertEquals(listOf("artist"), opened)

        compose.onNodeWithContentDescription(context.getString(R.string.queue_track_options_of, "Synthetic track 3")).performClick()
        save("album-track-menu-fr")
        compose.onNodeWithText(context.getString(R.string.playlist_add)).performClick()

        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(12)
        compose.waitForIdle()
        save("album-scrolled-fr")
        compose.onNodeWithText("Demo Album").assertIsDisplayed()
    }

    @Test
    fun `removing a download asks first`() {
        var removed = 0
        show(dark = true) { DownloadAction(DownloadStatus(total = 2, done = 2), onDownload = {}, onRemove = { removed++ }) }

        compose.onNodeWithContentDescription(context.getString(R.string.download_remove)).performClick()
        assertEquals(0, removed)
        save("download-remove-fr")
        compose.onNodeWithText(context.getString(R.string.download_remove_confirm)).performClick()

        assertEquals(1, removed)
    }

    @Test
    fun `signing out asks first`() {
        var out = 0
        show(dark = true) { LibraryMenu(LibraryMenuUi(), together = false, onSelect = {}, onChangeServer = {}, onSignOut = { out++ }) }

        compose.onNodeWithContentDescription(context.getString(R.string.action_more)).performClick()
        compose.onNodeWithText(context.getString(R.string.action_sign_out)).performClick()
        assertEquals(0, out)
        compose.onNodeWithText(context.getString(R.string.action_sign_out)).performClick()

        assertEquals(1, out)
    }

    @Test
    fun `listen shows the albums played lately, and a page that loads its outline`() {
        val fakes = ListenFakes()
        val albums = (1..6).map { TileUi("a$it", "Demo Album $it", "Demo Artist", null) }
        var opened = ""
        show(dark = true) {
            fakes.Provide {
                ListenScreen(onFiveStarsList = {}, contentPadding = PaddingValues(), recent = { RecentSection(albums) { opened = it } })
            }
        }
        save("listen-recent-fr")
        compose.onNodeWithContentDescription("Demo Album 1", substring = true).performClick()
        assertEquals("a1", opened)
    }

    @Test
    fun `pages follow each other and the player leaves nothing behind`() {
        lateinit var nav: NavHostController
        show(dark = true) {
            nav = rememberNavController()
            NavHost(
                nav,
                startDestination = Routes.LISTEN,
                enterTransition = { Motion.enter(this) },
                exitTransition = { Motion.exit(this) },
                popEnterTransition = { Motion.popEnter(this) },
                popExitTransition = { Motion.popExit(this) },
            ) {
                listOf(Routes.LISTEN, Routes.SEARCH, Routes.PLAYER, Routes.GENRES).forEach { route -> composable(route) { Text(route) } }
            }
        }
        fun goes(to: String, from: String, half: Boolean, move: () -> Unit) {
            compose.mainClock.autoAdvance = false
            compose.runOnUiThread(move)
            compose.mainClock.advanceTimeBy(120)
            if (half) listOf(to, from).forEach { compose.onNodeWithText(it).assertExists() }
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            compose.onNodeWithText(to).assertIsDisplayed()
            compose.onNodeWithText(from).assertDoesNotExist()
        }
        goes(Routes.PLAYER, Routes.LISTEN, half = true) { nav.navigate(Routes.PLAYER) }
        goes(Routes.LISTEN, Routes.PLAYER, half = true) { nav.popBackStack() }
        goes(Routes.SEARCH, Routes.LISTEN, half = false) { nav.navigate(Routes.SEARCH) }
        goes(Routes.PLAYER, Routes.SEARCH, half = true) { nav.navigate(Routes.PLAYER) }
        goes(Routes.GENRES, Routes.PLAYER, half = true) { nav.navigate(Routes.GENRES) { popUpTo(Routes.PLAYER) { inclusive = true } } }
        goes(Routes.SEARCH, Routes.GENRES, half = false) { nav.popBackStack() }
    }

    @Test
    fun `loading pages show their outline`() {
        show(dark = true) {
            Column {
                TileGridSkeleton(Modifier.weight(1f))
                TrackListSkeleton(Modifier.weight(1f))
            }
        }
        save("skeletons-fr")
    }

    @Composable
    private fun Player(
        rating: RatingUi,
        onClose: () -> Unit = {},
        onArtist: (() -> Unit)? = null,
        onAlbum: (() -> Unit)? = null,
    ) = PlayerContent(
        state = playing,
        startingRadio = false,
        mystery = null,
        mysteryStarting = false,
        keeping = false,
        keep = null,
        wear = null,
        controls = NoControls,
        onClose = onClose,
        onArtist = onArtist,
        onAlbum = onAlbum,
        onTogether = {},
        rating = rating,
        onOutput = {},
        onQueue = {},
    )

    private fun show(dark: Boolean, content: @Composable () -> Unit) {
        compose.setContent {
            SillonTheme(darkTheme = dark) { Surface(color = MaterialTheme.colorScheme.background) { content() } }
        }
        compose.waitForIdle()
    }

    private fun save(name: String) {
        compose.waitForIdle()
        val manager = Class.forName("android.view.WindowManagerGlobal")
        val global = manager.getMethod("getInstance").invoke(null)
        val views = manager.getDeclaredField("mViews").apply { isAccessible = true }.get(global) as List<*>
        val decor = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val at = IntArray(2)
        compose.runOnUiThread {
            views.filterIsInstance<View>().filter { it.isShown }.forEach { view ->
                view.getLocationOnScreen(at)
                canvas.save()
                canvas.translate(at[0].toFloat(), at[1].toFloat())
                view.draw(canvas)
                canvas.restore()
            }
        }
        val dir = File("build/outputs/renders").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private object NoControls : PlayerControls {
        override fun radioFromCurrent() = Unit
        override fun reveal() = Unit
        override fun revealSeen() = Unit
        override fun keepSurprise() = Unit
        override fun anotherSurprise() = Unit
        override fun flipSide() = Unit
        override fun playPause() = Unit
        override fun next() = Unit
        override fun previous() = Unit
        override fun seekTo(positionMs: Long) = Unit
        override fun toggleShuffle() = Unit
        override fun cycleRepeat() = Unit
    }

    private class RegisterActivity : TestWatcher() {
        override fun starting(description: Description) {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }
}
