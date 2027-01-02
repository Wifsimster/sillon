package ovh.battistella.sillon.ui.screens.search

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ovh.battistella.sillon.R
import ovh.battistella.sillon.data.search.SearchHit
import ovh.battistella.sillon.data.search.SearchKind
import ovh.battistella.sillon.data.search.opens
import ovh.battistella.sillon.data.sort.sortedBy
import ovh.battistella.sillon.ui.components.Artwork
import ovh.battistella.sillon.ui.components.TrackSortAction
import ovh.battistella.sillon.ui.kit.IconButton
import ovh.battistella.sillon.ui.kit.Input
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.Spinner
import ovh.battistella.sillon.ui.screens.library.TrackRow
import ovh.battistella.sillon.ui.screens.library.TrackUi
import ovh.battistella.sillon.ui.search.RecentSearches
import ovh.battistella.sillon.ui.search.SearchFilters
import ovh.battistella.sillon.ui.search.SearchResults
import ovh.battistella.sillon.ui.search.SearchWords

@Composable
fun SearchScreen(
    onArtist: (String) -> Unit,
    onAlbum: (String) -> Unit,
    onDownloadedAlbum: (String) -> Unit,
    contentPadding: PaddingValues,
    onArtists: () -> Unit,
    onAlbums: () -> Unit,
    onGenre: (String) -> Unit = {},
    onAllGenres: () -> Unit = {},
    onPlaylist: (String) -> Unit = {},
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val home by viewModel.home.collectAsStateWithLifecycle()
    val page by viewModel.page.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val online by viewModel.online.collectAsStateWithLifecycle()
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val order by viewModel.order.collectAsStateWithLifecycle()
    val keyboard = LocalSoftwareKeyboardController.current
    val words = searchWords()
    // The results scroll clear of the keyboard, which covers the bottom bar.
    val ime = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val bottom = maxOf(contentPadding.calculateBottomPadding(), ime)

    val lines = remember(page, filter, tracks, order) {
        val lines = page.lines(filter)
        if (filter != SearchKind.TRACK || order == null) {
            lines
        } else {
            val rank = tracks.values.toList().sortedBy(order).withIndex().associate { (i, track) -> track.key to i }
            lines.sortedBy { rank[it.opens?.entry?.key] ?: Int.MAX_VALUE }
        }
    }
    fun play(hit: SearchHit) {
        viewModel.remember()
        if (hit.entry.kind == SearchKind.ALBUM) {
            viewModel.playAlbum(hit.entry.key)
        } else {
            val shown = if (filter == SearchKind.TRACK) lines.mapNotNull { it.opens } else page.of(SearchKind.TRACK)
            viewModel.playTrack(hit.entry.key, shown.map { it.entry.key })
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Input(
            value = query,
            onValueChange = viewModel::onQueryChange,
            placeholder = stringResource(R.string.search_hint),
            icon = Lucide.Search,
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (page.searching) Spinner(Modifier.size(16.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(Lucide.X, contentDescription = stringResource(R.string.search_clear))
                        }
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
        if (page.query.isEmpty()) {
            SearchHome(
                home,
                // Without a connection the album page can't load: the downloaded copy opens instead.
                onAlbum = if (home.online) onAlbum else onDownloadedAlbum,
                onPlayAlbum = viewModel::playAlbum,
                contentPadding = PaddingValues(bottom = bottom),
                onArtists = onArtists,
                onAlbums = onAlbums,
                onGenre = onGenre,
                onAllGenres = onAllGenres,
                recentSearches = if (history.isEmpty()) {
                    null
                } else {
                    { RecentSearches(history, words, viewModel::onQueryChange, viewModel::forget, viewModel::forgetAll) }
                },
            )
            return@Column
        }
        SearchFilters(page, filter, words, viewModel::setFilter)
        SearchResults(
            page = page,
            filter = filter,
            lines = lines,
            words = words,
            onFilter = viewModel::setFilter,
            onOpen = { hit ->
                keyboard?.hide()
                val key = hit.entry.key
                when (hit.entry.kind) {
                    SearchKind.TRACK -> play(hit)
                    else -> {
                        viewModel.remember()
                        when (hit.entry.kind) {
                            SearchKind.ARTIST -> onArtist(key)
                            SearchKind.ALBUM -> if (online) onAlbum(key) else onDownloadedAlbum(key)
                            SearchKind.PLAYLIST -> onPlaylist(key)
                            else -> onGenre(key)
                        }
                    }
                }
            },
            onPlay = ::play,
            onRetry = viewModel::retry,
            art = { hit, modifier ->
                Artwork(viewModel.artworkUrl(hit.entry), modifier, cornerRadius = if (hit.entry.kind == SearchKind.ARTIST) 999.dp else 6.dp)
            },
            contentPadding = PaddingValues(bottom = bottom + 16.dp),
            playing = nowPlaying.currentKey,
            header = if (filter == SearchKind.TRACK && lines.size > 1) {
                {
                    Box(Modifier.fillMaxWidth().padding(end = 8.dp), contentAlignment = Alignment.CenterEnd) {
                        TrackSortAction(
                            order = order,
                            onOrder = viewModel::setOrder,
                            showPopularity = tracks.values.any { it.popularity != null },
                            showPlays = tracks.values.any { it.plays != null },
                        )
                    }
                }
            } else {
                null
            },
            row = if (filter == SearchKind.TRACK) {
                { hit ->
                    val track = tracks[hit.entry.key] ?: TrackUi(hit.entry.key, null, hit.entry.title, hit.entry.subtitle, null)
                    TrackRow(track, playing = nowPlaying.currentKey == track.key, onClick = { play(hit) })
                }
            } else {
                null
            },
        )
    }
}

@Composable
internal fun searchWords(): SearchWords {
    val resources = LocalContext.current.resources
    return remember(resources) {
        fun text(@StringRes id: Int) = resources.getString(id)
        SearchWords(
            all = text(R.string.search_all),
            top = text(R.string.search_top),
            showAll = text(R.string.search_show_all),
            none = { resources.getString(R.string.search_no_results, it) },
            noneHint = text(R.string.search_no_results_hint),
            partial = text(R.string.search_partial),
            retry = text(R.string.action_retry),
            play = text(R.string.search_play),
            recent = text(R.string.search_history),
            clearRecent = text(R.string.search_history_clear),
            forget = { resources.getString(R.string.search_history_forget, it) },
            many = { kind ->
                text(
                    when (kind) {
                        SearchKind.ARTIST -> R.string.library_artists
                        SearchKind.ALBUM -> R.string.library_albums
                        SearchKind.TRACK -> R.string.library_tracks
                        SearchKind.PLAYLIST -> R.string.library_playlists
                        SearchKind.GENRE -> R.string.search_genres
                    },
                )
            },
            about = { hit ->
                val kind = when (hit.entry.kind) {
                    SearchKind.ARTIST -> R.string.search_kind_artist
                    SearchKind.ALBUM -> R.string.search_kind_album
                    SearchKind.TRACK -> R.string.search_kind_track
                    SearchKind.PLAYLIST -> R.string.search_kind_playlist
                    SearchKind.GENRE -> R.string.search_kind_genre
                }
                val detail = when (hit.entry.kind) {
                    SearchKind.ARTIST, SearchKind.GENRE -> hit.entry.count?.let { pluralStringResource(R.plurals.search_genre_albums, it, it) }
                    SearchKind.PLAYLIST -> hit.entry.count?.let { pluralStringResource(R.plurals.album_tracks, it, it) }
                    SearchKind.ALBUM, SearchKind.TRACK -> hit.entry.subtitle
                }
                listOfNotNull(stringResource(kind), detail).joinToString(" · ")
            },
        )
    }
}
