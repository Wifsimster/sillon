package ovh.battistella.sillon.data.plex

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class PlexPin(
    val id: Long,
    val code: String,
    val authToken: String? = null,
    val expiresIn: Long = 0,
)

@Serializable
data class PlexResource(
    val name: String,
    val clientIdentifier: String,
    val provides: String = "",
    val owned: Boolean = false,
    val accessToken: String? = null,
    val connections: List<PlexConnection> = emptyList(),
) {
    val isServer: Boolean get() = provides.split(',').any { it.trim() == "server" }
}

@Serializable
data class PlexConnection(
    val protocol: String = "",
    val address: String = "",
    val port: Int = 0,
    val uri: String,
    val local: Boolean = false,
    val relay: Boolean = false,
)

@Serializable
data class PlexResponse(
    @SerialName("MediaContainer") val container: MediaContainer = MediaContainer(),
)

@Serializable
data class MediaContainer(
    val size: Int = 0,
    val totalSize: Int? = null,
    val machineIdentifier: String? = null,
    @SerialName("Directory") val directories: List<PlexDirectory> = emptyList(),
    @SerialName("Metadata") val metadata: List<PlexMetadata> = emptyList(),
    @SerialName("Hub") val hubs: List<PlexHub> = emptyList(),
    @SerialName("Level") val levels: List<PlexLevel> = emptyList(),
    val playQueueID: Long? = null,
    /** A transient token, from `/security/token`. */
    val token: String? = null,
)

@Serializable
data class PlexHub(
    val type: String = "",
    val title: String = "",
    val hubIdentifier: String = "",
    @SerialName("Metadata") val metadata: List<PlexMetadata> = emptyList(),
)

@Serializable
data class PlexDirectory(
    val key: String,
    val title: String,
    val type: String = "",
) {
    val isMusic: Boolean get() = type == TYPE_MUSIC_SECTION

    companion object {
        const val TYPE_MUSIC_SECTION = "artist"
    }
}

@Serializable
data class PlexMetadata(
    val ratingKey: String = "",
    val key: String? = null,
    val type: String = "",
    val title: String = "",
    val parentRatingKey: String? = null,
    val parentTitle: String? = null,
    val grandparentTitle: String? = null,
    val grandparentRatingKey: String? = null,
    val originalTitle: String? = null,
    val index: Int? = null,
    val parentIndex: Int? = null,
    val year: Int? = null,
    val parentYear: Int? = null,
    val duration: Long? = null,
    val leafCount: Int? = null,
    val userRating: Float? = null,
    val ratingCount: Long? = null,
    val viewCount: Int? = null,
    val viewedLeafCount: Int? = null,
    /** Last play, in seconds since the epoch. */
    val lastViewedAt: Long? = null,
    @SerialName("Stations") val stations: PlexStations? = null,
    val normalizationGain: Float? = null,
    val thumb: String? = null,
    val parentThumb: String? = null,
    val grandparentThumb: String? = null,
    val composite: String? = null,
    @SerialName("Media") val media: List<PlexMedia> = emptyList(),
    @SerialName("Genre") val genres: List<PlexTag> = emptyList(),
    val viewOffset: Long? = null,
    val sessionKey: String? = null,
    val playlistItemID: JsonPrimitive? = null,
    val smart: JsonPrimitive? = null,
    @SerialName("User") val user: PlexSessionUser? = null,
    @SerialName("Player") val player: PlexPlayer? = null,
    @SerialName("Session") val session: PlexPlaySession? = null,
    @SerialName("TranscodeSession") val transcodeSession: JsonElement? = null,
) {
    val artwork: String? get() = thumb ?: composite ?: parentThumb ?: grandparentThumb

    val isSmartPlaylist: Boolean get() = smart?.content == "1" || smart?.content == "true"

    val playlistEntryId: String? get() = playlistItemID?.content?.takeIf { it.isNotBlank() }

    val partKey: String? get() = media.firstOrNull()?.parts?.firstOrNull()?.key

    val stars: Float? get() = userRating?.takeIf { it > 0f }?.div(2f)

    private val audioStream: PlexStream?
        get() = media.firstOrNull()?.parts?.firstOrNull()?.streams?.firstOrNull { it.streamType == 2 }

    val trackGain: Float? get() = normalizationGain ?: audioStream?.gain

    val albumGain: Float? get() = audioStream?.albumGain ?: trackGain

    val audioStreamId: Long? get() = audioStream?.id

    val trackArtist: String? get() = originalTitle ?: grandparentTitle

    /** Path of the track's lyrics on a Plex server, when it has some. */
    val lyricsKey: String?
        get() = media.firstOrNull()?.parts?.firstOrNull()?.streams
            ?.firstOrNull { it.streamType == STREAM_LYRICS && !it.key.isNullOrBlank() }?.key

    companion object {
        const val STREAM_LYRICS = 4
    }
}

@Serializable
data class PlexSessionUser(
    val id: JsonPrimitive? = null,
    val title: String = "",
    val thumb: String? = null,
)

@Serializable
data class PlexPlayer(
    val machineIdentifier: String = "",
    val title: String = "",
    val product: String = "",
    val platform: String = "",
    val state: String = "",
)

@Serializable
data class PlexPlaySession(
    val id: String = "",
)

@Serializable
data class PlexMedia(
    val audioCodec: String? = null,
    val container: String? = null,
    val bitrate: Int? = null,
    @SerialName("Part") val parts: List<PlexPart> = emptyList(),
)

@Serializable
data class PlexPart(
    val key: String,
    val duration: Long? = null,
    @SerialName("Stream") val streams: List<PlexStream> = emptyList(),
)

@Serializable
data class PlexStream(
    val streamType: Int = 0,
    val key: String? = null,
    val format: String? = null,
    val gain: Float? = null,
    val albumGain: Float? = null,
    val peak: Float? = null,
    val albumPeak: Float? = null,
    val codec: String? = null,
    val samplingRate: Int? = null,
    val bitDepth: Int? = null,
    val bitrate: Int? = null,
    val id: Long? = null,
)

@Serializable
data class PlexLevel(val v: Float = 0f)

@Serializable
data class PlexStations(
    @SerialName("Metadata") val metadata: List<PlexMetadata> = emptyList(),
)

@Serializable
data class PlexTag(
    val tag: String = "",
)
