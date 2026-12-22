package ovh.battistella.sillon.ui.screens.library

import androidx.lifecycle.SavedStateHandle
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ovh.battistella.sillon.data.repository.PlexRepository
import ovh.battistella.sillon.data.settings.SettingsStore
import ovh.battistella.sillon.data.wear.SleeveWearRepository
import ovh.battistella.sillon.ui.components.Load
import ovh.battistella.sillon.ui.navigation.Routes
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ArtistViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `an artist page the server can't send shows the failure instead of closing the app`() = runTest(dispatcher) {
        val repository = mockk<PlexRepository>(relaxed = true) {
            coEvery { metadata(any()) } throws IOException("no route")
            coEvery { albumsOf(any()) } throws IOException("no route")
        }
        val model = ArtistViewModel(
            savedStateHandle = SavedStateHandle(mapOf(Routes.ARG_KEY to "a1")),
            repository = repository,
            playback = mockk(relaxed = true),
            sleeveWear = mockk<SleeveWearRepository> { every { levels } returns emptyFlow() },
            settings = mockk<SettingsStore> { every { hiddenArtists } returns emptyFlow() },
        )
        advanceUntilIdle()

        assertTrue("${model.state.value}", model.state.value !is Load.Ready && model.state.value != Load.Loading)
    }
}
