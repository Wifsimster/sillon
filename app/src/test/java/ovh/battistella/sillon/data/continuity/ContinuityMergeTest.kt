package ovh.battistella.sillon.data.continuity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ovh.battistella.sillon.data.continuity.ContinuityDecision.AdoptRemotePaused
import ovh.battistella.sillon.data.continuity.ContinuityDecision.AlsoPlayingElsewhere
import ovh.battistella.sillon.data.continuity.ContinuityDecision.KeepLocal

class ContinuityMergeTest {
    private val now = 1_800_000_000_000L
    private val me = "pixel"

    private fun remote(
        deviceId: String = "pc",
        updatedAt: Long = now - 60_000,
        rev: Long = 8,
        playing: Boolean = false,
        keys: List<String> = listOf("a", "b", "c", "d"),
        index: Int = 1,
    ) = RemotePlaybackState(
        schema = RemotePlayback.SCHEMA_VERSION,
        deviceId = deviceId,
        deviceName = "PC Bureau",
        updatedAt = updatedAt,
        rev = rev,
        trackId = keys.getOrElse(index) { "" },
        keys = keys,
        index = index,
        positionMs = 92_000,
        playing = playing,
    )

    private fun local(
        hasQueue: Boolean = true,
        playing: Boolean = false,
        updatedAt: Long = now - 3_600_000,
        syncedRev: Long? = 7,
        syncedDeviceId: String? = null,
    ) = LocalPlayback(hasQueue, playing, updatedAt, syncedRev, syncedDeviceId)

    private fun decide(local: LocalPlayback, remote: RemotePlaybackState?) = ContinuityMerge.decide(local, remote, me, now)

    @Test
    fun `adopts a newer state from another device, paused`() {
        val r = remote()

        assertEquals(AdoptRemotePaused(r), decide(local(), r))
    }

    @Test
    fun `adopts the remote state when there is nothing to play here`() {
        val r = remote(updatedAt = now - 30L * 24 * 3_600_000)

        assertEquals(AdoptRemotePaused(r), decide(local(hasQueue = false, updatedAt = 0, syncedRev = null), r))
    }

    @Test
    fun `keeps the local state when there is no remote state`() {
        assertEquals(KeepLocal, decide(local(), null))
    }

    @Test
    fun `keeps the local state when it is newer`() {
        assertEquals(KeepLocal, decide(local(updatedAt = now - 1_000), remote(updatedAt = now - 60_000)))
    }

    @Test
    fun `keeps the local state when both have the same time`() {
        assertEquals(KeepLocal, decide(local(updatedAt = now - 60_000), remote(updatedAt = now - 60_000)))
    }

    @Test
    fun `ignores the state this device wrote itself`() {
        assertEquals(KeepLocal, decide(local(syncedRev = 2), remote(deviceId = me, rev = 9, updatedAt = now)))
        assertEquals(KeepLocal, decide(local(hasQueue = false, syncedRev = null), remote(deviceId = me)))
    }

    @Test
    fun `does not adopt a state already seen, even after cancelling it`() {
        assertEquals(KeepLocal, decide(local(updatedAt = 0, syncedRev = 8), remote(rev = 8)))
    }

    @Test
    fun `a new write after the one seen is adopted again`() {
        val r = remote(rev = 9)

        assertEquals(AdoptRemotePaused(r), decide(local(syncedRev = 8), r))
    }

    @Test
    fun `the same revision from another writer is a new state`() {
        val r = remote(deviceId = "car", rev = 8)

        assertEquals(KeepLocal, decide(local(updatedAt = 0, syncedRev = 8, syncedDeviceId = "pc"), remote(rev = 8)))
        assertEquals(AdoptRemotePaused(r), decide(local(syncedRev = 8, syncedDeviceId = "pc"), r))
    }

    @Test
    fun `a reset revision still counts as a change`() {
        val r = remote(rev = 1)

        assertEquals(AdoptRemotePaused(r), decide(local(syncedRev = 50), r))
    }

    @Test
    fun `shows the other device when this one is playing`() {
        val r = remote(playing = true, updatedAt = now - 30_000)

        assertEquals(AlsoPlayingElsewhere(r), decide(local(playing = true), r))
    }

    @Test
    fun `never touches the local queue while it plays`() {
        assertEquals(KeepLocal, decide(local(playing = true), remote(playing = false)))
    }

    @Test
    fun `a playing state that stopped being written is not live any more`() {
        val r = remote(playing = true, updatedAt = now - ContinuityMerge.LIVE_WINDOW_MS - 1)

        assertEquals(KeepLocal, decide(local(playing = true), r))
        assertFalse(ContinuityMerge.isLive(r, now))
    }

    @Test
    fun `a stale playing state is still adopted paused when this device is idle`() {
        val r = remote(playing = true, updatedAt = now - 6 * 3_600_000)

        assertEquals(AdoptRemotePaused(r), decide(local(updatedAt = now - 7 * 3_600_000), r))
    }

