package ovh.battistella.sillon.playback.continuity

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import ovh.battistella.sillon.data.continuity.ContinuityMerge
import ovh.battistella.sillon.data.continuity.RemotePlayback
import ovh.battistella.sillon.data.settings.SavedQueue
import kotlin.math.abs

enum class PublishEvent { PLAY, TRANSITION, PAUSE, TICK, STOP }

class ContinuityPublisher(
    private val gateway: NowPlayingGateway,
    private val ledger: ContinuityLedgerStore,
    private val clock: ServerClock,
    private val online: () -> Boolean,
    private val local: () -> Long,
    scope: CoroutineScope,
    private val periodMs: Long = PERIOD_MS,
) {
    private data class Write(val queue: SavedQueue, val playing: Boolean, val at: Long, val retry: Boolean = false)

    private val writes = Channel<Write>(Channel.CONFLATED)
    private val lock = Any()
    private var engaged = false
    private var last: Write? = null
    private var failed: Write? = null

    val hasPending: Boolean get() = synchronized(lock) { failed != null }

    init {
        scope.launch { for (write in writes) send(write) }
    }

    fun publish(event: PublishEvent, queue: SavedQueue?, playing: Boolean): Boolean {
        if (queue == null || queue.keys.isEmpty()) return false
        val now = local()
        val write = synchronized(lock) {
            when (event) {
                PublishEvent.PLAY, PublishEvent.TRANSITION -> engaged = true
                PublishEvent.PAUSE, PublishEvent.TICK, PublishEvent.STOP -> if (!engaged) return false
            }
            val previous = last
            if (event == PublishEvent.TICK && previous != null && now - previous.at < periodMs) return false
            if (previous != null && same(previous, queue, playing, now)) {
                if (event == PublishEvent.STOP) engaged = false
                return false
            }
            if (event == PublishEvent.STOP) engaged = false
            Write(queue, playing, now).also { last = it }
        }
        writes.trySend(write)
        return true
    }

    fun reset() = synchronized(lock) {
        engaged = false
        last = null
        failed = null
    }

    fun dropPending() = synchronized(lock) { failed = null }

    fun retryPending(): Boolean {
        val pending = synchronized(lock) { failed } ?: return false
        writes.trySend(pending.copy(retry = true))
        return true
    }

    private fun same(previous: Write, queue: SavedQueue, playing: Boolean, now: Long): Boolean {
        if (previous.queue.keys != queue.keys || previous.queue.index != queue.index || previous.playing != playing) return false
        return if (playing) {
            now - previous.at < SAME_WINDOW_MS
        } else {
            abs(previous.queue.positionMs - queue.positionMs) < SAME_WINDOW_MS
        }
    }

    private suspend fun send(write: Write) {
        val device = attempt { gateway.device() } ?: return
        if (online()) clock.sync()
        val at = clock.toServer(write.at)
        if (!write.retry) ledger.update { it.copy(updatedAt = maxOf(it.updatedAt, at)) }
        if (!online()) {
            fail(write)
            return
        }
        val synced = ledger.load()
        var previousRev = synced.syncedRev
        if (write.retry || hasPending) {
            val remote = try {
                gateway.read()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(write)
                return
            }
            if (write.retry && !ContinuityMerge.canRetryWrite(remote, synced.syncedRev, device.id, synced.syncedDeviceId)) {
                synchronized(lock) { if (failed?.at == write.at) failed = null }
                return
            }
            previousRev = ContinuityMerge.nextRev(remote) ?: previousRev
        }
        val state = RemotePlayback.from(
            saved = write.queue,
            playing = write.playing,
            deviceId = device.id,
            deviceName = device.name,
            updatedAt = at,
            previousRev = previousRev,
        ) ?: return
        try {
            gateway.write(state)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fail(write)
            return
        }
        ledger.update { it.copy(syncedRev = state.rev, syncedDeviceId = device.id) }
        synchronized(lock) { if (failed.let { it == null || it.at <= write.at }) failed = null }
    }

    private fun fail(write: Write) = synchronized(lock) {
        val current = failed
        if (current == null || current.at <= write.at) failed = write.copy(retry = false)
    }

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    companion object {
        const val PERIOD_MS = 60_000L
        const val SAME_WINDOW_MS = 2_000L
    }
}
