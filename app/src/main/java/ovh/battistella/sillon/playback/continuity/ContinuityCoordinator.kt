package ovh.battistella.sillon.playback.continuity

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import ovh.battistella.sillon.data.continuity.ContinuityDecision
import ovh.battistella.sillon.data.continuity.ContinuityMerge
import ovh.battistella.sillon.data.continuity.LocalPlayback
import ovh.battistella.sillon.data.continuity.RemotePlaybackState
import ovh.battistella.sillon.data.settings.SavedQueue

enum class ContinuityTrigger(val deadlineMs: Long) {
    OPEN(1_500L),
    AUTO(1_500L),
    FOREGROUND(5_000L),
    RECONNECT(5_000L),
}

data class ResumedNotice(val deviceName: String, val rev: Long)

sealed interface CheckResult {
    data object Skipped : CheckResult

    data object Unreachable : CheckResult

    data class Kept(val decision: ContinuityDecision) : CheckResult

    data class Adopted(val remote: RemotePlaybackState) : CheckResult

    data class NothingPlayable(val remote: RemotePlaybackState) : CheckResult
}

class ContinuityCoordinator(
    private val gateway: NowPlayingGateway,
    private val ledger: ContinuityLedgerStore,
    private val clock: ServerClock,
    private val publisher: ContinuityPublisher,
) {
    private data class Resumed(val notice: ResumedNotice, val replaced: SavedQueue?, val previousUpdatedAt: Long)

    private val lock = Mutex()
    @Volatile private var resumed: Resumed? = null
    private val _notice = MutableStateFlow<ResumedNotice?>(null)
    val notice: StateFlow<ResumedNotice?> = _notice.asStateFlow()

    private sealed interface Gathered {
        data object Skipped : Gathered

        data class Read(val device: ContinuityDevice, val remote: RemotePlaybackState?) : Gathered
    }

    @Volatile private var deciding = false

    suspend fun check(trigger: ContinuityTrigger, player: ContinuityPlayer): CheckResult {
        var held = false
        try {
            val gathered = try {
                withTimeout(trigger.deadlineMs) {
                    lock.lock()
                    held = true
                    val device = attempt { gateway.device() } ?: return@withTimeout Gathered.Skipped
                    Gathered.Read(device, gateway.read())
                }
            } catch (e: TimeoutCancellationException) {
                if (!held && deciding) lock.withLock { }
                return CheckResult.Unreachable
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return CheckResult.Unreachable
            }
            if (gathered !is Gathered.Read) return CheckResult.Skipped
            deciding = true
            return decide(gathered.device, gathered.remote, player)
        } finally {
            if (held) {
                deciding = false
                lock.unlock()
            }
        }
    }

    private suspend fun decide(device: ContinuityDevice, remote: RemotePlaybackState?, player: ContinuityPlayer): CheckResult {
        val saved = ledger.load()
        val current = player.current()
        val local = LocalPlayback(
            hasQueue = current != null || player.saved() != null,
            playing = player.isBusy(),
            updatedAt = saved.updatedAt,
            syncedRev = saved.syncedRev,
            syncedDeviceId = saved.syncedDeviceId,
        )
        val decision = ContinuityMerge.decide(local, remote, device.id, clock.now())
        if (decision !is ContinuityDecision.AdoptRemotePaused) {
            publisher.retryPending()
            return CheckResult.Kept(decision)
        }
        val adopted = decision.remote
        if (player.isBusy()) return CheckResult.Kept(ContinuityDecision.KeepLocal)
        val replaced = current ?: player.saved()
        val loaded = player.adopt(adopted)
        if (!loaded && player.isBusy()) return CheckResult.Kept(ContinuityDecision.KeepLocal)
        publisher.dropPending()
        ledger.update {
            it.copy(
                updatedAt = if (loaded) ContinuityMerge.effectiveUpdatedAt(adopted, clock.now()) else it.updatedAt,
                syncedRev = adopted.rev,
                syncedDeviceId = adopted.deviceId,
            )
        }
        if (!loaded) return CheckResult.NothingPlayable(adopted)
        publisher.reset()
        val notice = ResumedNotice(adopted.deviceName, adopted.rev)
        resumed = Resumed(notice, replaced, saved.updatedAt)
        _notice.value = notice
        return CheckResult.Adopted(adopted)
    }

    suspend fun cancel(player: ContinuityPlayer): Boolean = lock.withLock {
        val undo = resumed ?: return@withLock false
        resumed = null
        _notice.value = null
        if (player.isBusy()) return@withLock false
        player.restore(undo.replaced)
        ledger.update { it.copy(updatedAt = undo.previousUpdatedAt) }
        publisher.reset()
        true
    }

    fun accepted() {
        resumed = null
        _notice.value = null
    }

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}
