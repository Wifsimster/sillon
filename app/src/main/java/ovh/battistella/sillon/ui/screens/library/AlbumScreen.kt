package ovh.battistella.sillon.ui.screens.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ovh.battistella.sillon.R
import ovh.battistella.sillon.data.rating.RatingBook
import ovh.battistella.sillon.data.rating.Stars
import ovh.battistella.sillon.data.sort.TrackOrder
import ovh.battistella.sillon.data.sort.sortedBy
import ovh.battistella.sillon.playback.Side
import ovh.battistella.sillon.ui.components.Artwork
import ovh.battistella.sillon.ui.components.ConfirmDialog
import ovh.battistella.sillon.ui.components.IconTooltip
import ovh.battistella.sillon.ui.components.Load
import ovh.battistella.sillon.ui.components.LoadContent
import ovh.battistella.sillon.ui.components.PopularityBars
import ovh.battistella.sillon.ui.components.RatingStars
import ovh.battistella.sillon.ui.components.ScrolledTitle
import ovh.battistella.sillon.ui.components.SleevedRecord
import ovh.battistella.sillon.ui.components.TrackListSkeleton
import ovh.battistella.sillon.ui.components.TrackSortAction
import ovh.battistella.sillon.ui.components.Wear
import ovh.battistella.sillon.ui.components.formatDuration
import ovh.battistella.sillon.ui.components.totalLength
import ovh.battistella.sillon.ui.kit.Button
import ovh.battistella.sillon.ui.kit.ButtonVariant
import ovh.battistella.sillon.ui.kit.IconButton
import ovh.battistella.sillon.ui.kit.Item
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.ProgressRing
import ovh.battistella.sillon.ui.kit.Toggle
import ovh.battistella.sillon.ui.screens.player.rememberReducedMotion
import ovh.battistella.sillon.ui.screens.playlist.PlaylistPicker
import ovh.battistella.sillon.ui.screens.queue.QueueMenuAction
import ovh.battistella.sillon.ui.screens.queue.QueuePlace
import ovh.battistella.sillon.ui.screens.queue.TrackQueueMenu
import ovh.battistella.sillon.ui.screens.queue.rememberQueueTracks
import ovh.battistella.sillon.ui.share.ShareCardSheet
import ovh.battistella.sillon.ui.share.ShareSource

@Composable
fun AlbumScreen(
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    onArtist: ((String) -> Unit)? = null,
    viewModel: AlbumViewModel = hiltViewModel(),
) {
    val wear by viewModel.wear.collectAsStateWithLifecycle()
    val listenBySide by viewModel.listenBySide.collectAsStateWithLifecycle()
    var shareSource by remember { mutableStateOf<ShareSource?>(null) }
    TrackCollectionRoute(
        viewModel,
        onBack,
        contentPadding,
        wear,
        listenBySide,
        viewModel::setListenBySide,
        onShareCard = { album -> shareSource = album.shareSource(viewModel.key) },
        record = true,
        onArtist = onArtist,
    )
    shareSource?.let { ShareCardSheet(it, onDismiss = { shareSource = null }) }
}

fun AlbumUi.shareSource(key: String?) = ShareSource(
    kind = ShareSource.Kind.ALBUM,
    key = key,
    title = title,
    artist = artist,
    year = year?.toString(),
    artworkUri = artworkUrl,
)

@Composable
fun ShareCardAction(onClick: () -> Unit) {
    val label = stringResource(R.string.share_card)
    IconTooltip(label) {
        IconButton(onClick = onClick) {
            Icon(Lucide.Share2, contentDescription = label)
        }
    }
}

