package ovh.battistella.sillon.desktop

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ovh.battistella.sillon.data.continuity.RemotePlayback
import ovh.battistella.sillon.data.continuity.RemotePlaybackState
import ovh.battistella.sillon.data.settings.SavedMystery
import ovh.battistella.sillon.data.settings.SavedMysteryTrack
import ovh.battistella.sillon.data.settings.SavedQueue
import ovh.battistella.sillon.desktop.player.Continuity
import ovh.battistella.sillon.desktop.player.ContinuityMeta
import ovh.battistella.sillon.desktop.player.ContinuityMetaStore
import ovh.battistella.sillon.desktop.player.ContinuityPlayer
import ovh.battistella.sillon.desktop.player.LoadResult
import ovh.battistella.sillon.desktop.player.NowPlayingRemote
import java.io.IOException

class ContinuityTest {
    private val me = "pc-id"
    private val now = 1_800_000_000_000L

    private class FakeRemote : NowPlayingRemote {
        var enabled = true
        var state: RemotePlaybackState? = null
        var failReads = false
        var failWrites = false
        var readDelayMs = 0L
        var offset: Long? = 0L
        var reads = 0
        val writes = mutableListOf<RemotePlaybackState>()

        override suspend fun enabled() = enabled

        override suspend fun read(): RemotePlaybackState? {
            reads++
            if (readDelayMs > 0) delay(readDelayMs)
            if (failReads) throw IOException("offline")
            return state
        }

        override suspend fun write(state: RemotePlaybackState) {
            if (failWrites) throw IOException("offline")
            writes += state
            this.state = state
        }

        var offsetDelayMs = 0L
        var offsetReads = 0

        override suspend fun clockOffsetMs(): Long? {
            offsetReads++
            if (offsetDelayMs > 0) delay(offsetDelayMs)
            return offset
        }
    }

    private class FakeStore(var meta: ContinuityMeta = ContinuityMeta()) : ContinuityMetaStore {
        override suspend fun load() = meta

        override suspend fun save(meta: ContinuityMeta) {
            this.meta = meta
        }
    }

    private class FakePlayer(
        var queue: SavedQueue? = null,
        var stored: SavedQueue? = null,
        override var playing: Boolean = false,
    ) : ContinuityPlayer {
        var adoptResult = LoadResult.LOADED
        var restoreResult = LoadResult.LOADED
        val adopted = mutableListOf<RemotePlaybackState>()
        val restored = mutableListOf<SavedQueue>()
        var cleared = false
        var markValue: Any? = "m1"
        var changeMarkOnRead = false

        override fun mark(): Any? = markValue

        override fun current() = queue

        override suspend fun saved() = stored

        override suspend fun adopt(remote: RemotePlaybackState, mark: Any?): LoadResult {
            if (mark != markValue || playing) return LoadResult.SKIPPED
            adopted += remote
            if (adoptResult == LoadResult.LOADED) queue = remote.toSavedQueue()
            return adoptResult
        }

        override suspend fun restore(queue: SavedQueue): LoadResult {
            restored += queue
            if (restoreResult == LoadResult.LOADED) this.queue = queue
            return restoreResult
        }

        override suspend fun clear() {
            cleared = true
            queue = null
        }
    }

    private val local = SavedQueue(listOf("l1", "l2", "l3"), 1, 30_000, "Local", "Artist")

    private fun remoteState(
        deviceId: String = "phone-id",
        updatedAt: Long = now - 60_000,
        rev: Long = 5,
        playing: Boolean = false,
        mystery: SavedMystery? = null,
    ) = RemotePlayback.from(
        SavedQueue(listOf("r1", "r2", "r3"), 1, 92_000, "Remote", "Artist", mystery),
        playing = playing,
        deviceId = deviceId,
        deviceName = "Pixel",
        updatedAt = updatedAt,
        previousRev = rev - 1,
    )!!

    private fun continuity(
        remote: FakeRemote,
        store: FakeStore,
        online: Boolean = true,
        readTimeoutMs: Long = Continuity.READ_TIMEOUT_MS,
    ) = Continuity(remote, store, { me }, "PC-BUREAU", { online }, { now }, readTimeoutMs)

    @Test
    fun `does not publish before the person plays or acts`() = runTest {
        val remote = FakeRemote()
        val store = FakeStore()
        continuity(remote, store).publish(local, playing = false)
        assertTrue(remote.writes.isEmpty())
        assertEquals(0L, store.meta.updatedAt)
    }

