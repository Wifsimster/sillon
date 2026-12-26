package ovh.battistella.sillon.playback.continuity

import kotlinx.coroutines.delay
import ovh.battistella.sillon.data.continuity.RemotePlayback
import ovh.battistella.sillon.data.continuity.RemotePlaybackState
import ovh.battistella.sillon.data.settings.SavedQueue
import java.io.IOException

class FakeGateway : NowPlayingGateway {
    var device: ContinuityDevice? = ContinuityDevice("phone", "Pixel")
    var remote: RemotePlaybackState? = null
    var readDelayMs = 0L
    var failReads = false
    var failWrites = false
    var offset: Long? = 0L
    var onRead: () -> Unit = {}
    var reads = 0
    val writes = mutableListOf<RemotePlaybackState>()

    override suspend fun device(): ContinuityDevice? = device

    override suspend fun read(): RemotePlaybackState? {
        reads++
        if (readDelayMs > 0) delay(readDelayMs)
        onRead()
        if (failReads) throw IOException("offline")
        return remote
    }

    override suspend fun write(state: RemotePlaybackState) {
        if (failWrites) throw IOException("offline")
        writes += state
        remote = state
    }

    override suspend fun clockOffsetMs(): Long? = offset
}

class FakeLedger(var value: ContinuityLedger = ContinuityLedger()) : ContinuityLedgerStore {
    override suspend fun load(): ContinuityLedger = value

    override suspend fun update(transform: (ContinuityLedger) -> ContinuityLedger) {
        value = transform(value)
    }
}

class FakePlayer(
    var queue: SavedQueue? = null,
    var savedQueue: SavedQueue? = null,
) : ContinuityPlayer {
    var busy = false
    var playable = true
    var adoptDelayMs = 0L
    val adopted = mutableListOf<RemotePlaybackState>()
    val restored = mutableListOf<SavedQueue?>()

    override fun isBusy(): Boolean = busy

    override fun current(): SavedQueue? = queue

    override suspend fun saved(): SavedQueue? = savedQueue

    override suspend fun adopt(remote: RemotePlaybackState): Boolean {
        if (adoptDelayMs > 0) delay(adoptDelayMs)
        if (!playable) return false
        adopted += remote
        queue = remote.toSavedQueue()
        return true
    }

    override suspend fun restore(queue: SavedQueue?) {
        restored += queue
        this.queue = queue
    }
}

val localQueue = SavedQueue(keys = listOf("l1", "l2", "l3"), index = 0, positionMs = 10_000, title = "Local", artist = "Here")

val otherQueue = SavedQueue(
    keys = (1..20).map { "t$it" },
    index = 6,
    positionMs = 92_000,
    title = "Track 7",
    artist = "Artist",
)

fun remoteState(
    updatedAt: Long = 1_000_000L,
    rev: Long = 5L,
    deviceId: String = "pc",
    deviceName: String = "PC Bureau",
    playing: Boolean = false,
    queue: SavedQueue = otherQueue,
): RemotePlaybackState = RemotePlayback.from(
    saved = queue,
    playing = playing,
    deviceId = deviceId,
    deviceName = deviceName,
    updatedAt = updatedAt,
    previousRev = rev - 1,
)!!
