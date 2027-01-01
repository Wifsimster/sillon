package ovh.battistella.sillon.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ovh.battistella.sillon.data.search.SearchHit
import ovh.battistella.sillon.data.search.SearchKind
import ovh.battistella.sillon.data.search.SearchLine
import ovh.battistella.sillon.data.search.SearchPage
import ovh.battistella.sillon.data.search.opens
import ovh.battistella.sillon.ui.kit.Alert
import ovh.battistella.sillon.ui.kit.Button
import ovh.battistella.sillon.ui.kit.ButtonVariant
import ovh.battistella.sillon.ui.kit.Card
import ovh.battistella.sillon.ui.kit.Chip
import ovh.battistella.sillon.ui.kit.GroupLabel
import ovh.battistella.sillon.ui.kit.IconButton
import ovh.battistella.sillon.ui.kit.Item
import ovh.battistella.sillon.ui.kit.LocalCompact
import ovh.battistella.sillon.ui.kit.Lucide

class SearchWords(
    val all: String,
    val top: String,
    val showAll: String,
    val none: (query: String) -> String,
    val noneHint: String,
    val partial: String,
    val retry: String,
    val play: String,
    val recent: String,
    val clearRecent: String,
    val forget: (query: String) -> String,
    val many: (SearchKind) -> String,
    val about: @Composable (SearchHit) -> String,
)

@Composable
fun SearchFilters(page: SearchPage, filter: SearchKind?, words: SearchWords, onFilter: (SearchKind?) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = pageEdge()).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Chip(filter == null, words.all, { onFilter(null) })
        SearchKind.entries.filter { it == filter || it in page.kinds }.forEach { kind ->
            Chip(filter == kind, words.many(kind), { onFilter(kind) }, count = page.of(kind).size)
        }
    }
}

