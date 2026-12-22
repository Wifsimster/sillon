package ovh.battistella.sillon.ui.screens.signin

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import ovh.battistella.sillon.data.jellyfin.JellyfinPublicInfo
import ovh.battistella.sillon.data.jellyfin.JellyfinQuickConnect
import ovh.battistella.sillon.data.plex.PlexPin
import ovh.battistella.sillon.data.repository.PlexRepository
import ovh.battistella.sillon.data.repository.SignInPins

@OptIn(ExperimentalCoroutinesApi::class)
class SignInViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<PlexRepository>()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun pins(code: String) = SignInPins(browser = PlexPin(1, "long-$code"), link = PlexPin(2, code))

    @Test
    fun `signing in again after a sign-out asks for a new code`() = runTest(dispatcher) {
        coEvery { repository.createPins() } returnsMany listOf(pins("AAAA"), pins("BBBB"))
        coEvery { repository.authUrl(any()) } returns "https://auth.test"
        coEvery { repository.completeSignInIfApproved(any()) } returns true
        val model = SignInViewModel(repository)

        model.startIfIdle()
        runCurrent()
        assertEquals(SignInState.Waiting("AAAA", "https://auth.test"), model.state.value)
        model.startIfIdle()
        advanceTimeBy(3_000)
        coVerify(exactly = 1) { repository.createPins() }

        model.startIfIdle()
        runCurrent()
        assertEquals(SignInState.Waiting("BBBB", "https://auth.test"), model.state.value)
        advanceTimeBy(3_000)
    }

    @Test
    fun `an approved quick connect leaves no code behind`() = runTest(dispatcher) {
        val info = JellyfinPublicInfo(id = "s1", serverName = "Home")
        coEvery { repository.findJellyfinServer(any()) } returns ("https://jf.test" to info)
        coEvery { repository.startQuickConnect(any()) } returns JellyfinQuickConnect(code = "1234", secret = "s")
        coEvery { repository.completeQuickConnectIfApproved(any(), any(), any()) } returns true
        val model = JellyfinSignInViewModel(repository)
        model.findServer("jf.test")
        runCurrent()

        model.startQuickConnect()
        runCurrent()
        assertEquals("1234", model.state.value.quickConnectCode)
        advanceTimeBy(4_000)

        assertNull(model.state.value.quickConnectCode)
        assertNull(model.state.value.error)
    }

    @Test
    fun `asking for another code isn't an error`() = runTest(dispatcher) {
        coEvery { repository.findJellyfinServer(any()) } returns ("https://jf.test" to JellyfinPublicInfo(id = "s1", serverName = "Home"))
        coEvery { repository.startQuickConnect(any()) } coAnswers { CompletableDeferred<JellyfinQuickConnect>().await() }
        val model = JellyfinSignInViewModel(repository)
        model.findServer("jf.test")
        runCurrent()

        model.startQuickConnect()
        runCurrent()
        model.startQuickConnect()
        runCurrent()

        assertNull(model.state.value.error)
        model.changeServer()
        runCurrent()
    }
}
