package ovh.battistella.sillon.desktop

import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import ovh.battistella.sillon.data.plex.ServerKind
import ovh.battistella.sillon.data.plex.TimelineState

class ReportPlaybackTest {
    @get:Rule val folder = TemporaryFolder()

    private lateinit var fixture: ServerFixture

    @Before
    fun setUp() {
        fixture = ServerFixture(folder.root) { null }
        fixture.signIn(ServerKind.JELLYFIN)
    }

    @After
    fun tearDown() = fixture.close()

    private suspend fun report(key: String, state: TimelineState) =
        fixture.repository.reportPlayback(fixture.endpoint(ServerKind.JELLYFIN), key, state, 0, 1_000, false)

    private fun sent() = fixture.requests.map { it.first }

    @Test
    fun `a track shown paused is not counted as played`() = runTest {
        report("a", TimelineState.Paused)
        assertTrue(sent().isEmpty())
        report("a", TimelineState.Playing)
        report("a", TimelineState.Paused)
        assertEquals(listOf("/Sessions/Playing", "/Sessions/Playing/Progress"), sent())
    }

    @Test
    fun `the end of the previous track does not start the current one again`() = runTest {
        report("a", TimelineState.Playing)
        report("b", TimelineState.Playing)
        report("a", TimelineState.Stopped)
        report("b", TimelineState.Playing)
        report("b", TimelineState.Stopped)
        report("b", TimelineState.Playing)
        assertEquals(
            listOf(
                "/Sessions/Playing",
                "/Sessions/Playing",
                "/Sessions/Playing/Stopped",
                "/Sessions/Playing/Progress",
                "/Sessions/Playing/Stopped",
                "/Sessions/Playing",
            ),
            sent(),
        )
    }
}
