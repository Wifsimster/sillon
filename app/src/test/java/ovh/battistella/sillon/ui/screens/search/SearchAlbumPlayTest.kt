package ovh.battistella.sillon.ui.screens.search

import android.app.Application
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ovh.battistella.sillon.data.genres.GenreRepository
import ovh.battistella.sillon.data.home.SearchHomeRepository
import ovh.battistella.sillon.data.network.NetworkMonitor
import ovh.battistella.sillon.data.plex.PlexMetadata
import ovh.battistella.sillon.data.repository.PlexRepository
import ovh.battistella.sillon.data.search.SearchPage
import ovh.battistella.sillon.data.settings.SettingsStore
import ovh.battistella.sillon.data.wear.SleeveWearRepository
import ovh.battistella.sillon.download.DownloadManager
import ovh.battistella.sillon.playback.PlayableTrack
import ovh.battistella.sillon.playback.PlaybackConnection

/** A long press on an album of the search home is a *Play*: it opens on the first track worth hearing. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SearchAlbumPlayTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val online = MutableStateFlow(true)
    private val network = mockk<NetworkMonitor> {
        every { this@mockk.online } returns this@SearchAlbumPlayTest.online
        every { isOnline() } answers { this@SearchAlbumPlayTest.online.value }
    }
    private val repository = mockk<PlexRepository>(relaxed = true) {
        every { session } returns emptyFlow()
        coEvery { tracksOf("album") } returns listOf("t1", "t2").map { PlexMetadata(ratingKey = it, type = "track", title = it) }
        val tracks = slot<List<PlexMetadata>>()
        coEvery { playable(capture(tracks), any()) } answers {
            tracks.captured.map { PlayableTrack(it.ratingKey, "https://server.invalid/${it.ratingKey}", it.title, null, null, null, null, null) }
        }
    }
    private val searchHome = mockk<SearchHomeRepository>(relaxed = true) { every { cached } returns emptyFlow() }
    private val genres = mockk<GenreRepository>(relaxed = true) { every { view } returns emptyFlow() }
    private val sleeveWear = mockk<SleeveWearRepository> { every { levels } returns emptyFlow() }
    private val playback = mockk<PlaybackConnection>(relaxed = true)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun model() = SearchViewModel(
        repository = repository,
        playback = playback,
        searchHome = searchHome,
        genres = genres,
        downloads = mockk<DownloadManager>(relaxed = true),
        settings = mockk<SettingsStore>(relaxed = true),
        network = network,
        sleeveWear = sleeveWear,
    )

    @Test
    fun `typing on while a search runs shows no error`() = runTest(dispatcher) {
        coEvery { repository.currentMusicSection() } coAnswers { awaitCancellation() }
        val model = model()
        val shown = CopyOnWriteArrayList<SearchPage>()
        backgroundScope.launch { model.page.collect { shown += it } }

        model.onQueryChange("syn")
        advanceTimeBy(1_000)
        val deadline = System.nanoTime() + 5_000_000_000
        while (!model.page.value.searching && System.nanoTime() < deadline) Thread.sleep(5)
        assertTrue(model.page.value.searching)
        model.onQueryChange("synth")
        advanceTimeBy(1_000)

        assertTrue("$shown", shown.none { it.failure != null })
    }

    @Test
    fun `a long press on an album picks its start past the 1-star tracks`() {
        val model = model()

        model.playAlbum("album")

        verify(timeout = 5_000) { playback.play(match { it.map(PlayableTrack::ratingKey) == listOf("t1", "t2") }, 0, false, any(), true) }
    }
}