    @Test
    fun `a clock far ahead cannot win against a later local change`() {
        val r = remote(updatedAt = now + 3_600_000)

        assertEquals(now, ContinuityMerge.effectiveUpdatedAt(r, now))
        assertEquals(KeepLocal, decide(local(updatedAt = now + 1), r))
    }

    @Test
    fun `a clock far ahead is still adopted when the local state is older`() {
        val r = remote(updatedAt = now + 3_600_000)

        assertEquals(AdoptRemotePaused(r), decide(local(updatedAt = now - 1_000), r))
    }

    @Test
    fun `a clock slightly ahead is trusted as written`() {
        val r = remote(updatedAt = now + 60_000)

        assertEquals(r.updatedAt, ContinuityMerge.effectiveUpdatedAt(r, now))
        assertEquals(AdoptRemotePaused(r), decide(local(updatedAt = now + 30_000), r))
    }

    @Test
    fun `a clock far ahead playing is live`() {
        assertTrue(ContinuityMerge.isLive(remote(playing = true, updatedAt = now + 3_600_000), now))
    }

    @Test
    fun `an empty remote queue is ignored`() {
        assertEquals(KeepLocal, decide(local(hasQueue = false, syncedRev = null), remote(keys = emptyList(), index = 0)))
    }

    @Test
    fun `an inconsistent remote state is ignored`() {
        assertEquals(KeepLocal, decide(local(hasQueue = false), remote().copy(trackId = "z")))
        assertEquals(KeepLocal, decide(local(hasQueue = false), remote().copy(index = 9)))
    }

    @Test
    fun `a remote state from another schema is ignored`() {
        assertEquals(KeepLocal, decide(local(hasQueue = false, syncedRev = null), remote().copy(schema = 2)))
    }

    @Test
    fun `retries a failed write only when the server did not change`() {
        assertTrue(ContinuityMerge.canRetryWrite(null, 7, me))
        assertTrue(ContinuityMerge.canRetryWrite(remote(rev = 7), 7, me))
        assertTrue(ContinuityMerge.canRetryWrite(remote(deviceId = me, rev = 12), 7, me))
        assertTrue(ContinuityMerge.canRetryWrite(remote().copy(schema = 2), 7, me))
        assertFalse(ContinuityMerge.canRetryWrite(remote(rev = 8), 7, me))
        assertFalse(ContinuityMerge.canRetryWrite(remote(rev = 8), null, me))
        assertTrue(ContinuityMerge.canRetryWrite(remote(rev = 7), 7, me, syncedDeviceId = "pc"))
        assertFalse(ContinuityMerge.canRetryWrite(remote(deviceId = "car", rev = 7), 7, me, syncedDeviceId = "pc"))
    }

    @Test
    fun `the next write follows the revision on the server`() {
        assertEquals(8L, ContinuityMerge.nextRev(remote(rev = 8)))
        assertNull(ContinuityMerge.nextRev(null))
        assertNull(ContinuityMerge.nextRev(remote().copy(schema = 2)))
    }

    @Test
    fun `keeps every track when all are available`() {
        val q = ContinuityMerge.resolve(remote(), setOf("a", "b", "c", "d"))!!

        assertEquals(listOf("a", "b", "c", "d"), q.keys)
        assertEquals(1, q.index)
        assertEquals(92_000, q.positionMs)
    }

    @Test
    fun `drops missing tracks and keeps the current one and its position`() {
        val q = ContinuityMerge.resolve(remote(index = 2), setOf("b", "c"))!!

        assertEquals(listOf("b", "c"), q.keys)
        assertEquals(1, q.index)
        assertEquals(92_000, q.positionMs)
    }

    @Test
    fun `moves to the next track from the start when the current one is missing`() {
        val q = ContinuityMerge.resolve(remote(index = 1), setOf("a", "d"))!!

        assertEquals(listOf("a", "d"), q.keys)
        assertEquals(1, q.index)
        assertEquals(0, q.positionMs)
    }

    @Test
    fun `falls back to the last track left when nothing after the current one remains`() {
        val q = ContinuityMerge.resolve(remote(index = 3), setOf("a", "b"))!!

        assertEquals(listOf("a", "b"), q.keys)
        assertEquals(1, q.index)
        assertEquals(0, q.positionMs)
    }

    @Test
    fun `gives nothing when no track is available`() {
        assertNull(ContinuityMerge.resolve(remote(), emptySet()))
        assertNull(ContinuityMerge.resolve(remote(), setOf("zz")))
    }

    @Test
    fun `measures the server clock offset from one round trip`() {
        assertEquals(5_000, ContinuityMerge.clockOffsetMs(sentAt = 1_000, serverReceivedAt = 6_050, serverSentAt = 6_060, receivedAt = 1_110))
        assertEquals(-2_000, ContinuityMerge.clockOffsetMs(sentAt = 10_000, serverReceivedAt = 8_050, serverSentAt = 8_050, receivedAt = 10_100))
    }
}