@Composable
fun TrackCollectionRoute(
    viewModel: TrackCollectionViewModel,
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    wear: Wear? = null,
    listenBySide: Boolean = false,
    onListenBySideChange: ((Boolean) -> Unit)? = null,
    onShareCard: ((AlbumUi) -> Unit)? = null,
    record: Boolean = false,
    onRemoveTrack: ((String) -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onArtist: ((String) -> Unit)? = null,
) {
    var adding by remember { mutableStateOf<List<String>?>(null) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val download by viewModel.downloadStatus.collectAsStateWithLifecycle()
    val queueTracks = rememberQueueTracks()
    val ratings by viewModel.ratings.collectAsStateWithLifecycle()
    val skipOneStar by viewModel.skipOneStar.collectAsStateWithLifecycle()
    val order by viewModel.order.collectAsStateWithLifecycle()
    TrackCollectionScreen(
        state = state,
        nowPlayingKey = nowPlaying.currentKey,
        ratings = ratings.book,
        skipOneStar = skipOneStar,
        onBack = onBack,
        onRetry = viewModel::load,
        onPlay = viewModel::play,
        onShuffle = viewModel::shuffle,
        contentPadding = contentPadding,
        wear = wear,
        listenBySide = listenBySide,
        onListenBySideChange = onListenBySideChange,
        record = record,
        playing = nowPlaying.isPlaying,
        actions = {
            val ready = state as? Load.Ready
            if (ready != null && onShareCard != null) {
                ShareCardAction { onShareCard(ready.value) }
            }
            if (state is Load.Ready) {
                DownloadAction(download, onDownload = viewModel::download, onRemove = viewModel::removeDownload)
                QueueMenuAction(
                    onQueue = { place -> queueTracks(place) { viewModel.queueable(null) } },
                    onAddToPlaylist = { adding = ready?.value?.tracks.orEmpty().map { it.key } }.takeIf { ready?.value?.tracks.orEmpty().isNotEmpty() },
                    onDeletePlaylist = onDelete,
                )
            }
        },
        onPlayAgain = viewModel::play,
        onQueueTrack = { key, place -> queueTracks(place) { viewModel.queueable(key) } },
        order = order,
        onOrder = viewModel::setOrder,
        onAddToPlaylist = { adding = listOf(it) },
        onRemoveTrack = onRemoveTrack,
        onArtist = onArtist,
    )
    adding?.let { PlaylistPicker(it, onDismiss = { adding = null }) }
}

@Composable
fun DownloadAction(status: DownloadStatus, onDownload: () -> Unit, onRemove: () -> Unit) {
    when {
        status.isDownloading -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            ProgressRing(if (status.total > 0) status.done.toFloat() / status.total else 0f, Modifier.size(20.dp))
        }
        status.isComplete -> {
            val label = stringResource(R.string.download_remove)
            var asking by remember { mutableStateOf(false) }
            if (asking) RemoveDownloadDialog(onDismiss = { asking = false }, onRemove = onRemove)
            IconTooltip(label) {
                IconButton(onClick = { asking = true }) {
                    Icon(Lucide.CircleCheck, contentDescription = label)
                }
            }
        }
        else -> {
            val label = stringResource(R.string.download)
            IconTooltip(label) {
                IconButton(onClick = onDownload) {
                    Icon(Lucide.Download, contentDescription = label)
                }
            }
        }
    }
}

@Composable
fun RemoveDownloadDialog(onDismiss: () -> Unit, onRemove: () -> Unit) = ConfirmDialog(
    title = stringResource(R.string.download_remove_title),
    body = stringResource(R.string.download_remove_body),
    confirm = stringResource(R.string.download_remove_confirm),
    onDismiss = onDismiss,
    onConfirm = onRemove,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackCollectionScreen(
    state: Load<AlbumUi>,
    nowPlayingKey: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlay: (String?) -> Unit,
    onShuffle: () -> Unit,
    contentPadding: PaddingValues,
    wear: Wear? = null,
    listenBySide: Boolean = false,
    onListenBySideChange: ((Boolean) -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    ratings: RatingBook = RatingBook(),
    skipOneStar: Boolean = false,
    onQueueTrack: ((String, QueuePlace) -> Unit)? = null,
    record: Boolean = false,
    playing: Boolean = false,
    order: TrackOrder? = null,
    onOrder: ((TrackOrder?) -> Unit)? = null,
    onPlayAgain: ((String, Int) -> Unit)? = null,
    onAddToPlaylist: ((String) -> Unit)? = null,
    onRemoveTrack: ((String) -> Unit)? = null,
    onArtist: ((String) -> Unit)? = null,
) {
    val list = rememberLazyListState()
    val pastHeader by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { ScrolledTitle((state as? Load.Ready)?.value?.title.orEmpty(), shown = pastHeader) },
                actions = {
                    val tracks = (state as? Load.Ready)?.value?.tracks.orEmpty()
                    if (onOrder != null && tracks.size > 1) {
                        TrackSortAction(
                            order = order,
                            onOrder = onOrder,
                            showPopularity = tracks.any { it.popularity != null },
                            showPlays = tracks.any { it.plays != null },
                        )
                    }
                    actions()
                },
                navigationIcon = {
                    val back = stringResource(R.string.action_back)
                    IconTooltip(back) {
                        IconButton(onClick = onBack) {
                            Icon(Lucide.ArrowLeft, back)
                        }
                    }
                },
            )
        },
    ) { padding ->
        LoadContent(state, onRetry = onRetry, modifier = Modifier.padding(padding), loading = { TrackListSkeleton(it) }) { album ->
            LazyColumn(
                state = list,
                modifier = Modifier.padding(top = padding.calculateTopPadding()),
                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp),
            ) {
                // Sides follow the album's own order, so they step aside while the list is sorted.
                val sideToggle = onListenBySideChange?.takeIf { album.sides.isNotEmpty() && order == null }
                item {
                    val spinning = record && playing && album.tracks.any { it.key == nowPlayingKey }
                    AlbumHeader(album, wear, record, spinning, onArtist, onPlay = { onPlay(null) }, onShuffle = onShuffle) {
                        if (sideToggle != null) ListenBySideChip(listenBySide, sideToggle)
                    }
                }
                val sideStarts = if (listenBySide && sideToggle != null) {
                    album.sides.associateBy { it.keys.first() }
                } else {
                    emptyMap()
                }
                val shown = album.tracks
                    .map { it.copy(stars = ratings.ratingOf(it.key, it.stars?.times(2f))?.div(2f)) }
                    .sortedBy(order)
                val times = HashMap<String, Int>()
                shown.forEach { track ->
                    val earlier = times[track.key] ?: 0
                    times[track.key] = earlier + 1
                    sideStarts[track.key]?.takeIf { earlier == 0 }?.let { side ->
                        item(key = "side-${side.label}") { SideHeader(side) }
                    }
                    item(key = if (earlier == 0) track.key else "${track.key} $earlier") {
                        val rating = track.stars?.times(2f)
                        val oneStar = Stars.isOneStar(rating)
                        val row: @Composable (openMenu: (() -> Unit)?) -> Unit = { openMenu ->
                            TrackRow(
                                track,
                                playing = nowPlayingKey == track.key,
                                onClick = {
                                    if (earlier == 0 || onPlayAgain == null) onPlay(track.key) else onPlayAgain(track.key, earlier)
                                },
                                muted = oneStar,
                                skipped = oneStar && skipOneStar,
                                onLongClick = openMenu,
                                onMenu = openMenu,
                            )
                        }
                        if (onQueueTrack != null) {
                            TrackQueueMenu(
                                onQueue = { onQueueTrack(track.key, it) },
                                onAddToPlaylist = onAddToPlaylist?.let { add -> { add(track.key) } },
                                onRemoveFromPlaylist = onRemoveTrack?.let { remove -> track.entryId?.let { entry -> { remove(entry) } } },
                            ) { openMenu -> row(openMenu) }
                        } else {
                            row(null)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TrackRow(
    track: TrackUi,
    playing: Boolean,
    onClick: () -> Unit,
    muted: Boolean = false,
    skipped: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    /** Shows the track's menu button; the long press stays as the shorter way. */
    onMenu: (() -> Unit)? = null,
) {
    val skippedLabel = stringResource(R.string.track_skipped)
    val queueOptions = stringResource(R.string.queue_track_options)
    val accent = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    val artist = track.artist
    val stars = track.stars
    val popularity = track.popularity
    Item(
        media = {
            if (playing) {
                Box(Modifier.widthIn(min = 24.dp), contentAlignment = Alignment.CenterEnd) {
                    Icon(Lucide.AudioLines, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                }
            } else {
                Text(track.number?.toString().orEmpty(), textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 24.dp))
            }
        },
        title = {
            Text(track.title, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        description = if (artist != null || stars != null) {
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (stars != null) {
                        RatingStars(stars, Modifier.padding(end = 6.dp))
                    }
                    if (artist != null) Text(artist, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            null
        },
        actions = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                track.plays?.takeIf { it > 0 }?.let { PlayCount(it, Modifier.padding(end = 12.dp)) }
                if (popularity != null) PopularityBars(popularity, Modifier.padding(end = 12.dp))
                track.durationMs?.let { Text(formatDuration(it), style = MaterialTheme.typography.bodySmall) }
                if (onMenu != null) {
                    IconButton(onClick = onMenu) {
                        Icon(
                            Lucide.EllipsisVertical,
                            contentDescription = stringResource(R.string.queue_track_options_of, track.title),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        },
        endPadding = if (onMenu != null) 4.dp else 16.dp,
        // A 1-star track stays in the list, greyed, and still plays when touched.
        modifier = Modifier
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = onLongClick?.let { queueOptions },
            )
            .then(if (muted && !playing) Modifier.alpha(MUTED_ALPHA) else Modifier)
            .then(if (skipped) Modifier.semantics { stateDescription = skippedLabel } else Modifier),
    )
}

private const val MUTED_ALPHA = 0.45f

/** How many times the track was played, as a small headphones badge. */
@Composable
private fun PlayCount(plays: Int, modifier: Modifier = Modifier) {
    val label = pluralStringResource(R.plurals.track_plays, plays, plays)
    Row(modifier.semantics(mergeDescendants = true) { contentDescription = label }, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Lucide.Headphones,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(12.dp).padding(end = 2.dp),
        )
        Text(plays.toString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ListenBySideChip(selected: Boolean, onChange: (Boolean) -> Unit) {
    Toggle(selected, onChange, stringResource(R.string.settings_sides), icon = Lucide.Disc3)
}

@Composable
private fun SideHeader(side: Side) {
    Text(
        stringResource(R.string.side_header, side.label, formatDuration(side.durationMs)),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

@Composable
private fun AlbumHeader(
    album: AlbumUi,
    wear: Wear?,
    record: Boolean,
    spinning: Boolean,
    onArtist: ((String) -> Unit)?,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    extra: @Composable () -> Unit = {},
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (record) {
            SleevedRecord(album.artworkUrl, playing = spinning, reducedMotion = rememberReducedMotion(), wear = wear)
        } else {
            Artwork(album.artworkUrl, Modifier.size(240.dp), cornerRadius = 12.dp, wear = wear)
        }
        Text(album.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        album.artist?.takeIf { it.isNotBlank() }?.let { artist ->
            val open = album.artistKey?.let { key -> onArtist?.let { { it(key) } } }
            Text(
                artist,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .then(
                        if (open != null) {
                            Modifier.clickable(onClickLabel = stringResource(R.string.genre_open_artist), role = Role.Button, onClick = open)
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        Text(
            listOfNotNull(
                album.year?.toString(),
                pluralStringResource(R.plurals.album_tracks, album.tracks.size, album.tracks.size),
                totalLength(album.tracks.sumOf { it.durationMs ?: 0L }),
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onPlay) {
                Icon(Lucide.Play, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.album_play))
            }
            Button(onClick = onShuffle, variant = ButtonVariant.OUTLINE) {
                Icon(Lucide.Shuffle, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.album_shuffle))
            }
        }
        extra()
    }
}
