package ovh.battistella.sillon.data.repository

import ovh.battistella.sillon.data.plex.PlexMetadata
import java.text.Normalizer
import java.util.Locale

object TopTracks {
    const val BATCH = 100
    const val POOL = 300

    private const val PLEX_TRACK = "10"
    private const val PLEX_START = "X-Plex-Container-Start"
    private const val PLEX_SIZE = "X-Plex-Container-Size"

    fun plexPopular(size: Int = BATCH): List<Pair<String, String>> = listOf(
        "type" to PLEX_TRACK,
        "sort" to "ratingCount:desc",
        PLEX_START to "0",
        PLEX_SIZE to size.toString(),
    )

    fun plexMostPlayed(size: Int = BATCH): List<Pair<String, String>> = listOf(
        "type" to PLEX_TRACK,
        "sort" to "viewCount:desc",
        PLEX_START to "0",
        PLEX_SIZE to size.toString(),
    )

    fun jellyfinMostPlayed(sectionKey: String, limit: Int = BATCH): List<Pair<String, String>> = listOf(
        "parentId" to sectionKey,
        "includeItemTypes" to "Audio",
        "recursive" to "true",
        "isPlayed" to "true",
        "sortBy" to "PlayCount",
        "sortOrder" to "Descending",
        "limit" to limit.toString(),
        "enableTotalRecordCount" to "false",
    )

    fun filterPopular(tracks: List<PlexMetadata>): List<PlexMetadata> =
        tracks.filter { (it.ratingCount ?: 0L) > 0L }

    fun filterMostPlayed(tracks: List<PlexMetadata>): List<PlexMetadata> =
        tracks.filter { (it.viewCount ?: 0) > 0 }

    fun withoutRepeats(tracks: List<PlexMetadata>, limit: Int = BATCH): List<PlexMetadata> =
        tracks.distinctBy { songOf(it) ?: it.ratingKey }.take(limit)

    private fun songOf(track: PlexMetadata): Pair<String, String>? {
        val credit = performers(track.originalTitle).firstOrNull()
            ?: performers(track.grandparentTitle).firstOrNull()?.takeUnless { isCompilationArtist(track.grandparentTitle) }
            ?: return null
        val artist = normalize(credit).ifEmpty { return null }
        val title = normalize(track.title.replace(REMASTER, "")).ifEmpty { return null }
        return artist to title
    }

    private fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(ACCENTS, "")
            .lowercase(Locale.ROOT)
            .replace(PUNCTUATION, " ")
            .trim()

    private const val REMASTER_LABEL =
        """(?:\d{4}\s+)?(?:digital(?:ly)?\s+)?remaster(?:ed)?(?:\s+\d{4})?(?:\s+version)?"""
    private val REMASTER = Regex(
        """\s*(?:[(\[]$REMASTER_LABEL[)\]]|\s[-–]\s+$REMASTER_LABEL)\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val ACCENTS = Regex("""\p{Mn}+""")
    private val PUNCTUATION = Regex("""[^\p{L}\p{N}]+""")
}
