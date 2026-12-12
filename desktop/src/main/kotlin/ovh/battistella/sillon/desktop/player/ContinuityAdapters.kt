package ovh.battistella.sillon.desktop.player

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import ovh.battistella.sillon.data.continuity.RemotePlaybackState
import ovh.battistella.sillon.data.jellyfin.JellyfinApi
import ovh.battistella.sillon.data.plex.ServerEndpoint
import ovh.battistella.sillon.data.plex.ServerKind
import ovh.battistella.sillon.data.storage.AppStorage

class JellyfinNowPlaying(
    private val api: JellyfinApi,
    private val endpoint: suspend () -> ServerEndpoint?,
    private val deviceId: suspend () -> String,
) : NowPlayingRemote {
    override suspend fun enabled(): Boolean = endpoint()?.kind == ServerKind.JELLYFIN

    override suspend fun read(): RemotePlaybackState? = api.nowPlaying(jellyfin(), deviceId())

    override suspend fun write(state: RemotePlaybackState) = api.putNowPlaying(jellyfin(), deviceId(), state)

    override suspend fun clockOffsetMs(): Long? = api.serverClockOffsetMs(jellyfin(), deviceId())

    private suspend fun jellyfin(): ServerEndpoint =
        checkNotNull(endpoint()?.takeIf { it.kind == ServerKind.JELLYFIN }) { "Not signed in to Jellyfin" }
}

class DesktopContinuityStore(storage: AppStorage) : ContinuityMetaStore {
    private val prefs = storage.preferences("continuity")

    override suspend fun load(): ContinuityMeta {
        val data = prefs.data.first()
        return ContinuityMeta(
            updatedAt = data[UPDATED_AT] ?: 0L,
            syncedRev = data[SYNCED_REV],
            syncedDeviceId = data[SYNCED_DEVICE],
            pendingWrite = data[PENDING_WRITE] ?: false,
        )
    }

    override suspend fun save(meta: ContinuityMeta) {
        prefs.edit {
            it[UPDATED_AT] = meta.updatedAt
            if (meta.syncedRev != null) it[SYNCED_REV] = meta.syncedRev else it.remove(SYNCED_REV)
            if (meta.syncedDeviceId != null) it[SYNCED_DEVICE] = meta.syncedDeviceId else it.remove(SYNCED_DEVICE)
            it[PENDING_WRITE] = meta.pendingWrite
        }
    }

    private companion object {
        val UPDATED_AT = longPreferencesKey("updated_at")
        val SYNCED_REV = longPreferencesKey("synced_rev")
        val SYNCED_DEVICE = stringPreferencesKey("synced_device")
        val PENDING_WRITE = booleanPreferencesKey("pending_write")
    }
}
