package ovh.battistella.sillon.playback.continuity

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ContinuityPublisherTest {
    private val gateway = FakeGateway()
    private val ledger = FakeLedger()
    private var online = true

    private fun TestScope.publisher(): ContinuityPublisher {
        val local = { testScheduler.currentTime + START }
        return ContinuityPublisher(
            gateway = gateway,
            ledger = ledger,
            clock = ServerClock(gateway, local),
            online = { online },
            local = local,
            scope = backgroundScope,
        )
    }

    @Test
    fun `a track change is published at once, stamped on the server clock`() = runTest {
        gateway.offset = 2_500L
        ledger.value = ContinuityLedger(syncedRev = 7L, syncedDeviceId = "pc")
        val publisher = publisher()

        assertTrue(publisher.publish(PublishEvent.TRANSITION, otherQueue, playing = true))
        runCurrent()

        val written = gateway.writes.single()
        assertEquals("phone", written.deviceId)
        assertEquals("Pixel", written.deviceName)
        assertEquals(8L, written.rev)
        assertEquals(START + 2_500L, written.updatedAt)
        assertEquals("t7", written.trackId)
        assertTrue(written.playing)
        assertEquals(ContinuityLedger(START + 2_500L, 8L, "phone"), ledger.value)
    }

    @Test
    fun `while playing it writes every 60 s, not on every local save`() = runTest {
        val publisher = publisher()
        publisher.publish(PublishEvent.PLAY, otherQueue, playing = true)
        runCurrent()
        repeat(3) { i ->
            advanceTimeBy(15_000L)
            val moved = otherQueue.copy(positionMs = otherQueue.positionMs + (i + 1) * 15_000L)
            assertFalse(publisher.publish(PublishEvent.TICK, moved, playing = true))
        }
        advanceTimeBy(15_000L)
        assertTrue(publisher.publish(PublishEvent.TICK, otherQueue.copy(positionMs = 152_000L), playing = true))
        runCurrent()

        assertEquals(2, gateway.writes.size)
        assertEquals(152_000L, gateway.writes.last().positionMs)
    }

    @Test
    fun `playback resuming after buffering is not written again before the next minute`() = runTest {
        val publisher = publisher()
        publisher.publish(PublishEvent.PLAY, otherQueue, playing = true)
        runCurrent()
        repeat(5) { i ->
            advanceTimeBy(10_000L)
            val moved = otherQueue.copy(positionMs = otherQueue.positionMs + (i + 1) * 10_000L)
            assertFalse(publisher.publish(PublishEvent.PLAY, moved, playing = true))
        }
        runCurrent()

        assertEquals(1, gateway.writes.size)
    }

    @Test
    fun `pause and stop are published once, paused`() = runTest {
        val publisher = publisher()
        publisher.publish(PublishEvent.PLAY, otherQueue, playing = true)
        runCurrent()
        advanceTimeBy(5_000L)
        val paused = otherQueue.copy(positionMs = 97_000L)

        assertTrue(publisher.publish(PublishEvent.PAUSE, paused, playing = false))
        runCurrent()
        assertFalse(publisher.publish(PublishEvent.STOP, paused, playing = false))
        runCurrent()

        assertEquals(listOf(true, false), gateway.writes.map { it.playing })
        assertEquals(97_000L, gateway.writes.last().positionMs)
    }

    @Test
    fun `a queue restored paused is not published until something plays`() = runTest {
        val publisher = publisher()

        assertFalse(publisher.publish(PublishEvent.PAUSE, localQueue, playing = false))
        assertFalse(publisher.publish(PublishEvent.TICK, localQueue, playing = false))
        assertFalse(publisher.publish(PublishEvent.STOP, localQueue, playing = false))
        runCurrent()

        assertTrue(gateway.writes.isEmpty())
        assertEquals(ContinuityLedger(), ledger.value)
    }

    @Test
    fun `after a resume from elsewhere it waits for local playback again`() = runTest {
        val publisher = publisher()
        publisher.publish(PublishEvent.PLAY, localQueue, playing = true)
        runCurrent()

        publisher.reset()

        assertFalse(publisher.publish(PublishEvent.STOP, otherQueue, playing = false))
        assertTrue(publisher.publish(PublishEvent.PLAY, otherQueue, playing = true))
        runCurrent()
        assertEquals(2, gateway.writes.size)
    }

    @Test
    fun `on Plex nothing is written and nothing is stamped`() = runTest {
        gateway.device = null
        val publisher = publisher()

        publisher.publish(PublishEvent.TRANSITION, otherQueue, playing = true)
        runCurrent()

        assertTrue(gateway.writes.isEmpty())
        assertEquals(0, gateway.reads)
        assertEquals(ContinuityLedger(), ledger.value)
    }

    @Test
    fun `offline it skips the write but keeps the time of the local change`() = runTest {
        online = false
        val publisher = publisher()

        publisher.publish(PublishEvent.TRANSITION, otherQueue, playing = true)
        runCurrent()

        assertTrue(gateway.writes.isEmpty())
        assertEquals(START, ledger.value.updatedAt)
        assertTrue(publisher.hasPending)
    }

    @Test
    fun `a failed write never throws and is retried when the server still holds what it knew`() = runTest {
        gateway.failWrites = true
        val publisher = publisher()
        publisher.publish(PublishEvent.PAUSE, otherQueue, playing = false)
        publisher.publish(PublishEvent.TRANSITION, otherQueue, playing = true)
        runCurrent()
        assertTrue(publisher.hasPending)

        advanceTimeBy(30_000L)
        gateway.failWrites = false
        assertTrue(publisher.retryPending())
        runCurrent()

        val written = gateway.writes.single()
        assertEquals(START, written.updatedAt)
        assertEquals(1L, written.rev)
        assertFalse(publisher.hasPending)
    }

    @Test
    fun `a failed write is dropped when another device wrote in between`() = runTest {
        online = false
        val publisher = publisher()
        publisher.publish(PublishEvent.TRANSITION, localQueue, playing = true)
        runCurrent()
        online = true
        gateway.remote = remoteState(updatedAt = START + 10_000L, rev = 3L)

        publisher.retryPending()
        runCurrent()

        assertTrue(gateway.writes.isEmpty())
        assertFalse(publisher.hasPending)
    }

    @Test
    fun `a new local change after a failure builds on the revision on the server`() = runTest {
        gateway.failWrites = true
        val publisher = publisher()
        publisher.publish(PublishEvent.TRANSITION, localQueue, playing = true)
        runCurrent()
        gateway.failWrites = false
        gateway.remote = remoteState(rev = 9L)
        advanceTimeBy(3_000L)

        publisher.publish(PublishEvent.TRANSITION, localQueue.copy(index = 1), playing = true)
        runCurrent()

        assertEquals(10L, gateway.writes.single().rev)
        assertFalse(publisher.hasPending)
    }

    private companion object {
        const val START = 1_700_000_000_000L
    }
}