@Composable
fun SearchResults(
    page: SearchPage,
    filter: SearchKind?,
    words: SearchWords,
    onFilter: (SearchKind?) -> Unit,
    onOpen: (SearchHit) -> Unit,
    onPlay: (SearchHit) -> Unit,
    onRetry: () -> Unit,
    art: @Composable (SearchHit, Modifier) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    state: LazyListState = rememberLazyListState(),
    selected: SearchHit? = null,
    playing: String? = null,
    header: (@Composable () -> Unit)? = null,
    lines: List<SearchLine> = page.lines(filter),
    row: (@Composable (SearchHit) -> Unit)? = null,
) {
    if (lines.isEmpty() && !page.searching && page.failure == null) {
        Nothing(words.none(page.query), words.noneHint, modifier)
        return
    }
    val edge = pageEdge()
    val offset = (if (page.failure != null) 1 else 0) + (if (header != null) 1 else 0)
    LaunchedEffect(selected) {
        val at = lines.indexOfFirst { selected != null && it.opens == selected }
        if (at >= 0 && state.layoutInfo.visibleItemsInfo.none { it.index == at + offset }) state.animateScrollToItem(at + offset)
    }
    LazyColumn(modifier.fillMaxSize(), state, contentPadding) {
        if (page.failure != null) {
            item(key = "failure") {
                Alert(words.partial, Modifier.padding(horizontal = edge, vertical = 8.dp), Lucide.CloudOff) {
                    Button(onRetry, variant = ButtonVariant.GHOST) { Text(words.retry) }
                }
            }
        }
        if (header != null) item(key = "header") { header() }
        items(lines, key = { lineKey(it) }, contentType = { it::class }) { line ->
            when (line) {
                is SearchLine.Top -> TopHit(line.hit, words, selected == line.hit, onOpen, onPlay, art, Modifier.padding(start = edge, end = edge, top = 16.dp))
                is SearchLine.Title -> Row(
                    Modifier.fillMaxWidth().padding(start = edge, end = edge - 8.dp, top = 20.dp).height(if (LocalCompact.current) 36.dp else 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GroupLabel(words.many(line.kind), Modifier.weight(1f))
                    if (line.more) Button({ onFilter(line.kind) }, variant = ButtonVariant.GHOST) { Text(words.showAll) }
                }
                is SearchLine.Hit -> if (row != null && line.hit.entry.kind == SearchKind.TRACK) {
                    Box(Modifier.fillMaxWidth().background(if (selected == line.hit) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)) { row(line.hit) }
                } else {
                    HitRow(line.hit, words, selected == line.hit, playing == line.hit.entry.key, { onOpen(line.hit) }, art)
                }
            }
        }
    }
}

private fun lineKey(line: SearchLine): String = when (line) {
    is SearchLine.Top -> "top"
    is SearchLine.Title -> "title-${line.kind}"
    is SearchLine.Hit -> "${line.hit.entry.kind}-${line.hit.entry.key}"
}

@Composable
private fun TopHit(
    hit: SearchHit,
    words: SearchWords,
    selected: Boolean,
    onOpen: (SearchHit) -> Unit,
    onPlay: (SearchHit) -> Unit,
    art: @Composable (SearchHit, Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GroupLabel(words.top)
        Card(
            Modifier.fillMaxWidth(),
            onClick = { onOpen(hit) },
            color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Picture(hit, art, Modifier.size(76.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(marked(hit), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        words.about(hit),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (hit.entry.kind == SearchKind.ALBUM || hit.entry.kind == SearchKind.TRACK) {
                    IconButton({ onPlay(hit) }, variant = ButtonVariant.DEFAULT) { Icon(Lucide.Play, words.play) }
                }
            }
        }
    }
}

@Composable
private fun HitRow(hit: SearchHit, words: SearchWords, selected: Boolean, playing: Boolean, onOpen: () -> Unit, art: @Composable (SearchHit, Modifier) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val inset = pageEdge() - 16.dp
    Item(
        title = { Text(marked(hit), color = if (playing) colors.primary else Color.Unspecified, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        description = { Text(words.about(hit), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        media = { Picture(hit, art, Modifier.size(44.dp)) },
        actions = when {
            playing -> ({ Icon(Lucide.AudioLines, null, Modifier.size(18.dp), tint = colors.primary) })
            hit.entry.kind == SearchKind.TRACK -> null
            else -> ({ Icon(Lucide.ChevronRight, null, Modifier.size(16.dp)) })
        },
        modifier = Modifier.padding(horizontal = inset)
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) colors.surfaceContainerHigh else Color.Transparent)
            .clickable(onClick = onOpen),
    )
}

@Composable
private fun Picture(hit: SearchHit, art: @Composable (SearchHit, Modifier) -> Unit, modifier: Modifier) {
    if (hit.entry.kind != SearchKind.GENRE) {
        art(hit, modifier)
        return
    }
    Box(modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        Icon(Lucide.Tags, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun marked(hit: SearchHit): AnnotatedString {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val title = hit.entry.title
    return buildAnnotatedString {
        append(title)
        if (hit.matches.isEmpty()) return@buildAnnotatedString
        addStyle(SpanStyle(color = quiet), 0, title.length)
        hit.matches.forEach {
            addStyle(SpanStyle(color = ink, fontWeight = FontWeight.SemiBold), it.first, it.last + 1)
        }
    }
}

@Composable
private fun Nothing(text: String, hint: String, modifier: Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Lucide.SearchX, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Text(text, Modifier.widthIn(max = 420.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(hint, Modifier.widthIn(max = 420.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
fun RecentSearches(queries: List<String>, words: SearchWords, onSearch: (String) -> Unit, onForget: (String) -> Unit, onClear: () -> Unit, modifier: Modifier = Modifier) {
    if (queries.isEmpty()) return
    val edge = pageEdge()
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = edge, end = edge - 8.dp), verticalAlignment = Alignment.CenterVertically) {
            GroupLabel(words.recent, Modifier.weight(1f))
            Button(onClear, variant = ButtonVariant.GHOST) { Text(words.clearRecent) }
        }
        queries.forEach { query -> Recent(query, words.forget(query), Lucide.History, { onSearch(query) }, { onForget(query) }) }
    }
}

@Composable
private fun Recent(query: String, forget: String, icon: ImageVector, onSearch: () -> Unit, onForget: () -> Unit) {
    val edge = pageEdge()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = edge - 8.dp).clip(MaterialTheme.shapes.small).clickable(onClick = onSearch).padding(start = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(query, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        IconButton(onForget) { Icon(Lucide.X, forget, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun pageEdge() = if (LocalCompact.current) 24.dp else 16.dp
