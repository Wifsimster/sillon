package ovh.battistella.sillon.ui.navigation

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.io.File
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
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
import ovh.battistella.sillon.data.repository.PlexRepository
import ovh.battistella.sillon.data.settings.SettingsStore
import ovh.battistella.sillon.data.storage.AndroidStorage
import ovh.battistella.sillon.data.update.Release
import ovh.battistella.sillon.download.DownloadManager
import ovh.battistella.sillon.playback.PlayerUiState
import ovh.battistella.sillon.ui.components.Load
import ovh.battistella.sillon.ui.screens.library.AlbumUi
import ovh.battistella.sillon.ui.screens.library.DeletePlaylistDialog
import ovh.battistella.sillon.ui.screens.library.TileUi
import ovh.battistella.sillon.ui.screens.library.TrackCollectionScreen
import ovh.battistella.sillon.ui.screens.library.TrackUi
import ovh.battistella.sillon.ui.screens.listen.ListenScreen
import ovh.battistella.sillon.ui.screens.player.PlayerContent
import ovh.battistella.sillon.ui.screens.player.PlayerControls
import ovh.battistella.sillon.ui.screens.player.RatingUi
import ovh.battistella.sillon.ui.screens.playlist.PlaylistPickerContent
import ovh.battistella.sillon.ui.screens.settings.SettingsScreen
import ovh.battistella.sillon.ui.screens.settings.SettingsViewModel
import ovh.battistella.sillon.ui.screens.update.UpdateCard
import ovh.battistella.sillon.ui.screens.update.UpdatesSettings
import ovh.battistella.sillon.ui.theme.SillonTheme
import ovh.battistella.sillon.update.AppUpdate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "en-w412dp-h915dp-xhdpi")
class EditingRenders {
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

    private val playlist = AlbumUi(
        "Evening mix", null, null, null,
        listOf("Synthetic Track", "Second Song", "Synthetic Track").mapIndexed { i, title ->
            TrackUi("t$i", i + 1, title, "Demo Artist", 200_000L, entryId = "e$i")
        },
    )

    private val lines = (1..14).flatMap { listOf("An invented line, number $it", "with a second half that is long enough to wrap onto two rows") }

    private val release = Release("1.51.0", "", "https://example.org/v1.51.0", "https://example.org/a.apk", "https://example.org/a.txt", 9_400_000L)

    @Test
    fun `tracks go to a playlist of yours or a new one`() {
        val picked = mutableListOf<String>()
        show(dark = true) {
            PlaylistPickerContent(
                Load.Ready(listOf(TileUi("p1", "Evening mix", null, null, 42), TileUi("p2", "Road trip", null, null, 1))),
                saving = false, onRetry = {}, onPick = { picked += it.key }, onCreate = { picked += "new $it" },
            )
        }
        save("playlist-picker-dark")
        compose.onNodeWithText("Road trip").performClick()
        compose.onNodeWithText(text(R.string.playlist_new)).performClick()
        compose.onNodeWithText(text(R.string.playlist_create)).assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("Sunday")
        save("playlist-picker-new-dark")
        compose.onNodeWithText(text(R.string.playlist_create)).performClick()
        assertEquals(listOf("p2", "new Sunday"), picked)
    }

    @Test
    fun `playlists that can't be loaded offer a retry`() {
        var retried = 0
        show(dark = false) {
            PlaylistPickerContent(Load.Failed("timeout"), saving = false, onRetry = { retried++ }, onPick = {}, onCreate = {})
        }
        save("playlist-picker-failed-light")
        compose.onNodeWithText(text(R.string.action_retry)).performClick()
        assertEquals(1, retried)
    }

    @Test
    fun `a track leaves the playlist by its own entry`() {
        val done = mutableListOf<String>()
        val fakes = ListenFakes()
        show(dark = true) {
            fakes.Provide {
                TrackCollectionScreen(
                    state = Load.Ready(playlist),
                    nowPlayingKey = null,
                    onBack = {},
                    onRetry = {},
                    onPlay = {},
                    onShuffle = {},
                    contentPadding = PaddingValues(),
                    onQueueTrack = { _, _ -> },
                    onAddToPlaylist = { done += "add $it" },
                    onRemoveTrack = { done += "remove $it" },
                )
            }
        }
        compose.onAllNodesWithText("Synthetic Track")[1].performTouchInput { longClick() }
        save("playlist-track-menu-dark")
        compose.onNodeWithText(text(R.string.playlist_remove)).performClick()
        compose.onAllNodesWithText("Synthetic Track")[0].performTouchInput { longClick() }
        compose.onNodeWithText(text(R.string.playlist_add)).performClick()
        assertEquals(listOf("remove e2", "add t0"), done)
    }

