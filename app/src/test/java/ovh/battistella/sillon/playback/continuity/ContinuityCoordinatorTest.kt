package ovh.battistella.sillon.playback.continuity

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ovh.battistella.sillon.data.continuity.ContinuityDecision

@OptIn(ExperimentalCoroutinesApi::class)
class ContinuityCoordinatorTest {
    private val gateway = FakeGateway()
    private val ledger = FakeLedger(ContinuityLedger(updatedAt = NOW - 60_000L))
    private var online = true

    private class Rig(val coordinator: ContinuityCoordinator, val publisher: ContinuityPublisher)

    private fun TestScope.rig(): Rig {
        val local = { testScheduler.currentTime + NOW }
        val clock = ServerClock(gateway, local)
        val publisher = ContinuityPublisher(gateway, ledger, clock, { online }, local, backgroundScope)
        return Rig(ContinuityCoordinator(gateway, ledger, clock, publisher), publisher)
    }

    @Test
    fun `opening the app on an idle player adopts a newer state from another device, paused`() = runTest {
        val remote = remoteState(updatedAt = NOW - 5_000L, rev = 5L)
        gateway.remote = remote
        val player = FakePlayer(queue = localQueue)
        val coordinator = rig().coordinator

        val result = coordinator.check(ContinuityTrigger.FOREGROUND, player)

        assertEquals(CheckResult.Adopted(remote), result)
        assertEquals(listOf(remote), player.adopted)
        assertEquals(ContinuityLedger(NOW - 5_000L, 5L, "pc"), ledger.value)
        assertEquals(ResumedNotice("PC Bureau", 5L), coordinator.notice.value)
    }

    @Test
    fun `a device that is playing is never interrupted`() = runTest {
        gateway.remote = remoteState(updatedAt = NOW - 5_000L)
        val player = FakePlayer(queue = localQueue).apply { busy = true }

        val result = rig().coordinator.check(ContinuityTrigger.FOREGROUND, player)

        assertTrue(result is CheckResult.Kept)
        assertTrue(player.adopted.isEmpty())
    }

    @Test
    fun `playback that starts during the read keeps the local queue`() = runTest {
        gateway.remote = remoteState(updatedAt = NOW - 5_000L)
        val player = FakePlayer(queue = localQueue)
        gateway.onRead = { player.busy = true }

        val result = rig().coordinator.check(ContinuityTrigger.FOREGROUND, player)

        assertEquals(CheckResult.Kept(ContinuityDecision.KeepLocal), result)
        assertTrue(player.adopted.isEmpty())
        assertEquals(NOW - 60_000L, ledger.value.updatedAt)
    }

    @Test
    fun `an older remote state keeps the local one`() = runTest {
        gateway.remote = remoteState(updatedAt = NOW - 120_000L)
        val player = FakePlayer(queue = localQueue)

        val result = rig().coordinator.check(ContinuityTrigger.FOREGROUND, player)

        assertEquals(CheckResult.Kept(ContinuityDecision.KeepLocal), result)
        assertTrue(player.adopted.isEmpty())
    }

    @Test
    fun `Android Auto waits 1,5 s at most for the server, then keeps the local queue`() = runTest {
        gateway.remote = remoteState(updatedAt = NOW - 5_000L)
        gateway.readDelayMs = 3_000L
        val player = FakePlayer(savedQueue = localQueue)

        val result = rig().coordinator.check(ContinuityTrigger.AUTO, player)

        assertEquals(CheckResult.Unreachable, result)
        assertEquals(1_500L, testScheduler.currentTime)
        assertTrue(player.adopted.isEmpty())
    }

    @Test
    fun `Android Auto is not held up by a reconnect check still reading`() = runTest {
        gateway.remote = remoteState(updatedAt = NOW - 5_000L)
        gateway.readDelayMs = 10_000L
        val coordinator = rig().coordinator
        val reconnect = launch { coordinator.check(ContinuityTrigger.RECONNECT, FakePlayer(savedQueue = localQueue)) }
        runCurrent()
        val start = testScheduler.currentTime

        val result = coordinator.check(ContinuityTrigger.AUTO, FakePlayer(savedQueue = localQueue))

        assertEquals(CheckResult.Unreachable, result)
        assertEquals(1_500L, testScheduler.currentTime - start)
        reconnect.join()
    }

