package ovh.battistella.sillon.playback.continuity

import kotlinx.coroutines.flow.first
import ovh.battistella.sillon.data.continuity.RemotePlaybackState
import ovh.battistella.sillon.data.jellyfin.JellyfinApi
import ovh.battistella.sillon.data.plex.PlexDevice
import ovh.battistella.sillon.data.plex.ServerEndpoint
import ovh.battistella.sillon.data.plex.ServerKind
import ovh.battistella.sillon.data.session.Session
import ovh.battistella.sillon.data.session.SessionStore
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class JellyfinNowPlaying @Inject constructor(
    private val sessionStore: SessionStore,
    private val jellyfin: JellyfinApi,
    private val plexDevice: PlexDevice,
) : NowPlayingGateway {
    override suspend fun device(): ContinuityDevice? {
        server() ?: return null
        return ContinuityDevice(sessionStore.clientId(), plexDevice.deviceName)
    }

    override suspend fun read(): RemotePlaybackState? {
        val server = server() ?: return null
        return jellyfin.nowPlaying(server, sessionStore.clientId())
    }

    override suspend fun write(state: RemotePlaybackState) {
        val server = server() ?: return
        jellyfin.putNowPlaying(server, sessionStore.clientId(), state)
    }

    override suspend fun clockOffsetMs(): Long? {
        val server = server() ?: return null
        return jellyfin.serverClockOffsetMs(server, sessionStore.clientId())
    }

    private suspend fun server(): ServerEndpoint? =
        (sessionStore.session.first() as? Session.Ready)?.server?.endpoint?.takeIf { it.kind == ServerKind.JELLYFIN }
}
