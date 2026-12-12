package ovh.battistella.sillon.playback.continuity

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import java.util.concurrent.atomic.AtomicBoolean
import ovh.battistella.sillon.data.network.NetworkMonitor
import javax.inject.Inject
import javax.inject.Singleton

enum class ContinuityRequest { FOREGROUND, CANCEL }

class ContinuityRequests {
    private val channel = Channel<ContinuityRequest>(Channel.UNLIMITED)
    private val foregroundQueued = AtomicBoolean(false)

    val flow: Flow<ContinuityRequest> = channel.receiveAsFlow().onEach {
        if (it == ContinuityRequest.FOREGROUND) foregroundQueued.set(false)
    }

    fun foreground() {
        if (foregroundQueued.compareAndSet(false, true)) channel.trySend(ContinuityRequest.FOREGROUND)
    }

    fun cancel() {
        foregroundQueued.set(false)
        channel.trySend(ContinuityRequest.CANCEL)
    }
}

@Singleton
class Continuity @Inject constructor(
    gateway: JellyfinNowPlaying,
    ledger: DataStoreLedger,
    network: NetworkMonitor,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val clock = ServerClock(gateway, System::currentTimeMillis)

    val publisher = ContinuityPublisher(
        gateway = gateway,
        ledger = ledger,
        clock = clock,
        online = network::isOnline,
        local = System::currentTimeMillis,
        scope = scope,
    )

    val coordinator = ContinuityCoordinator(gateway, ledger, clock, publisher)

    val online: Flow<Boolean> = network.online

    val notice: StateFlow<ResumedNotice?> = coordinator.notice

    private val queue = ContinuityRequests()
    val requests: Flow<ContinuityRequest> = queue.flow

    fun foreground() = queue.foreground()

    fun cancel() = queue.cancel()

    fun dismiss() = coordinator.accepted()
}
