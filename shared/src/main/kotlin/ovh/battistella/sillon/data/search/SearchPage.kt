package ovh.battistella.sillon.data.search

data class SearchPage(
    val query: String = "",
    val hits: List<SearchHit> = emptyList(),
    val searching: Boolean = false,
    val failure: String? = null,
) {
    val isEmpty: Boolean get() = hits.isEmpty()

    fun of(kind: SearchKind): List<SearchHit> = hits.filter { it.entry.kind == kind }

    val kinds: List<SearchKind> get() = SearchKind.entries.filter { kind -> hits.any { it.entry.kind == kind } }

    fun lines(filter: SearchKind?): List<SearchLine> = if (filter != null) {
        of(filter).map { SearchLine.Hit(it) }
    } else {
        buildList {
            val top = hits.firstOrNull() ?: return@buildList
            add(SearchLine.Top(top))
            SearchKind.entries.forEach { kind ->
                val found = of(kind).filter { it != top }
                if (found.isEmpty()) return@forEach
                add(SearchLine.Title(kind, found.size, more = found.size > SHORT))
                found.take(SHORT).mapTo(this) { SearchLine.Hit(it) }
            }
        }
    }

    companion object {
        const val SHORT = 4
    }
}

sealed interface SearchLine {
    data class Top(val hit: SearchHit) : SearchLine
    data class Title(val kind: SearchKind, val count: Int, val more: Boolean) : SearchLine
    data class Hit(val hit: SearchHit) : SearchLine
}

val SearchLine.opens: SearchHit?
    get() = when (this) {
        is SearchLine.Top -> hit
        is SearchLine.Hit -> hit
        is SearchLine.Title -> null
    }
