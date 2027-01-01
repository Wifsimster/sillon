package ovh.battistella.sillon.data.search

import ovh.battistella.sillon.data.genres.Genre
import ovh.battistella.sillon.data.genres.GenreAlbum
import ovh.battistella.sillon.data.plex.PlexHub
import ovh.battistella.sillon.data.plex.PlexMetadata
import ovh.battistella.sillon.data.repository.isCompilationArtist
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.min

enum class SearchKind { ARTIST, ALBUM, TRACK, PLAYLIST, GENRE }

data class SearchEntry(
    val kind: SearchKind,
    val key: String,
    val title: String,
    val subtitle: String? = null,
    val thumb: String? = null,
    val count: Int? = null,
)

data class SearchHit(val entry: SearchEntry, val score: Double, val matches: List<IntRange> = emptyList())

class SearchIndex(entries: List<SearchEntry> = emptyList()) {
    private val items = entries.distinctBy { it.kind to it.key }.map(::Indexed)

    fun find(query: String, limit: Int = LIMIT): List<SearchHit> = rank(items, query, limit)

    companion object {
        const val LIMIT = 50

        fun merge(query: String, local: List<SearchHit>, server: List<SearchEntry>, limit: Int = LIMIT): List<SearchHit> {
            val known = local.mapTo(HashSet()) { it.entry.kind to it.entry.key }
            val parsed = Query.of(query)
            val fresh = server.filter { it.kind to it.key !in known }.distinctBy { it.kind to it.key }.map { entry ->
                val item = Indexed(entry)
                item.match(parsed, typos = false) ?: item.match(parsed, typos = true) ?: SearchHit(entry, UNEXPLAINED)
            }
            return (local + fresh).sortedWith(BEST_FIRST).perKind(limit)
        }

        private fun rank(items: List<Indexed>, query: String, limit: Int): List<SearchHit> {
            val parsed = Query.of(query)
            if (parsed.isBlank) return emptyList()
            return items.groupBy { it.entry.kind }.values.flatMap { kind ->
                kind.mapNotNull { it.match(parsed, typos = false) }.ifEmpty { kind.mapNotNull { it.match(parsed, typos = true) } }
            }.sortedWith(BEST_FIRST).perKind(limit)
        }

        private fun List<SearchHit>.perKind(limit: Int): List<SearchHit> {
            val seen = HashMap<SearchKind, Int>()
            return filter { hit -> seen.merge(hit.entry.kind, 1, Int::plus)!! <= limit }
        }

        private const val UNEXPLAINED = 0.2
        private val BEST_FIRST = compareByDescending<SearchHit> { it.score }
            .thenBy { it.entry.kind }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.entry.title }

        fun library(albums: List<GenreAlbum>, genres: List<Genre>, playlists: List<PlexMetadata> = emptyList()): List<SearchEntry> = buildList {
            albums.filter { !it.artistKey.isNullOrBlank() && !it.artist.isNullOrBlank() && !isCompilationArtist(it.artist) }
                .groupBy { it.artistKey!! }
                .mapTo(this) { (key, own) ->
                    SearchEntry(SearchKind.ARTIST, key, own.first().artist!!, thumb = own.firstNotNullOfOrNull { it.artistThumb }, count = own.size)
                }
            albums.mapTo(this) { SearchEntry(SearchKind.ALBUM, it.key, it.title, it.artist, it.thumb) }
            genres.mapTo(this) { SearchEntry(SearchKind.GENRE, it.key, it.label, count = it.albums.size) }
            playlists.mapTo(this) { SearchEntry(SearchKind.PLAYLIST, it.ratingKey, it.title, thumb = it.artwork, count = it.leafCount) }
        }

        fun fromServer(hubs: List<PlexHub>): List<SearchEntry> = hubs.flatMap { hub ->
            hub.metadata.mapNotNull { item ->
                when (hub.type) {
                    "artist" -> SearchEntry(SearchKind.ARTIST, item.ratingKey, item.title, thumb = item.thumb)
                    "album" -> SearchEntry(SearchKind.ALBUM, item.ratingKey, item.title, item.parentTitle, item.artwork)
                    "track" -> SearchEntry(
                        SearchKind.TRACK, item.ratingKey, item.title,
                        listOfNotNull(item.trackArtist, item.parentTitle).joinToString(" · ").ifEmpty { null }, item.artwork,
                    )
                    else -> null
                }
            }
        }
    }
}

private class Word(val text: String, val start: Int, val from: Int)

private class Folded(source: String) {
    private val origin = ArrayList<Int>()
    val words: List<Word>
    val joined: String

    init {
        val letters = StringBuilder()
        val found = ArrayList<Word>()
        var begin = -1
        fun close() {
            if (begin >= 0) found += Word(letters.substring(begin), origin[begin], begin)
            begin = -1
        }
        source.forEachIndexed { i, char ->
            val plain = plain(char)
            when {
                plain == null -> close()
                plain.isNotEmpty() -> {
                    if (begin < 0) begin = letters.length
                    plain.forEach {
                        letters.append(it)
                        origin += i
                    }
                }
            }
        }
        close()
        words = found
        joined = letters.toString()
    }

    fun range(from: Int, to: Int): IntRange = origin[from]..origin[to - 1]

