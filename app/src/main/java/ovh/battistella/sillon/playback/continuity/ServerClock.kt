package ovh.battistella.sillon.playback.continuity

import kotlinx.coroutines.CancellationException

class ServerClock(
    private val gateway: NowPlayingGateway,
    private val local: () -> Long,
    private val refreshMs: Long = REFRESH_MS,
) {
    @Volatile private var offset: Long? = null
    @Volatile private var syncedAt: Long = 0L

    val offsetMs: Long? get() = offset

    fun now(): Long = toServer(local())

    fun toServer(localAt: Long): Long = localAt + (offset ?: 0L)

    suspend fun sync() {
        val known = offset
        if (known != null && local() - syncedAt < refreshMs) return
        val fresh = try {
            gateway.clockOffsetMs()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return
        offset = fresh
        syncedAt = local()
    }

    companion object {
        const val REFRESH_MS = 60 * 60_000L
    }
}