    @Test
    fun `deleting a playlist asks first`() {
        val done = mutableListOf<String>()
        show(dark = false) { DeletePlaylistDialog("Evening mix", onDismiss = { done += "no" }, onDelete = { done += "yes" }) }
        save("playlist-delete-light")
        compose.onNodeWithText(text(R.string.playlist_delete_confirm)).performClick()
        assertEquals(listOf("yes"), done)
    }

    @Test
    fun `the lyrics take the place of the cover and go away again`() {
        show(dark = true) { Player() }
        compose.onNodeWithText(lines.first()).assertDoesNotExist()
        compose.onNodeWithContentDescription(text(R.string.lyrics_show)).performClick()
        save("player-lyrics-dark")
        compose.onNodeWithText(lines.first()).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.lyrics_hide)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(lines.first()).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "fr-w360dp-h640dp-xhdpi")
    fun `on a small screen the lyrics leave the controls in place`() {
        show(dark = false) { Player(shown = true) }
        save("player-lyrics-small-fr")
        listOf(R.string.player_pause, R.string.queue_open, R.string.lyrics_hide, R.string.action_back)
            .forEach { compose.onNodeWithContentDescription(text(it)).assertIsDisplayed() }
        compose.onNodeWithText(lines.first()).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en-w915dp-h412dp-land-xhdpi")
    fun `in landscape the lyrics sit beside the controls`() {
        show(dark = true) { Player(shown = true) }
        save("player-lyrics-landscape")
        compose.onNodeWithText(lines.first()).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.player_pause)).assertIsDisplayed()
    }

    @Test
    fun `without lyrics there is no button`() {
        show(dark = true) { Player(shown = true, lyrics = emptyList()) }
        compose.onNodeWithContentDescription(text(R.string.lyrics_show)).assertDoesNotExist()
        compose.onNodeWithContentDescription(text(R.string.lyrics_hide)).assertDoesNotExist()
    }

    @Test
    fun `the update card follows the download`() {
        val done = mutableListOf<String>()
        show(dark = false) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(
                    AppUpdate.Available(release),
                    AppUpdate.Downloading(release, 0.42f),
                    AppUpdate.Ready(release, File("x")),
                    AppUpdate.Failed(release),
                ).forEach { UpdateCard(it, onDownload = { done += "download" }, onDismiss = { done += "hide" }) }
            }
        }
        save("update-cards-light")
        compose.onNodeWithText(text(R.string.update_download)).performClick()
        compose.onNodeWithText(text(R.string.action_retry)).performClick()
        compose.onAllNodesWithContentDescription(text(R.string.update_dismiss))[0].performClick()
        assertEquals(listOf("download", "download", "hide"), done)
    }

    @Test
    @Config(qualifiers = "fr-w412dp-h915dp-xhdpi")
    fun `a new version shows on Listen`() {
        val fakes = ListenFakes()
        show(dark = true) {
            fakes.Provide {
                ListenScreen(
                    onFiveStarsList = {},
                    contentPadding = PaddingValues(),
                    update = { UpdateCard(AppUpdate.Available(release), onDownload = {}, onDismiss = {}) },
                )
            }
        }
        save("update-listen-fr")
        compose.onNodeWithText(context.getString(R.string.update_available, "1.51.0")).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "fr-w412dp-h1700dp-xhdpi")
    fun `the settings say which version runs and let notices be turned off`() {
        val repository = mockk<PlexRepository> { coEvery { currentServerId() } returns "s" }
        val downloads = mockk<DownloadManager>(relaxed = true) { every { observe("s") } returns flowOf(emptyList()) }
        val model = SettingsViewModel(SettingsStore(AndroidStorage(context)), downloads, repository)
        val done = mutableListOf<String>()
        show(dark = false) {
            SettingsScreen(
                onBack = {}, onDownloads = {}, contentPadding = PaddingValues(), viewModel = model,
                updates = {
                    Column {
                        UpdatesSettings("1.50.0", AppUpdate.UpToDate, true, { done += "check" }, {}, { done += "notices $it" })
                        UpdatesSettings("1.50.0", AppUpdate.Available(release), false, {}, {}, {})
                    }
                },
            )
        }
        save("update-settings-fr")
        compose.onNodeWithText(text(R.string.update_check)).performClick()
        compose.onAllNodesWithText(text(R.string.settings_update_notices))[0].performClick()
        assertEquals(listOf("check", "notices false"), done)
    }

    private fun text(id: Int) = context.getString(id)

    @Composable
    private fun Player(shown: Boolean = false, lyrics: List<String> = lines) {
        var reading by remember { mutableStateOf(shown) }
        PlayerContent(
            state = playing,
            startingRadio = false,
            mystery = null,
            mysteryStarting = false,
            keeping = false,
            keep = null,
            wear = null,
            controls = NoControls,
            onClose = {},
            onTogether = {},
            rating = RatingUi("t1", 4),
            onOutput = {},
            onQueue = {},
            lyrics = lyrics,
            lyricsShown = reading,
            onLyrics = { reading = it },
            onAddToPlaylist = {},
        )
    }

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