    private companion object {
        fun plain(char: Char): String? {
            if (char in 'a'..'z' || char in '0'..'9') return char.toString()
            if (char in 'A'..'Z') return char.lowercaseChar().toString()
            LIGATURES[char.lowercaseChar()]?.let { return it }
            if (Character.getType(char) == Character.NON_SPACING_MARK.toInt()) return ""
            if (!char.isLetterOrDigit()) return null
            return Normalizer.normalize(char.toString(), Normalizer.Form.NFD).lowercase(Locale.ROOT)
                .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
        }

        val LIGATURES = mapOf('œ' to "oe", 'æ' to "ae", 'ß' to "ss", 'ø' to "o", 'ł' to "l", 'đ' to "d", 'ð' to "d", 'þ' to "th", 'ı' to "i")
    }
}

private class Query(val raw: String, val words: List<String>, val joined: String) {
    val isBlank get() = raw.isEmpty()

    companion object {
        fun of(text: String): Query {
            val folded = Folded(text)
            val all = folded.words.map { it.text }
            return Query(text.trim(), all.filter { it !in ARTICLES }.ifEmpty { all }, folded.joined)
        }
    }
}

private val ARTICLES = setOf("the", "a", "an", "le", "la", "les", "l", "un", "une", "des")

private class Indexed(val entry: SearchEntry) {
    private val title = Folded(entry.title)
    private val subtitle = entry.subtitle?.let(::Folded)

    fun match(query: Query, typos: Boolean): SearchHit? {
        if (query.words.isEmpty()) {
            val at = entry.title.indexOf(query.raw, ignoreCase = true)
            return if (at < 0 || query.isBlank) null else hit(1.0 + if (entry.title.length == query.raw.length) WHOLE else 0.0, listOf(at until at + query.raw.length))
        }
        joined(query)?.let { return it }
        var total = 0.0
        var inTitle = 0
        val ranges = ArrayList<IntRange>()
        for (word in query.words) {
            val own = title.words.best(word, typos)
            val other = if (own != null && own.score >= 1.0) null else subtitle?.words?.best(word, typos)
            val otherScore = (other?.score ?: 0.0) * ELSEWHERE
            when {
                own != null && own.score >= otherScore -> {
                    total += own.score
                    inTitle++
                    ranges += title.range(own.word.from + own.offset, own.word.from + own.offset + own.length)
                }
                other != null -> total += otherScore
                else -> return null
            }
        }
        val coverage = inTitle.toDouble() / title.words.size.coerceAtLeast(1)
        return hit(total / query.words.size + COVERAGE * min(1.0, coverage), ranges.sortedBy { it.first })
    }

    private fun joined(query: Query): SearchHit? {
        if (query.joined.length < 2) return null
        val start = title.words.firstOrNull { title.joined.startsWith(query.joined, it.from) } ?: return null
        val leading = start.from == 0 || title.words.takeWhile { it !== start }.all { it.text in ARTICLES }
        val end = start.from + query.joined.length
        val whole = leading && end == title.joined.length
        if (!leading && title.words.any { it.text == query.joined }.not() && query.words.size == 1) return null
        return hit(1.0 + if (whole) WHOLE else if (leading) LEADING else COVERAGE, listOf(title.range(start.from, end)))
    }

    private fun hit(score: Double, matches: List<IntRange>) =
        SearchHit(entry, score + PRIOR.getValue(entry.kind) + 0.02 * ln(1.0 + (entry.count ?: 0)), matches)

    private class Found(val word: Word, val score: Double, val offset: Int, val length: Int)

    private fun List<Word>.best(query: String, typos: Boolean): Found? {
        var best: Found? = null
        for (word in this) {
            val found = compare(word, query, typos) ?: continue
            if (best == null || found.score > best.score) best = found
        }
        return best
    }

    private fun compare(word: Word, query: String, typos: Boolean): Found? {
        if (word.text.startsWith(query)) {
            return Found(word, if (word.text.length == query.length) 1.0 else 0.75 + 0.2 * query.length / word.text.length, 0, query.length)
        }
        if (query.length >= 3 || query.any { it >= FIRST_CJK }) {
            val at = word.text.indexOf(query)
            if (at > 0) return Found(word, 0.5, at, query.length)
        }
        if (!typos) return null
        val allowed = when {
            query.length < 4 -> return null
            query.length < 8 -> 1
            else -> 2
        }
        val lengths = setOf(word.text.length, min(word.text.length, query.length))
        val (length, distance) = lengths.map { it to distance(query, word.text.substring(0, it), allowed) }.minBy { it.second }
        if (distance > allowed) return null
        return Found(word, 0.55 - 0.12 * distance, 0, length)
    }

    private companion object {
        const val WHOLE = 1.0
        const val LEADING = 0.45
        const val COVERAGE = 0.15
        const val ELSEWHERE = 0.55
        const val FIRST_CJK = '\u2E80'
        val PRIOR = mapOf(
            SearchKind.ARTIST to 0.15, SearchKind.ALBUM to 0.1, SearchKind.PLAYLIST to 0.08, SearchKind.GENRE to 0.06, SearchKind.TRACK to 0.0,
        )
    }
}

private fun distance(a: String, b: String, limit: Int): Int {
    if (abs(a.length - b.length) > limit) return limit + 1
    var before = IntArray(b.length + 1)
    var previous = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val row = IntArray(b.length + 1)
        row[0] = i
        for (j in 1..b.length) {
            val same = a[i - 1] == b[j - 1]
            row[j] = minOf(previous[j] + 1, row[j - 1] + 1, previous[j - 1] + if (same) 0 else 1)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) row[j] = min(row[j], before[j - 2] + 1)
        }
        before = previous
        previous = row
    }
    return previous[b.length]
}
