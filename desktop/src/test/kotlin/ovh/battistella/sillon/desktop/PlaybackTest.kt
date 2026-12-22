package ovh.battistella.sillon.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import ovh.battistella.sillon.data.plex.ServerKind
import ovh.battistella.sillon.data.settings.PlaybackStateStore
import ovh.battistella.sillon.data.settings.SavedQueue
import ovh.battistella.sillon.desktop.player.EngineState
import ovh.battistella.sillon.desktop.player.Mpv
import ovh.battistella.sillon.desktop.player.Playback
import ovh.battistella.sillon.desktop.player.PlayerEngine
import ovh.battistella.sillon.playback.PlayableTrack
import ovh.battistella.sillon.playback.StreamUrls
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem

class PlaybackTest {
    @get:Rule val folder = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var fixture: ServerFixture
    private lateinit var saved: PlaybackStateStore
    private lateinit var playback: Playback

    @Before
    fun setUp() {
        assumeTrue("libmpv is not installed", Mpv.isAvailable(PlayerEngine.searchDirs()))
        fixture = ServerFixture(folder.root) { path ->
            if (path.endsWith("/Items")) {
                val items = listOf("a", "b", "c").joinToString(",") {
                    """{"Id": "$it", "Name": "Title $it", "Type": "Audio", "RunTimeTicks": 100000000, "MediaSources": [{"Id": "$it", "Container": "wav"}]}"""
                }
                MockResponse().setBody("""{"Items": [$items]}""")
            } else {
                null
            }
        }
        fixture.signIn(ServerKind.JELLYFIN)
        saved = PlaybackStateStore(fixture.storage)
        playback = Playback(fixture.repository, fixture.settings, saved, fixture.rater, scope) { listener, skip ->
            PlayerEngine(Mpv.create(PlayerEngine.searchDirs()), listener, skip, "null")
        }
    }

    @After
    fun tearDown() {
        if (::playback.isInitialized) playback.release()
        scope.cancel()
        if (::fixture.isInitialized) fixture.close()
    }

    private fun song(key: String, seconds: Int = 10): File {
        val file = File(folder.root, "$key.wav")
        val rate = 22_050
        val data = ByteArray(rate * 2 * seconds) { if (it % 40 < 20) 20 else -20 }
        val format = AudioFormat(rate.toFloat(), 16, 1, true, false)
        AudioSystem.write(AudioInputStream(ByteArrayInputStream(data), format, (data.size / 2).toLong()), AudioFileFormat.Type.WAVE, file)
        return file
    }

    private fun track(key: String, seconds: Int) =
        PlayableTrack(key, StreamUrls.ofFile(song(key, seconds)), "Title $key", null, null, null, seconds * 1_000L, null)

    private fun await(what: String, condition: (EngineState) -> Boolean): EngineState {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            playback.state.value.takeIf(condition)?.let { return it }
            Thread.sleep(20)
        }
        throw AssertionError("Timed out waiting for $what: ${playback.state.value}")
    }

    @Test
    fun `a queue restored without the server is not saved over the whole one`() = runBlocking {
        val whole = SavedQueue(listOf("a", "b", "c"), 2, 4_000, "Title c")
        saved.save(whole)
        fixture.downloaded("b", song("b"))
        fixture.reachable = false

        playback.restore()
        await("the downloaded track") { state -> state.queue.map { it.ratingKey } == listOf("b") }
        Thread.sleep(500)
        assertEquals(whole.keys, saved.load()?.keys)

        fixture.reachable = true
        playback.reconnected()
        val restored = await("the whole queue") { it.queue.size == 3 }
        assertEquals(listOf("a", "b", "c"), restored.queue.map { it.ratingKey })
        assertEquals(2, restored.index)
        assertEquals(4_000, restored.positionMs)
        assertFalse(restored.playing)
    }

    @Test
    fun `playing what is downloaded makes it the queue`() = runBlocking {
        saved.save(SavedQueue(listOf("a", "b", "c"), 1, 0, "Title b"))
        fixture.downloaded("b", song("b"))
        fixture.reachable = false
        playback.restore()
        await("the downloaded track") { it.queue.size == 1 }
        playback.playPause()
        await("b playing") { it.playing && it.positionMs > 100 }
        playback.playPause()
        await("paused") { !it.playing }
        val deadline = System.currentTimeMillis() + 5_000
        while (saved.load()?.keys != listOf("b") && System.currentTimeMillis() < deadline) Thread.sleep(20)
        assertEquals(listOf("b"), saved.load()?.keys)
    }

    @Test
    fun `a radio survives a draw that failed`() {
        val draws = AtomicInteger()
        playback.play(listOf(track("a", 1), track("b", 1), track("c", 30))) {
            if (draws.incrementAndGet() < 2) throw IOException("offline")
            listOf(track("d", 30))
        }
        await("the next draw") { state -> state.queue.any { it.ratingKey == "d" } }
        assertTrue(playback.radio.value)
    }
}
