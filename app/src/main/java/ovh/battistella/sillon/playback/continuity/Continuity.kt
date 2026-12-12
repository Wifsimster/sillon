package ovh.battistella.sillon.playback.continuity

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import ovh.battistella.sillon.data.network.NetworkMonitor
import javax.inject.Inject
import javax.inject.Singleton

enum class ContinuityRequest { FOREGROUND, CANCEL }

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

    private val _requests = Channel<ContinuityRequest>(Channel.BUFFERED)
    val requests: Flow<ContinuityRequest> = _requests.receiveAsFlow()

    fun foreground() {
        _requests.trySend(ContinuityRequest.FOREGROUND)
    }

    fun cancel() {
        _requests.trySend(ContinuityRequest.CANCEL)
    }

    fun dismiss() = coordinator.accepted()
}
