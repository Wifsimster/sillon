package ovh.battistella.sillon.data.continuity

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import ovh.battistella.sillon.data.plex.PlexJson
import ovh.battistella.sillon.data.settings.SavedMystery
import ovh.battistella.sillon.data.settings.SavedQueue

@Serializable
data class RemotePlaybackState(
    val schema: Int,
    val deviceId: String,
    val deviceName: String,
    val updatedAt: Long,
    val rev: Long,
    val trackId: String,
    val keys: List<String>,
    val index: Int,
    val positionMs: Long,
    val playing: Boolean,
    val title: String = "",
    val artist: String = "",
    val mystery: SavedMystery? = null,
) {
    val isValid: Boolean
        get() = schema == RemotePlayback.SCHEMA_VERSION &&
            deviceId.isNotBlank() &&
            keys.isNotEmpty() &&
            index in keys.indices &&
            keys[index] == trackId &&
            positionMs >= 0

    fun toSavedQueue(): SavedQueue = SavedQueue(
        keys = keys,
        index = index,
        positionMs = positionMs,
        title = title,
        artist = artist,
        mystery = mystery,
    )
}

object RemotePlayback {
    const val SCHEMA_VERSION = 1
    const val PREFS_ID = "sillon-nowplaying"
    const val CLIENT = "sillon"
    const val PREFS_KEY = "nowPlaying"
    const val MAX_KEYS = 200
    const val KEYS_BEFORE = 20

    fun encode(state: RemotePlaybackState): String =
        PlexJson.encodeToString(RemotePlaybackState.serializer(), state)

    fun decode(value: String?): RemotePlaybackState? {
        if (value.isNullOrBlank()) return null
        val element = runCatching { PlexJson.parseToJsonElement(value) }.getOrNull() as? JsonObject ?: return null
        val schema = runCatching { element["schema"]?.jsonPrimitive?.int }.getOrNull() ?: return null
        if (schema != SCHEMA_VERSION) return null
        return runCatching { PlexJson.decodeFromJsonElement(RemotePlaybackState.serializer(), element) }
            .getOrNull()
            ?.takeIf { it.isValid }
    }

    fun from(
        saved: SavedQueue,
        playing: Boolean,
        deviceId: String,
        deviceName: String,
        updatedAt: Long,
        previousRev: Long?,
        maxKeys: Int = MAX_KEYS,
        keysBefore: Int = KEYS_BEFORE,
    ): RemotePlaybackState? {
        if (saved.keys.isEmpty() || saved.index !in saved.keys.indices) return null
        val window = window(saved.keys.size, saved.index, maxKeys, keysBefore)
        val keys = saved.keys.subList(window.first, window.last + 1).toList()
        val index = saved.index - window.first
        return RemotePlaybackState(
            schema = SCHEMA_VERSION,
            deviceId = deviceId,
            deviceName = deviceName,
            updatedAt = updatedAt,
            rev = (previousRev ?: 0L) + 1,
            trackId = keys[index],
            keys = keys,
            index = index,
            positionMs = saved.positionMs.coerceAtLeast(0),
            playing = playing,
            title = saved.title,
            artist = saved.artist,
            mystery = saved.mystery?.copy(offline = false),
        )
    }

    fun window(size: Int, index: Int, maxKeys: Int = MAX_KEYS, keysBefore: Int = KEYS_BEFORE): IntRange {
        require(maxKeys > 0) { "maxKeys must be positive" }
        if (size <= 0) return IntRange.EMPTY
        val cap = minOf(size, maxKeys)
        val before = keysBefore.coerceIn(0, cap - 1)
        val start = (index - before).coerceIn(0, size - cap)
        return start until start + cap
    }
}
