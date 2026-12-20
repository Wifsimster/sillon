package ovh.battistella.sillon.data.repository

import ovh.battistella.sillon.data.plex.PlexMetadata

object TopTracks {
    const val BATCH = 100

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
}