    @Test
    fun `publishes the queue with this device, the server clock and the next revision`() = runTest {
        val remote = FakeRemote().apply { offset = 2_500 }
        val store = FakeStore(ContinuityMeta(updatedAt = 1, syncedRev = 7, syncedDeviceId = "phone-id"))
        val sync = continuity(remote, store).apply { arm() }
        sync.publish(local, playing = true)
        val written = remote.writes.single()
        assertEquals(me, written.deviceId)
        assertEquals("PC-BUREAU", written.deviceName)
        assertEquals(now + 2_500, written.updatedAt)
        assertEquals(8L, written.rev)
        assertEquals("l2", written.trackId)
        assertEquals(30_000L, written.positionMs)
        assertTrue(written.playing)
        assertEquals(ContinuityMeta(now + 2_500, 8, me, false), store.meta)
    }

    @Test
    fun `starting playback publishes once, then at most every minute`() = runTest {
        val remote = FakeRemote()
        var time = now
        val sync = Continuity(remote, FakeStore(), { me }, "PC-BUREAU", { true }, { time }, Continuity.READ_TIMEOUT_MS).apply { arm() }

        sync.publish(local, playing = true, start = true)
        assertEquals(1, remote.writes.size)

        time += 30_000
        sync.publish(local, playing = true, start = true)
        assertEquals(1, remote.writes.size)

        time += 31_000
        sync.publish(local, playing = true, start = true)
        assertEquals(2, remote.writes.size)

        sync.publish(local.copy(index = 2), playing = true, start = true)
        assertEquals(3, remote.writes.size)
    }

    @Test
    fun `starting playback right after a track change is not written twice`() = runTest {
        val remote = FakeRemote()
        val sync = continuity(remote, FakeStore()).apply { arm() }

        sync.publish(local, playing = true)
        sync.publish(local, playing = true, start = true)

        assertEquals(1, remote.writes.size)
    }

    @Test
    fun `resuming right after a pause publishes that it plays again`() = runTest {
        val remote = FakeRemote()
        val sync = continuity(remote, FakeStore()).apply { arm() }

        sync.publish(local, playing = false)
        sync.publish(local, playing = true, start = true)

        assertEquals(2, remote.writes.size)
        assertEquals(true, remote.writes.last().playing)
    }

    @Test
    fun `offline, the change is stamped locally and the write waits`() = runTest {
        val remote = FakeRemote()
        val store = FakeStore()
        continuity(remote, store, online = false).apply { arm() }.publish(local, playing = false)
        assertTrue(remote.writes.isEmpty())
        assertEquals(now, store.meta.updatedAt)
        assertTrue(store.meta.pendingWrite)
    }

    @Test
    fun `a failed write is kept for later without throwing`() = runTest {
        val remote = FakeRemote().apply { failWrites = true }
        val store = FakeStore(ContinuityMeta(syncedRev = 3, syncedDeviceId = me))
        continuity(remote, store).apply { arm() }.publish(local, playing = false)
        assertTrue(store.meta.pendingWrite)
        assertEquals(3L, store.meta.syncedRev)
    }

    @Test
    fun `on Plex nothing is sent and resume stays local`() = runTest {
        val remote = FakeRemote().apply { enabled = false; state = remoteState() }
        val store = FakeStore()
        val sync = continuity(remote, store).apply { arm() }
        sync.publish(local, playing = false)
        val player = FakePlayer(stored = local)
        assertFalse(sync.check(player))
        assertTrue(remote.writes.isEmpty())
        assertEquals(0, remote.reads)
        assertTrue(player.adopted.isEmpty())
    }

    @Test
    fun `a newer state from another device is adopted paused with the banner`() = runTest {
        val remote = FakeRemote().apply { state = remoteState() }
        val store = FakeStore(ContinuityMeta(updatedAt = now - 3_600_000, syncedRev = 2, syncedDeviceId = me))
        val sync = continuity(remote, store).apply { arm() }
        val player = FakePlayer(stored = local)
        assertTrue(sync.check(player))
        assertEquals("r2", player.adopted.single().trackId)
        val resumed = sync.resumed.value!!
        assertEquals("Pixel", resumed.deviceName)
        assertEquals(local, resumed.previous)
        assertEquals(now - 3_600_000, resumed.previousUpdatedAt)
        assertEquals(ContinuityMeta(now - 60_000, 5, "phone-id", false), store.meta)
        assertFalse(sync.armed)
        assertTrue(remote.writes.isEmpty())
    }