    @Test
    fun `Android Auto waits for an adoption already under way before answering`() = runTest {
        val remote = remoteState(updatedAt = NOW - 5_000L)
        gateway.remote = remote
        gateway.readDelayMs = 1_400L
        val coordinator = rig().coordinator
        val player = FakePlayer(savedQueue = localQueue).apply { adoptDelayMs = 1_000L }
        val connect = launch { coordinator.check(ContinuityTrigger.AUTO, player) }
        advanceTimeBy(100L)

        assertEquals(CheckResult.Unreachable, coordinator.check(ContinuityTrigger.AUTO, player))

        assertEquals(listOf(remote), player.adopted)
        connect.join()
    }

    @Test
    fun `a check that timed out waiting for the lock leaves it free`() = runTest {
        gateway.readDelayMs = 10_000L
        val coordinator = rig().coordinator
        val reconnect = launch { coordinator.check(ContinuityTrigger.RECONNECT, FakePlayer(savedQueue = localQueue)) }
        runCurrent()
        assertEquals(CheckResult.Unreachable, coordinator.check(ContinuityTrigger.AUTO, FakePlayer(savedQueue = localQueue)))
        reconnect.join()

        gateway.readDelayMs = 0L
        val remote = remoteState(updatedAt = NOW - 5_000L)
        gateway.remote = remote

        assertEquals(CheckResult.Adopted(remote), coordinator.check(ContinuityTrigger.AUTO, FakePlayer(savedQueue = localQueue)))
    }

    @Test
    fun `Android Auto adopts a state read within the deadline`() = runTest {
        val remote = remoteState(updatedAt = NOW - 5_000L)
        gateway.remote = remote
        gateway.readDelayMs = 1_200L
        val player = FakePlayer(savedQueue = localQueue)

        val result = rig().coordinator.check(ContinuityTrigger.AUTO, player)

        assertEquals(CheckResult.Adopted(remote), result)
    }

    @Test
    fun `the phone waits longer than the car`() = runTest {
        gateway.remote = remoteState(updatedAt = NOW - 5_000L)
        gateway.readDelayMs = 3_000L
        val player = FakePlayer(queue = localQueue)

        val result = rig().coordinator.check(ContinuityTrigger.FOREGROUND, player)

        assertTrue(result is CheckResult.Adopted)
    }

    @Test
    fun `offline the local queue stays the reference`() = runTest {
        gateway.failReads = true
        val player = FakePlayer(savedQueue = localQueue)

        val result = rig().coordinator.check(ContinuityTrigger.OPEN, player)

        assertEquals(CheckResult.Unreachable, result)
        assertTrue(player.adopted.isEmpty())
        assertEquals(NOW - 60_000L, ledger.value.updatedAt)
    }

    @Test
    fun `on Plex nothing is read`() = runTest {
        gateway.device = null
        gateway.remote = remoteState(updatedAt = NOW - 5_000L)

        val result = rig().coordinator.check(ContinuityTrigger.OPEN, FakePlayer(savedQueue = localQueue))

        assertEquals(CheckResult.Skipped, result)
        assertEquals(0, gateway.reads)
    }

    @Test
    fun `undo puts back the local queue and the resume does not come back`() = runTest {
        gateway.remote = remoteState(updatedAt = NOW - 5_000L, rev = 5L)
        val player = FakePlayer(queue = localQueue)
        val coordinator = rig().coordinator
        coordinator.check(ContinuityTrigger.FOREGROUND, player)

        assertTrue(coordinator.cancel(player))

        assertEquals(listOf(localQueue), player.restored)
        assertEquals(localQueue, player.queue)
        assertNull(coordinator.notice.value)
        assertEquals(ContinuityLedger(NOW - 60_000L, 5L, "pc"), ledger.value)
        val again = coordinator.check(ContinuityTrigger.FOREGROUND, player)
        assertEquals(CheckResult.Kept(ContinuityDecision.KeepLocal), again)
        assertEquals(1, player.adopted.size)
    }

