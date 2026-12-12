package ovh.battistella.sillon.playback.continuity

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import ovh.battistella.sillon.data.storage.AppStorage
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DataStoreLedger @Inject constructor(storage: AppStorage) : ContinuityLedgerStore {
    private val prefs = storage.preferences("continuity")

    override suspend fun load(): ContinuityLedger = read(prefs.data.first())

    override suspend fun update(transform: (ContinuityLedger) -> ContinuityLedger) {
        prefs.edit { stored ->
            val next = transform(read(stored))
            stored[UPDATED_AT] = next.updatedAt
            val rev = next.syncedRev
            if (rev != null) stored[SYNCED_REV] = rev else stored.remove(SYNCED_REV)
            val device = next.syncedDeviceId
            if (device != null) stored[SYNCED_DEVICE] = device else stored.remove(SYNCED_DEVICE)
        }
    }

    private fun read(stored: Preferences): ContinuityLedger = ContinuityLedger(
        updatedAt = stored[UPDATED_AT] ?: 0L,
        syncedRev = stored[SYNCED_REV],
        syncedDeviceId = stored[SYNCED_DEVICE],
    )

    private companion object {
        val UPDATED_AT = longPreferencesKey("updated_at")
        val SYNCED_REV = longPreferencesKey("synced_rev")
        val SYNCED_DEVICE = stringPreferencesKey("synced_device")
    }
}
