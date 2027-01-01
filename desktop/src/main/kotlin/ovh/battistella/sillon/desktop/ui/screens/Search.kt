package ovh.battistella.sillon.desktop.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import ovh.battistella.sillon.data.search.SearchHit
import ovh.battistella.sillon.data.search.SearchKind
import ovh.battistella.sillon.data.search.opens
import ovh.battistella.sillon.data.sort.decodeTrackOrder
import ovh.battistella.sillon.data.sort.sortedBy
import ovh.battistella.sillon.desktop.i18n.LocalStrings
import ovh.battistella.sillon.desktop.ui.AppState
import ovh.battistella.sillon.desktop.ui.Screen
import ovh.battistella.sillon.desktop.ui.StackEntry
import ovh.battistella.sillon.desktop.ui.components.ConfirmDialog
import ovh.battistella.sillon.desktop.ui.components.Cover
import ovh.battistella.sillon.desktop.ui.components.Message
import ovh.battistella.sillon.desktop.ui.components.NoticeDialog
import ovh.battistella.sillon.desktop.ui.components.Tile
import ovh.battistella.sillon.desktop.ui.components.TileUi
import ovh.battistella.sillon.desktop.ui.components.TrackListHeader
import ovh.battistella.sillon.desktop.ui.components.TrackRow
import ovh.battistella.sillon.desktop.ui.components.TrackUi
import ovh.battistella.sillon.desktop.ui.components.Wear
import ovh.battistella.sillon.ui.kit.IconButton
import ovh.battistella.sillon.ui.kit.Input
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.Spinner
import ovh.battistella.sillon.ui.search.RecentSearches
import ovh.battistella.sillon.ui.search.SearchFilters
import ovh.battistella.sillon.ui.search.SearchResults
import ovh.battistella.sillon.ui.search.SearchWords