    @Test
    fun `an empty player adopts any state from another device`() = runTest {
        val remote = FakeRemote().apply { state = remoteState(updatedAt = 10) }
        val store = FakeStore(ContinuityMeta(updatedAt = now))
        val player = FakePlayer()
        assertTrue(continuity(remote, store).check(player))
        assertEquals(1, player.adopted.size)
    }

    @Test
    fun `never touches a player that is playing`() = runTest {
        val remote = FakeRemote().apply { state = remoteState(playing = true, updatedAt = now - 10_000) }
        val store = FakeStore(ContinuityMeta(updatedAt = now - 3_600_000))
        val sync = continuity(remote, store)
        val player = FakePlayer(queue = local, playing = true)
        assertFalse(sync.check(player))
        assertTrue(player.adopted.isEmpty())
        assertNull(sync.resumed.value)
    }

    @Test
    fun `keeps local when the state is its own or older`() = runTest {
        val player = FakePlayer(stored = local)
        val own = FakeRemote().apply { state = remoteState(deviceId = me) }
        assertFalse(continuity(own, FakeStore()).check(player))
        val older = FakeRemote().apply { state = remoteState(updatedAt = now - 120_000) }
        assertFalse(continuity(older, FakeStore(ContinuityMeta(updatedAt = now - 60_000))).check(player))
        assertTrue(player.adopted.isEmpty())
    }

    @Test
    fun `offline or unreadable, the local state stays the reference`() = runTest {
        val player = FakePlayer(stored = local)
        val remote = FakeRemote().apply { state = remoteState() }
        assertFalse(continuity(remote, FakeStore(), online = false).check(player))
        assertEquals(0, remote.reads)
        remote.failReads = true
        assertFalse(continuity(remote, FakeStore()).check(player))
        remote.failReads = false
        remote.readDelayMs = 10_000
        assertFalse(continuity(remote, FakeStore(), readTimeoutMs = 1_000).check(player))
        assertTrue(player.adopted.isEmpty())
    }

    @Test
    fun `a slow server clock never holds the write longer than the read timeout`() = runTest {
        val remote = FakeRemote().apply { offset = 2_500; offsetDelayMs = 60_000 }
        val store = FakeStore()
        continuity(remote, store, readTimeoutMs = 1_000).apply { arm() }.publish(local, playing = false)
        assertEquals(1_000L, testScheduler.currentTime)
        assertEquals(now, remote.writes.single().updatedAt)
    }

    @Test
    fun `the server clock offset is read again after an hour`() = runTest {
        val remote = FakeRemote().apply { offset = 2_500 }
        val store = FakeStore()
        var at = now
        val sync = Continuity(remote, store, { me }, "PC-BUREAU", { true }, { at }).apply { arm() }
        sync.publish(local, playing = false)
        at += 30 * 60_000L
        remote.offset = 4_000
        sync.publish(local, playing = false)
        assertEquals(at + 2_500, remote.writes.last().updatedAt)
        at += Continuity.OFFSET_REFRESH_MS
        sync.publish(local, playing = false)
        assertEquals(at + 4_000, remote.writes.last().updatedAt)
        assertEquals(2, remote.offsetReads)
    }

    @Test
    fun `undo goes back to the replaced local queue and the state does not come back`() = runTest {
        val remote = FakeRemote().apply { state = remoteState() }
        val store = FakeStore(ContinuityMeta(updatedAt = now - 3_600_000))
        val sync = continuity(remote, store)
        val player = FakePlayer(stored = local)
        assertTrue(sync.check(player))
        assertTrue(sync.undo(player))
        assertEquals(local, player.restored.single())
        assertNull(sync.resumed.value)
        assertEquals(ContinuityMeta(now - 3_600_000, 5, "phone-id", false), store.meta)
        assertFalse(sync.check(player))
        assertEquals(1, player.adopted.size)
    }

    @Test
    fun `undo with nothing before clears the player`() = runTest {
        val remote = FakeRemote().apply { state = remoteState() }
        val sync = continuity(remote, FakeStore())
        val player = FakePlayer()
        assertTrue(sync.check(player))
        assertTrue(sync.undo(player))
        assertTrue(player.cleared)
        assertNull(player.queue)
    }

