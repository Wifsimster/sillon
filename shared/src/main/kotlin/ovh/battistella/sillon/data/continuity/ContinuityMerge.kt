package ovh.battistella.sillon.data.continuity

data class LocalPlayback(
    val hasQueue: Boolean,
    val playing: Boolean,
    val updatedAt: Long,
    val syncedRev: Long?,
    val syncedDeviceId: String? = null,
)

sealed interface ContinuityDecision {
    data object KeepLocal : ContinuityDecision

    data class AdoptRemotePaused(val remote: RemotePlaybackState) : ContinuityDecision

    data class AlsoPlayingElsewhere(val remote: RemotePlaybackState) : ContinuityDecision
}

data class ResolvedQueue(val keys: List<String>, val index: Int, val positionMs: Long)

object ContinuityMerge {
    const val LIVE_WINDOW_MS = 3 * 60_000L
    const val MAX_FUTURE_SKEW_MS = 5 * 60_000L

    fun decide(
        local: LocalPlayback,
        remote: RemotePlaybackState?,
        myDeviceId: String,
        now: Long,
    ): ContinuityDecision {
        if (remote == null || !remote.isValid) return ContinuityDecision.KeepLocal
        if (remote.deviceId == myDeviceId) return ContinuityDecision.KeepLocal
        if (isSeen(remote, local.syncedRev, local.syncedDeviceId)) return ContinuityDecision.KeepLocal
        val remoteAt = effectiveUpdatedAt(remote, now)
        val newer = !local.hasQueue || remoteAt > local.updatedAt
        if (!newer) return ContinuityDecision.KeepLocal
        return if (local.playing) {
            if (isLive(remote, now)) ContinuityDecision.AlsoPlayingElsewhere(remote) else ContinuityDecision.KeepLocal
        } else {
            ContinuityDecision.AdoptRemotePaused(remote)
        }
    }

    fun isLive(remote: RemotePlaybackState, now: Long): Boolean =
        remote.playing && now - effectiveUpdatedAt(remote, now) <= LIVE_WINDOW_MS

    fun effectiveUpdatedAt(remote: RemotePlaybackState, now: Long): Long =
        if (remote.updatedAt > now + MAX_FUTURE_SKEW_MS) now else remote.updatedAt

    fun isSeen(remote: RemotePlaybackState, syncedRev: Long?, syncedDeviceId: String?): Boolean =
        syncedRev != null && remote.rev == syncedRev && (syncedDeviceId == null || remote.deviceId == syncedDeviceId)

    fun canRetryWrite(
        remote: RemotePlaybackState?,
        syncedRev: Long?,
        myDeviceId: String,
        syncedDeviceId: String? = null,
    ): Boolean =
        remote == null || !remote.isValid || remote.deviceId == myDeviceId || isSeen(remote, syncedRev, syncedDeviceId)

    fun nextRev(remote: RemotePlaybackState?): Long? = remote?.takeIf { it.isValid }?.rev

    fun resolve(remote: RemotePlaybackState, available: Set<String>): ResolvedQueue? {
        if (!remote.isValid) return null
        val keys = remote.keys.filter { it in available }
        if (keys.isEmpty()) return null
        val current = remote.keys[remote.index]
        if (current in available) {
            val index = remote.keys.subList(0, remote.index).count { it in available }
            return ResolvedQueue(keys, index, remote.positionMs)
        }
        val after = remote.keys.subList(remote.index + 1, remote.keys.size).firstOrNull { it in available }
        val index = if (after != null) remote.keys.subList(0, remote.index).count { it in available } else keys.lastIndex
        return ResolvedQueue(keys, index, 0L)
    }

    fun clockOffsetMs(sentAt: Long, serverReceivedAt: Long, serverSentAt: Long, receivedAt: Long): Long =
        ((serverReceivedAt - sentAt) + (serverSentAt - receivedAt)) / 2
}