@Composable
fun SearchScreen(app: AppState, entry: StackEntry) {
    val strings = LocalStrings.current
    val model = entry.model("search") { scope -> SearchModel(app.graph, scope) }
    val query by model.query.collectAsState()
    val page by model.page.collectAsState()
    val filter by model.filter.collectAsState()
    val tracks by model.tracks.collectAsState()
    val history by model.history.collectAsState(emptyList())
    val recent by model.recent.collectAsState()
    val shelves by model.shelves.collectAsState()
    val startingShelf by model.startingShelf.collectAsState()
    val wear by app.graph.sleeveWear.levels.collectAsState(emptyMap())
    val now by app.graph.playback.state.collectAsState()
    val ratings by app.graph.playback.ratings.collectAsState()
    val trackOrder by remember { app.graph.settings.trackSort(SEARCH_SORT).map(::decodeTrackOrder) }.collectAsState(null)
    val saving = rememberCoroutineScope()
    val deleteFailure by model.deleteFailure.collectAsState()
    var trackToDelete by remember { mutableStateOf<TrackUi?>(null) }
    trackToDelete?.let { track ->
        ConfirmDialog(
            title = strings.trackDeleteTitle,
            text = strings.trackDeleteBody(track.title),
            confirm = strings.delete,
            onConfirm = {
                trackToDelete = null
                model.deleteTrack(track.key)
            },
            onDismiss = { trackToDelete = null },
        )
    }
    deleteFailure?.let { failure ->
        NoticeDialog(
            title = strings.deleteFailedTitle,
            text = if (failure.refused) strings.deleteRefused else strings.errorGeneric(failure.message),
            onDismiss = model::dismissDeleteFailure,
        )
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    DisposableEffect(Unit) { onDispose { app.typing = false } }
    val rated = remember(tracks, ratings) { tracks.mapValues { (key, track) -> track.copy(stars = ratings.book.starsOf(key, track.rating)) } }
    val lines = remember(page, filter, rated, trackOrder) {
        val lines = page.lines(filter)
        if (filter != SearchKind.TRACK || trackOrder == null) {
            lines
        } else {
            val rank = rated.values.toList().sortedBy(trackOrder).withIndex().associate { (i, track) -> track.key to i }
            lines.sortedBy { rank[it.opens?.entry?.key] ?: Int.MAX_VALUE }
        }
    }
    val hits = remember(lines) { lines.mapNotNull { it.opens } }
    var cursor by remember(page.query, filter) { mutableStateOf<Int?>(null) }
    val selected = cursor?.let(hits::getOrNull)
    val words = searchWords()
    fun open(hit: SearchHit) {
        model.remember()
        val key = hit.entry.key
        when (hit.entry.kind) {
            SearchKind.ARTIST -> app.open(Screen.Artist(key))
            SearchKind.ALBUM -> app.open(Screen.Album(key))
            SearchKind.PLAYLIST -> app.open(Screen.Playlist(key))
            SearchKind.GENRE -> app.open(Screen.Genre(key))
            SearchKind.TRACK -> model.play(key)
        }
    }
    Column(Modifier.fillMaxSize()) {
        Input(
            value = query,
            onValueChange = model::setQuery,
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp)
                .focusRequester(focus)
                .onFocusChanged { app.typing = it.isFocused }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || hits.isEmpty()) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionDown -> cursor = ((cursor ?: -1) + 1).coerceAtMost(hits.lastIndex)
                        Key.DirectionUp -> cursor = cursor?.minus(1)?.takeIf { it >= 0 }
                        Key.Enter, Key.NumPadEnter -> open(selected ?: hits.first())
                        else -> return@onPreviewKeyEvent false
                    }
                    true
                },
            placeholder = strings.searchHint,
            icon = Lucide.Search,
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (page.searching) Spinner(Modifier.size(14.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { model.setQuery("") }) { Icon(Lucide.X, strings.searchClear) }
                    } else {
                        Shortcut("Ctrl K", Modifier.padding(end = 8.dp))
                    }
                }
            },
        )
        if (page.query.isEmpty()) {
            if (recent.isEmpty() && shelves.isEmpty() && history.isEmpty()) {
                Message(strings.searchStart)
            } else {
                LazyColumn(contentPadding = PaddingValues(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (history.isNotEmpty()) {
                        item(key = "history") { RecentSearches(history, words, model::setQuery, model::forget, model::forgetAll) }
                    }
                    if (recent.isNotEmpty()) {
                        item(key = "recent") { TileRow(strings.searchRecent, recent, round = false, wear = wear) { app.open(Screen.Album(it.key)) } }
                    }
                    items(shelves, key = { it.shelf.id }) { row ->
                        TileRow(
                            title = strings.shelfTitle(row.shelf.kind, row.shelf.label),
                            tiles = row.tiles,
                            round = false,
                            wear = wear,
                            onShuffle = { model.playShelf(row.shelf) },
                            shuffling = startingShelf == row.shelf.id,
                        ) { app.open(Screen.Album(it.key)) }
                    }
                }
            }
            return@Column
        }
        SearchFilters(page, filter, words, model::setFilter, Modifier.padding(top = 12.dp, bottom = 4.dp))
        val showPopularity = rated.values.any { it.popularity != null }
        val showPlays = rated.values.any { it.plays != null }
        SearchResults(
            page = page,
            filter = filter,
            lines = lines,
            words = words,
            onFilter = model::setFilter,
            onOpen = ::open,
            onPlay = { hit ->
                model.remember()
                if (hit.entry.kind == SearchKind.ALBUM) model.playAlbum(hit.entry.key) else model.play(hit.entry.key)
            },
            onRetry = model::retry,
            art = { hit, modifier -> Cover(model.artworkUrl(hit.entry.thumb), modifier, if (hit.entry.kind == SearchKind.ARTIST) CircleShape else MaterialTheme.shapes.small) },
            contentPadding = PaddingValues(bottom = 16.dp),
            selected = selected,
            playing = now.current?.ratingKey,
            header = if (filter == SearchKind.TRACK && lines.isNotEmpty()) {
                {
                    TrackListHeader(
                        order = trackOrder,
                        onOrder = { next -> saving.launch { app.graph.settings.setTrackSort(SEARCH_SORT, next?.encode()) } },
                        showPopularity = showPopularity,
                        showPlays = showPlays,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            } else {
                null
            },
            row = { hit ->
                rated[hit.entry.key]?.let { track ->
                    TrackRow(
                        track = track,
                        playing = now.current?.ratingKey == track.key,
                        skipped = false,
                        onPlay = { open(hit) },
                        onPlayNext = { model.playNext(track.key) },
                        onAddToQueue = { model.addToQueue(track.key) },
                        modifier = Modifier.padding(horizontal = 16.dp),
                        showPopularity = showPopularity,
                        showPlays = showPlays,
                        onDelete = { trackToDelete = track },
                    )
                }
            },
        )
    }
}

@Composable
private fun searchWords(): SearchWords {
    val strings = LocalStrings.current
    return remember(strings) {
        SearchWords(
            all = strings.searchAll,
            top = strings.searchTop,
            showAll = strings.searchShowAll,
            none = strings::searchNoResults,
            noneHint = strings.searchNoResultsHint,
            partial = strings.searchPartial,
            retry = strings.retry,
            play = strings.play,
            recent = strings.searchHistory,
            clearRecent = strings.searchHistoryClear,
            forget = strings::searchHistoryForget,
            many = { kind ->
                when (kind) {
                    SearchKind.ARTIST -> strings.artists
                    SearchKind.ALBUM -> strings.albums
                    SearchKind.TRACK -> strings.tracks
                    SearchKind.PLAYLIST -> strings.playlists
                    SearchKind.GENRE -> strings.genres
                }
            },
            about = { hit ->
                val count = hit.entry.count
                val detail = when (hit.entry.kind) {
                    SearchKind.ARTIST, SearchKind.GENRE -> count?.let(strings::albumCount)
                    SearchKind.PLAYLIST -> count?.let(strings::trackCount)
                    SearchKind.ALBUM, SearchKind.TRACK -> hit.entry.subtitle
                }
                listOfNotNull(strings.searchKind(hit.entry.kind), detail).joinToString(" · ")
            },
        )
    }
}

@Composable
internal fun Shortcut(keys: String, modifier: Modifier = Modifier) {
    Text(
        keys,
        modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.extraSmall).padding(horizontal = 6.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun TileRow(
    title: String,
    tiles: List<TileUi>,
    round: Boolean,
    wear: Map<String, Int> = emptyMap(),
    onShuffle: (() -> Unit)? = null,
    shuffling: Boolean = false,
    onClick: (TileUi) -> Unit,
) {
    val strings = LocalStrings.current
    Column {
        Row(Modifier.padding(start = 24.dp, end = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (onShuffle != null) {
                IconButton(onClick = onShuffle, enabled = !shuffling) {
                    if (shuffling) {
                        Spinner(Modifier.size(20.dp))
                    } else {
                        Icon(Lucide.Shuffle, strings.shuffle)
                    }
                }
            }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tiles, key = { it.key }) { tile -> Tile(tile, round, Modifier.width(160.dp), wear = Wear.of(wear, tile.key)) { onClick(tile) } }
        }
    }
}

/** Saved sort shared by every search's track results. */
private const val SEARCH_SORT = "search"
