package ovh.battistella.sillon.desktop.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import ovh.battistella.sillon.data.continuity.ContinuityDecision
import ovh.battistella.sillon.data.continuity.ContinuityMerge
import ovh.battistella.sillon.data.continuity.LocalPlayback
import ovh.battistella.sillon.data.continuity.RemotePlayback
import ovh.battistella.sillon.data.continuity.RemotePlaybackState
import ovh.battistella.sillon.data.settings.SavedQueue

interface NowPlayingRemote {
    suspend fun enabled(): Boolean

    suspend fun read(): RemotePlaybackState?

    suspend fun write(state: RemotePlaybackState)

    suspend fun clockOffsetMs(): Long?
}

data class ContinuityMeta(
    val updatedAt: Long = 0,
    val syncedRev: Long? = null,
    val syncedDeviceId: String? = null,
    val pendingWrite: Boolean = false,
)

interface ContinuityMetaStore {
    suspend fun load(): ContinuityMeta

    suspend fun save(meta: ContinuityMeta)
}

enum class LoadResult { LOADED, NOTHING_PLAYABLE, SKIPPED }

interface ContinuityPlayer {
    val playing: Boolean

    fun mark(): Any?

    fun current(): SavedQueue?

    suspend fun saved(): SavedQueue?

    suspend fun adopt(remote: RemotePlaybackState, mark: Any?): LoadResult

    suspend fun restore(queue: SavedQueue): LoadResult

    suspend fun clear()
}

data class Resumed(val deviceName: String, val previous: SavedQueue?, val previousUpdatedAt: Long)

class Continuity(
    private val remote: NowPlayingRemote,
    private val store: ContinuityMetaStore,
    private val deviceId: suspend () -> String,
    private val deviceName: String,
    private val online: () -> Boolean,
    private val clock: () -> Long = System::currentTimeMillis,
    private val readTimeoutMs: Long = READ_TIMEOUT_MS,
) {
    private val mutex = Mutex()
    private var offset: Long? = null
    private var offsetAt = 0L

    @Volatile var armed: Boolean = false
        private set

    private val _resumed = MutableStateFlow<Resumed?>(null)
    val resumed: StateFlow<Resumed?> = _resumed.asStateFlow()

    fun arm() {
        armed = true
    }

    fun disarm() {
        armed = false
    }

    fun dismiss() {
        _resumed.value = null
    }

    private data class Published(val keys: List<String>, val index: Int, val playing: Boolean, val at: Long)

    private var lastPublished: Published? = null

    suspend fun publish(queue: SavedQueue?, playing: Boolean, start: Boolean = false) = mutex.withLock {
        if (!armed || queue == null) return@withLock
        val at = clock()
        val previous = lastPublished
        if (start && playing && previous != null && previous.playing && previous.keys == queue.keys && previous.index == queue.index &&
            at - previous.at < PUBLISH_PERIOD_MS
        ) {
            return@withLock
        }
        lastPublished = Published(queue.keys, queue.index, playing, at)
        val stamped = loadMeta().copy(updatedAt = serverNow())
        saveMeta(stamped)
        if (!enabled()) return@withLock
        if (!online()) {
            saveMeta(stamped.copy(pendingWrite = true))
            return@withLock
        }
        write(queue, playing, stamped.updatedAt, stamped.syncedRev, stamped)
    }

    suspend fun check(player: ContinuityPlayer): Boolean = mutex.withLock {
        if (!online() || !enabled()) return@withLock false
        val mark = player.mark()
        val id = deviceId()
        val read = withTimeoutOrNull(readTimeoutMs) { runCatching { remote.read() } } ?: return@withLock false
        if (read.isFailure) return@withLock false
        val state = read.getOrNull()
        var meta = loadMeta()
        if (meta.pendingWrite) {
            val queue = player.current() ?: player.saved()
            if (queue != null && ContinuityMerge.canRetryWrite(state, meta.syncedRev, id, meta.syncedDeviceId)) {
                write(queue, player.playing, meta.updatedAt, ContinuityMerge.nextRev(state) ?: meta.syncedRev, meta)
                return@withLock false
            }
            meta = meta.copy(pendingWrite = false)
            saveMeta(meta)
        }
        val local = player.current() ?: player.saved()
        val now = serverNow()
        val decision = ContinuityMerge.decide(
            LocalPlayback(
                hasQueue = local != null,
                playing = player.playing,
                updatedAt = meta.updatedAt,
                syncedRev = meta.syncedRev,
                syncedDeviceId = meta.syncedDeviceId,
            ),
            state,
            id,
            now,
        )
        if (decision !is ContinuityDecision.AdoptRemotePaused) return@withLock false
        val adopted = decision.remote
        val seen = meta.copy(syncedRev = adopted.rev, syncedDeviceId = adopted.deviceId)
        if (adopted.mystery?.revealed == false) {
            saveMeta(seen)
            return@withLock false
        }
        when (player.adopt(adopted, mark)) {
            LoadResult.LOADED -> {
                disarm()
                saveMeta(seen.copy(updatedAt = ContinuityMerge.effectiveUpdatedAt(adopted, now)))
                _resumed.value = Resumed(adopted.deviceName, local, meta.updatedAt)
                true
            }
            LoadResult.NOTHING_PLAYABLE -> {
                saveMeta(seen)
                false
            }
            LoadResult.SKIPPED -> false
        }
    }

    suspend fun undo(player: ContinuityPlayer): Boolean = mutex.withLock {
        val resumed = _resumed.value ?: return@withLock false
        _resumed.value = null
        disarm()
        val previous = resumed.previous
        if (previous == null) {
            player.clear()
        } else if (player.restore(previous) != LoadResult.LOADED) {
            _resumed.value = resumed
            return@withLock false
        }
        saveMeta(loadMeta().copy(updatedAt = resumed.previousUpdatedAt))
        true
    }

    private suspend fun write(
        queue: SavedQueue,
        playing: Boolean,
        updatedAt: Long,
        previousRev: Long?,
        meta: ContinuityMeta,
    ) {
        val id = deviceId()
        val state = RemotePlayback.from(queue, playing, id, deviceName, updatedAt, previousRev) ?: return
        val next = if (runCatching { remote.write(state) }.isSuccess) {
            meta.copy(syncedRev = state.rev, syncedDeviceId = id, pendingWrite = false)
        } else {
            meta.copy(pendingWrite = true)
        }
        saveMeta(next)
    }

    private suspend fun serverNow(): Long {
        val local = clock()
        val stale = offset == null || local - offsetAt >= OFFSET_REFRESH_MS
        if (stale && online() && enabled()) {
            withTimeoutOrNull(readTimeoutMs) { runCatching { remote.clockOffsetMs() }.getOrNull() }?.let {
                offset = it
                offsetAt = local
            }
        }
        return local + (offset ?: 0L)
    }

    private suspend fun enabled(): Boolean = runCatching { remote.enabled() }.getOrDefault(false)

    private suspend fun loadMeta(): ContinuityMeta = runCatching { store.load() }.getOrDefault(ContinuityMeta())

    private suspend fun saveMeta(meta: ContinuityMeta) {
        runCatching { store.save(meta) }
    }

    companion object {
        const val READ_TIMEOUT_MS = 4_000L
        const val PUBLISH_PERIOD_MS = 60_000L
        const val OFFSET_REFRESH_MS = 60 * 60_000L
    }
}