    @Test
    fun `undo that cannot load the old queue keeps the banner`() = runTest {
        val remote = FakeRemote().apply { state = remoteState() }
        val sync = continuity(remote, FakeStore(ContinuityMeta(updatedAt = 1)))
        val player = FakePlayer(stored = local).apply { restoreResult = LoadResult.NOTHING_PLAYABLE }
        assertTrue(sync.check(player))
        assertFalse(sync.undo(player))
        assertEquals("Pixel", sync.resumed.value?.deviceName)
    }

    @Test
    fun `a state with nothing playable here is ignored once`() = runTest {
        val remote = FakeRemote().apply { state = remoteState() }
        val store = FakeStore(ContinuityMeta(updatedAt = 1))
        val sync = continuity(remote, store)
        val player = FakePlayer(stored = local).apply { adoptResult = LoadResult.NOTHING_PLAYABLE }
        assertFalse(sync.check(player))
        assertNull(sync.resumed.value)
        assertEquals(5L, store.meta.syncedRev)
        assertFalse(sync.check(player))
        assertEquals(1, player.adopted.size)
    }

    @Test
    fun `a queue loaded meanwhile is never replaced`() = runTest {
        val remote = FakeRemote().apply { state = remoteState() }
        val store = FakeStore(ContinuityMeta(updatedAt = 1))
        val player = object : ContinuityPlayer by FakePlayer(stored = local) {
            var calls = 0
            override fun mark(): Any = "mark-${calls++}"
            override suspend fun adopt(remote: RemotePlaybackState, mark: Any?) =
                if (mark != this.mark()) LoadResult.SKIPPED else LoadResult.LOADED
        }
        assertFalse(continuity(remote, store).check(player))
        assertEquals(1L, store.meta.updatedAt)
        assertNull(store.meta.syncedRev)
    }

    @Test
    fun `an unrevealed mystery sleeve is not revealed here`() = runTest {
        val sleeve = SavedMystery("album", listOf(SavedMysteryTrack("r2", 1, 1)), offline = false, revealed = false)
        val remote = FakeRemote().apply { state = remoteState(mystery = sleeve) }
        val store = FakeStore(ContinuityMeta(updatedAt = 1))
        val player = FakePlayer(stored = local)
        assertFalse(continuity(remote, store).check(player))
        assertTrue(player.adopted.isEmpty())
        assertEquals(5L, store.meta.syncedRev)
    }

    @Test
    fun `a revealed mystery sleeve travels with the queue`() = runTest {
        val sleeve = SavedMystery("album", listOf(SavedMysteryTrack("r2", 1, 1)), revealed = true)
        val remote = FakeRemote().apply { state = remoteState(mystery = sleeve) }
        val player = FakePlayer(stored = local)
        assertTrue(continuity(remote, FakeStore(ContinuityMeta(updatedAt = 1))).check(player))
        assertEquals(sleeve, player.adopted.single().mystery)
    }

    @Test
    fun `a pending write is retried when the server did not change`() = runTest {
        val remote = FakeRemote().apply { state = remoteState(deviceId = me, rev = 4) }
        val store = FakeStore(ContinuityMeta(updatedAt = now - 5_000, syncedRev = 4, syncedDeviceId = me, pendingWrite = true))
        val player = FakePlayer(queue = local)
        assertFalse(continuity(remote, store).check(player))
        val written = remote.writes.single()
        assertEquals(5L, written.rev)
        assertEquals(now - 5_000, written.updatedAt)
        assertEquals(ContinuityMeta(now - 5_000, 5, me, false), store.meta)
    }

    @Test
    fun `a pending write is dropped when another device wrote since`() = runTest {
        val remote = FakeRemote().apply { state = remoteState(rev = 9, updatedAt = now - 1_000) }
        val store = FakeStore(ContinuityMeta(updatedAt = now - 5_000, syncedRev = 4, syncedDeviceId = me, pendingWrite = true))
        val player = FakePlayer(queue = local)
        assertTrue(continuity(remote, store).check(player))
        assertTrue(remote.writes.isEmpty())
        assertFalse(store.meta.pendingWrite)
        assertEquals("r2", player.adopted.single().trackId)
    }

    @Test
    fun `a stamp far in the future cannot win forever`() = runTest {
        val remote = FakeRemote().apply { state = remoteState(updatedAt = now + 3_600_000) }
        val store = FakeStore(ContinuityMeta(updatedAt = now - 1_000))
        val player = FakePlayer(stored = local)
        assertTrue(continuity(remote, store).check(player))
        assertEquals(now, store.meta.updatedAt)
    }
}