    @Test
    fun `undo on a player that was empty empties it again`() = runTest {
        gateway.remote = remoteState(updatedAt = NOW - 5_000L)
        val player = FakePlayer()
        val coordinator = rig().coordinator
        coordinator.check(ContinuityTrigger.OPEN, player)

        coordinator.cancel(player)

        assertEquals(listOf(null), player.restored)
    }

    @Test
    fun `undo replaces the queue saved locally when the player was not loaded yet`() = runTest {
        gateway.remote = remoteState(updatedAt = NOW - 5_000L)
        val player = FakePlayer(savedQueue = localQueue)
        val coordinator = rig().coordinator
        coordinator.check(ContinuityTrigger.OPEN, player)

        coordinator.cancel(player)

        assertEquals(listOf(localQueue), player.restored)
    }

    @Test
    fun `pressing play accepts the resume and undo is gone`() = runTest {
        gateway.remote = remoteState(updatedAt = NOW - 5_000L)
        val player = FakePlayer(queue = localQueue)
        val coordinator = rig().coordinator
        coordinator.check(ContinuityTrigger.FOREGROUND, player)

        coordinator.accepted()

        assertNull(coordinator.notice.value)
        assertFalse(coordinator.cancel(player))
        assertTrue(player.restored.isEmpty())
    }

    @Test
    fun `a state with nothing playable here is ignored once, without a banner`() = runTest {
        gateway.remote = remoteState(updatedAt = NOW - 5_000L, rev = 5L)
        val player = FakePlayer(queue = localQueue).apply { playable = false }
        val coordinator = rig().coordinator

        val result = coordinator.check(ContinuityTrigger.FOREGROUND, player)

        assertTrue(result is CheckResult.NothingPlayable)
        assertNull(coordinator.notice.value)
        assertEquals(ContinuityLedger(NOW - 60_000L, 5L, "pc"), ledger.value)
        assertEquals(CheckResult.Kept(ContinuityDecision.KeepLocal), coordinator.check(ContinuityTrigger.FOREGROUND, player))
    }

    @Test
    fun `its own state is never adopted`() = runTest {
        gateway.remote = remoteState(updatedAt = NOW - 5_000L, deviceId = "phone")
        val player = FakePlayer(queue = localQueue)

        val result = rig().coordinator.check(ContinuityTrigger.FOREGROUND, player)

        assertEquals(CheckResult.Kept(ContinuityDecision.KeepLocal), result)
    }

    @Test
    fun `coming back online reads first, then retries the write that failed`() = runTest {
        online = false
        val rig = rig()
        rig.publisher.publish(PublishEvent.TRANSITION, localQueue, playing = true)
        runCurrent()
        online = true
        val player = FakePlayer(queue = localQueue).apply { busy = true }

        rig.coordinator.check(ContinuityTrigger.RECONNECT, player)
        runCurrent()

        assertEquals("phone", gateway.writes.single().deviceId)
        assertFalse(rig.publisher.hasPending)
    }

    @Test
    fun `adopting drops a pending write so it cannot overwrite the adopted state`() = runTest {
        online = false
        val rig = rig()
        rig.publisher.publish(PublishEvent.TRANSITION, localQueue, playing = true)
        runCurrent()
        online = true
        gateway.remote = remoteState(updatedAt = NOW + 5_000L)
        val player = FakePlayer(queue = localQueue)

        val result = rig.coordinator.check(ContinuityTrigger.RECONNECT, player)
        rig.publisher.retryPending()
        runCurrent()

        assertTrue(result is CheckResult.Adopted)
        assertTrue(gateway.writes.isEmpty())
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
    }
}
