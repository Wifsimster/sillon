package ovh.battistella.sillon.playback

import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import ovh.battistella.sillon.R
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class TrackRadioQueueTest {
    private fun track(key: String) = PlayableTrack(
        ratingKey = key,
        streamUrl = "https://jf.test/Audio/$key/stream",
        title = "Titre $key",
        artist = "Artiste",
        album = "Album",
        trackNumber = null,
        durationMs = 180_000L,
        artworkUrl = null,
    )

    private fun keys(tracks: List<PlayableTrack>) = tracks.map { it.ratingKey }

    @Test
    fun `the seed is the track playing, never a hidden sleeve or a browse node`() {
        assertEquals("a1", TrackRadio.seed("a1", masked = false))
        assertNull(TrackRadio.seed("a1", masked = true))
        assertNull(TrackRadio.seed("", masked = false))
        assertNull(TrackRadio.seed(null, masked = false))
        assertNull(TrackRadio.seed("artist/42", masked = false))
        assertNull(TrackRadio.seed(BrowseIds.RADIOS, masked = false))
    }

    @Test
    fun `the upcoming tracks leave out the seed and the track playing, once each`() {
        val drawn = listOf(track("seed"), track("b"), track("now"), track("c"), track("b"), track(""))

        assertEquals(listOf("b", "c"), keys(TrackRadio.upcoming(drawn, setOf("seed", "now"))))
    }

    @Test
    fun `a radio drawn from the track playing replaces what comes next`() = runTest {
        var applied: List<PlayableTrack>? = null
        val radio = TrackRadio(online = { true }, draw = { listOf(track(it), track("b"), track("c")) })

        val outcome = radio.start("a", current = { "a" }, apply = { applied = it })

        assertEquals(TrackRadio.Outcome.STARTED, outcome)
        assertEquals(listOf("b", "c"), keys(applied!!))
        assertFalse(radio.starting.value)
    }

    @Test
    fun `nothing to seed from: the server is not asked`() = runTest {
        var asked = false
        val radio = TrackRadio(online = { true }, draw = { asked = true; emptyList() })

        assertEquals(TrackRadio.Outcome.NO_TRACK, radio.start(null, current = { null }, apply = {}))
        assertFalse(asked)
    }

    @Test
    fun `offline the server is not asked and the queue stays`() = runTest {
        var asked = false
        var applied = false
        val radio = TrackRadio(online = { false }, draw = { asked = true; listOf(track("b")) })

        assertEquals(TrackRadio.Outcome.OFFLINE, radio.start("a", current = { "a" }, apply = { applied = true }))
        assertFalse(asked)
        assertFalse(applied)
        assertFalse(radio.starting.value)
    }

    @Test
    fun `a mix with nothing but the track playing leaves the queue alone`() = runTest {
        var applied = false
        val radio = TrackRadio(online = { true }, draw = { listOf(track("a")) })

        assertEquals(TrackRadio.Outcome.EMPTY, radio.start("a", current = { "a" }, apply = { applied = true }))
        assertFalse(applied)
    }

    @Test
    fun `a server error leaves the queue alone and the radio can be tried again`() = runTest {
        var fail = true
        val radio = TrackRadio(online = { true }, draw = { if (fail) throw IOException("down") else listOf(track("b")) })

        assertEquals(TrackRadio.Outcome.FAILED, radio.start("a", current = { "a" }, apply = {}))
        fail = false
        assertEquals(TrackRadio.Outcome.STARTED, radio.start("a", current = { "a" }, apply = {}))
    }

    @Test
    fun `a second press while the radio is drawn does nothing`() = runTest(UnconfinedTestDispatcher()) {
        val gate = CompletableDeferred<List<PlayableTrack>>()
        var applied = 0
        var draws = 0
        val radio = TrackRadio(online = { true }, draw = { draws++; gate.await() })

        val first = async { radio.start("a", current = { "a" }, apply = { applied++ }) }
        assertTrue(radio.starting.value)
        val second = radio.start("a", current = { "a" }, apply = { applied++ })
        gate.complete(listOf(track("b")))

        assertEquals(TrackRadio.Outcome.BUSY, second)
        assertEquals(TrackRadio.Outcome.STARTED, first.await())
        assertEquals(1, draws)
        assertEquals(1, applied)
        assertFalse(radio.starting.value)
    }

    @Test
    fun `skipped meanwhile: the new track playing is not queued again`() = runTest {
        var applied: List<PlayableTrack>? = null
        val radio = TrackRadio(online = { true }, draw = { listOf(track("b"), track("c"), track("d")) })

        radio.start("a", current = { "c" }, apply = { applied = it })

        assertEquals(listOf("b", "d"), keys(applied!!))
    }

    @Test
    fun `the outcome travels to the phone with the session result`() {
        TrackRadio.Outcome.entries.forEach { outcome ->
            assertEquals(outcome, TrackRadio.outcomeOf(TrackRadio.resultOf(outcome)))
        }
        assertEquals(TrackRadio.Outcome.FAILED, TrackRadio.outcomeOf(null))
    }

    @Test
    fun `every failure says why, a start or a second press says nothing`() {
        assertNull(TrackRadio.messageOf(TrackRadio.Outcome.STARTED))
        assertNull(TrackRadio.messageOf(TrackRadio.Outcome.BUSY))
        assertEquals(R.string.radio_offline, TrackRadio.messageOf(TrackRadio.Outcome.OFFLINE))
        assertEquals(R.string.radio_no_track, TrackRadio.messageOf(TrackRadio.Outcome.NO_TRACK))
        assertEquals(R.string.radio_empty, TrackRadio.messageOf(TrackRadio.Outcome.EMPTY))
        assertEquals(R.string.radio_failed, TrackRadio.messageOf(TrackRadio.Outcome.FAILED))
    }

    @Test
    fun `on the player the track playing goes on and the rest is the radio`() {
        val exo = ExoPlayer.Builder(ApplicationProvider.getApplicationContext()).build()
        try {
            exo.setMediaItems(listOf("x", "a", "y", "z").map { MediaItem.Builder().setMediaId(it).setUri("https://jf.test/$it").build() }, 1, 0L)
            exo.shuffleModeEnabled = true
            shadowOf(Looper.getMainLooper()).idle()

            TrackRadio.replaceUpcoming(exo, listOf(track("b"), track("c")))
            shadowOf(Looper.getMainLooper()).idle()

            val queue = (0 until exo.mediaItemCount).map { exo.getMediaItemAt(it).mediaId }
            assertEquals(listOf("x", "a", "b", "c"), queue)
            assertEquals("a", exo.currentMediaItem?.mediaId)
            assertFalse(exo.shuffleModeEnabled)
        } finally {
            exo.release()
        }
    }
}
