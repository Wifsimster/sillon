package ovh.battistella.sillon.ui.screens.servers

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import ovh.battistella.sillon.data.plex.PlexResource
import ovh.battistella.sillon.data.repository.PlexRepository
import ovh.battistella.sillon.ui.components.Load

@OptIn(ExperimentalCoroutinesApi::class)
class ServersViewModelTest {
    private val home = PlexResource(name = "Home", clientIdentifier = "h", provides = "server")
    private val holiday = PlexResource(name = "Holiday", clientIdentifier = "o", provides = "server")
    private val repository = mockk<PlexRepository>(relaxed = true) {
        coEvery { servers() } returns listOf(home, holiday)
        coEvery { select(any()) } returns true
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `back on the list after a first pick, another server can be picked`() {
        val model = ServersViewModel(repository).also { it.loadIfIdle() }
        model.select(home)

        coEvery { repository.servers() } returns listOf(holiday)
        model.loadIfIdle()
        assertEquals(Load.Ready(ServersUi(listOf(holiday))), model.state.value)
        model.select(holiday)

        coVerify(exactly = 1) { repository.select(holiday) }
    }

    @Test
    fun `a server that doesn't answer is named, and can be tried again`() {
        coEvery { repository.select(home) } returns false
        val model = ServersViewModel(repository).also { it.loadIfIdle() }
        model.select(home)
        model.loadIfIdle()

        assertEquals(Load.Ready(ServersUi(listOf(home, holiday), unreachable = "Home")), model.state.value)
        model.select(home)
        coVerify(exactly = 2) { repository.select(home) }
    }
}
