package ovh.battistella.sillon.playback.continuity

import ovh.battistella.sillon.data.continuity.RemotePlaybackState
import ovh.battistella.sillon.data.settings.SavedQueue

data class ContinuityDevice(val id: String, val name: String)

interface NowPlayingGateway {
    suspend fun device(): ContinuityDevice?

    suspend fun read(): RemotePlaybackState?

    suspend fun write(state: RemotePlaybackState)

    suspend fun clockOffsetMs(): Long?
}

data class ContinuityLedger(
    val updatedAt: Long = 0L,
    val syncedRev: Long? = null,
    val syncedDeviceId: String? = null,
)

interface ContinuityLedgerStore {
    suspend fun load(): ContinuityLedger

    suspend fun update(transform: (ContinuityLedger) -> ContinuityLedger)
}

interface ContinuityPlayer {
    fun isBusy(): Boolean

    fun current(): SavedQueue?

    suspend fun saved(): SavedQueue?

    suspend fun adopt(remote: RemotePlaybackState): Boolean

    suspend fun restore(queue: SavedQueue?)
}
