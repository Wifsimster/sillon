package ovh.battistella.sillon.ui.screens.listen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ovh.battistella.sillon.R
import ovh.battistella.sillon.data.repository.NeverPlayedMode
import ovh.battistella.sillon.data.repository.neverPlayedPercent
import ovh.battistella.sillon.ui.screens.library.LibraryMenu
import ovh.battistella.sillon.ui.screens.library.NeverPlayedNotice
import ovh.battistella.sillon.ui.screens.library.NeverPlayedViewModel
import ovh.battistella.sillon.ui.screens.mystery.MysteryCard
import ovh.battistella.sillon.ui.screens.mystery.MysteryViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListenScreen(
    onFiveStarsList: () -> Unit,
    contentPadding: PaddingValues,
    viewModel: ListenViewModel = hiltViewModel(),
    neverPlayed: NeverPlayedViewModel = hiltViewModel(),
    mystery: MysteryViewModel = hiltViewModel(),
    radios: ListenRadiosViewModel = hiltViewModel(),
) {
    val online by viewModel.online.collectAsStateWithLifecycle()
    val offline by viewModel.offline.collectAsStateWithLifecycle()
    val isJellyfin by viewModel.isJellyfin.collectAsStateWithLifecycle()
    val starting by viewModel.starting.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val plays by neverPlayed.plays.collectAsStateWithLifecycle()
    val neverStarting by neverPlayed.starting.collectAsStateWithLifecycle()
    val neverNotice by neverPlayed.notice.collectAsStateWithLifecycle()
    val stations by radios.stations.collectAsStateWithLifecycle()
    val radioStarting by radios.starting.collectAsStateWithLifecycle()
    val shuffleState = ListenTiles.state(ListenTile.SHUFFLE, online, offline)
    val fiveStarsState = ListenTiles.state(ListenTile.FIVE_STARS, online, offline)
    val neverPlayedState = ListenTiles.state(ListenTile.NEVER_PLAYED, online, offline)
    val mysteryState = ListenTiles.state(ListenTile.MYSTERY, online, offline)
    val popularState = ListenTiles.state(ListenTile.POPULAR, online, offline)
    val mostPlayedState = ListenTiles.state(ListenTile.MOST_PLAYED, online, offline)
    val colors = MaterialTheme.colorScheme
    val tiles = listOfNotNull(
        ListenTileUi(
            title = stringResource(if (isJellyfin) R.string.five_stars_jellyfin else R.string.five_stars),
            subtitle = stringResource(
                when (fiveStarsState) {
                    TileState.FROM_DOWNLOADS -> R.string.listen_five_stars_downloads
                    TileState.NEEDS_SERVER -> R.string.listen_five_stars_needs_server
                    TileState.NOTHING_DOWNLOADED -> R.string.listen_nothing_downloaded
                    TileState.READY -> if (isJellyfin) R.string.five_stars_jellyfin_hint else R.string.five_stars_hint
                },
            ),
            icon = Icons.Rounded.Star,
            action = stringResource(R.string.five_stars_shuffle),
            onClick = viewModel::fiveStars,
            enabled = ListenTiles.enabled(fiveStarsState) && starting == null,
            loading = starting == ListenTile.FIVE_STARS,
            trailing = {
                IconButton(onClick = onFiveStarsList, enabled = online) {
                    Icon(Icons.AutoMirrored.Rounded.List, contentDescription = stringResource(R.string.listen_five_stars_list))
                }
            },
        ),
        ListenTileUi(
            title = stringResource(R.string.listen_most_played),
            subtitle = stringResource(topSubtitle(mostPlayedState, R.string.listen_most_played_hint)),
            icon = Icons.Rounded.Equalizer,
            action = stringResource(R.string.listen_most_played_action),
            onClick = viewModel::mostPlayed,
            enabled = ListenTiles.enabled(mostPlayedState) && starting == null,
            loading = starting == ListenTile.MOST_PLAYED,
        ),
        if (isJellyfin) {
            null
        } else {
            ListenTileUi(
                title = stringResource(R.string.listen_popular),
                subtitle = stringResource(topSubtitle(popularState, R.string.listen_popular_hint)),
                icon = Icons.AutoMirrored.Rounded.TrendingUp,
                action = stringResource(R.string.listen_popular_action),
                onClick = viewModel::popular,
                enabled = ListenTiles.enabled(popularState) && starting == null,
                loading = starting == ListenTile.POPULAR,
            )
        },
        ListenTileUi(
            title = stringResource(R.string.never_played),
            subtitle = if (neverPlayedState == TileState.NOTHING_DOWNLOADED) {
                stringResource(R.string.listen_nothing_downloaded)
            } else {
                plays?.let { neverPlayedPercent(it.neverPlayed, it.total) }
                    ?.let { stringResource(R.string.listen_never_played_share, it) }
                    ?: stringResource(R.string.never_played_hint)
            },
            icon = Icons.Rounded.Explore,
            action = stringResource(R.string.never_played_play),
            onClick = { neverPlayed.play(NeverPlayedMode.TRACKS) },
            enabled = ListenTiles.enabled(neverPlayedState) && neverStarting == null,
            loading = neverStarting == NeverPlayedMode.TRACKS,
        ),
        ListenTileUi(
            title = stringResource(R.string.never_played_albums),
            subtitle = stringResource(
                if (neverPlayedState == TileState.NOTHING_DOWNLOADED) {
                    R.string.listen_nothing_downloaded
                } else {
                    R.string.listen_never_played_albums_hint
                },
            ),
            icon = Icons.Rounded.Album,
            action = stringResource(R.string.never_played_albums_play),
            onClick = { neverPlayed.play(NeverPlayedMode.ALBUMS) },
            enabled = ListenTiles.enabled(neverPlayedState) && neverStarting == null,
            loading = neverStarting == NeverPlayedMode.ALBUMS,
        ),
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.listen_tab)) },
                actions = { LibraryMenu() },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(top = padding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = contentPadding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!online) {
                item(key = "offline") { OfflineBanner(nothingDownloaded = offline.tracks == 0) }
            }
            item(key = "shuffle") {
                ShuffleHero(
                    subtitle = stringResource(
                        when (shuffleState) {
                            TileState.FROM_DOWNLOADS -> R.string.listen_shuffle_downloads
                            TileState.NOTHING_DOWNLOADED -> R.string.listen_nothing_downloaded
                            else -> R.string.listen_shuffle_hint
                        },
                    ),
                    onClick = viewModel::shuffle,
                    enabled = ListenTiles.enabled(shuffleState) && starting == null,
                    loading = starting == ListenTile.SHUFFLE,
                )
            }
            val message = notice?.let { listenNoticeText(it, isJellyfin) } ?: neverNotice?.let { neverPlayedNoticeText(it) }
            if (message != null) {
                item(key = "notice") {
                    Text(
                        stringResource(message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (notice == ListenNotice.FAILED || neverNotice == NeverPlayedNotice.FAILED) {
                            colors.error
                        } else {
                            colors.onSurfaceVariant
                        },
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
            items(tiles.chunked(2), key = { row -> row.first().action }) { row ->
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { ListenTileCard(it, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
            item(key = "mystery") { MysteryCard(mystery, enabled = ListenTiles.enabled(mysteryState)) }
            if (showRadios(stations, online)) {
                item(key = "radios") {
                    RadiosSection(stations, radioStarting, online, onPlay = radios::play)
                }
            }
        }
    }
}

private fun topSubtitle(state: TileState, ready: Int): Int = when (state) {
    TileState.NOTHING_DOWNLOADED -> R.string.listen_nothing_downloaded
    TileState.NEEDS_SERVER -> R.string.listen_needs_server
    else -> ready
}

private fun listenNoticeText(notice: ListenNotice, isJellyfin: Boolean): Int = when (notice) {
    ListenNotice.SHUFFLE_FROM_DOWNLOADS -> R.string.listen_from_downloads
    ListenNotice.FIVE_STARS_FROM_DOWNLOADS -> R.string.listen_five_stars_from_downloads
    ListenNotice.NO_FIVE_STARS -> if (isJellyfin) R.string.listen_no_favourites else R.string.listen_no_five_stars
    ListenNotice.NO_POPULAR -> R.string.listen_no_popular
    ListenNotice.NO_MOST_PLAYED -> R.string.listen_no_most_played
    ListenNotice.FAILED -> R.string.listen_failed
}

private fun neverPlayedNoticeText(notice: NeverPlayedNotice): Int = when (notice) {
    NeverPlayedNotice.OFFLINE -> R.string.never_played_offline
    NeverPlayedNotice.NO_OFFLINE_HISTORY -> R.string.never_played_no_history
    NeverPlayedNotice.EXHAUSTED -> R.string.never_played_exhausted
    NeverPlayedNotice.FAILED -> R.string.never_played_failed
}

@Composable
private fun OfflineBanner(nothingDownloaded: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            stringResource(if (nothingDownloaded) R.string.listen_offline_nothing else R.string.listen_offline),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
private fun ShuffleHero(subtitle: String, onClick: () -> Unit, enabled: Boolean, loading: Boolean) {
    val colors = MaterialTheme.colorScheme
    val lit = enabled || loading
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (lit) colors.surfaceContainerHigh else colors.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .clickable(
                    enabled = enabled,
                    onClickLabel = stringResource(R.string.listen_shuffle_action),
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 16.dp)) {
                Text(
                    stringResource(R.string.listen_shuffle),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.onSurface.dimmed(!lit),
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant.dimmed(!lit),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Box(
                Modifier.size(56.dp).background(if (lit) colors.primary else colors.surfaceContainerHighest, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (loading) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = colors.onPrimary, strokeWidth = 2.dp)
                } else {
                    Icon(
                        Icons.Rounded.Shuffle,
                        contentDescription = null,
                        tint = if (lit) colors.onPrimary else colors.onSurface.dimmed(true),
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        }
    }
}

private class ListenTileUi(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val action: String,
    val onClick: () -> Unit,
    val enabled: Boolean,
    val loading: Boolean,
    val trailing: (@Composable () -> Unit)? = null,
)

@Composable
private fun ListenTileCard(tile: ListenTileUi, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val lit = tile.enabled || tile.loading
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (lit) colors.surfaceContainerHigh else colors.surfaceContainerLow,
        modifier = modifier,
    ) {
        Box {
            Column(
                Modifier
                    .fillMaxSize()
                    .clickable(enabled = tile.enabled, onClickLabel = tile.action, role = Role.Button, onClick = tile.onClick)
                    .padding(16.dp),
            ) {
                if (tile.loading) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        tile.icon,
                        contentDescription = null,
                        tint = if (lit) colors.primary else colors.onSurface.dimmed(true),
                        modifier = Modifier.size(24.dp),
                    )
                }
                Text(
                    tile.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface.dimmed(!lit),
                    modifier = Modifier.padding(top = 12.dp),
                )
                Text(
                    tile.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant.dimmed(!lit),
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            tile.trailing?.let { trailing -> Box(Modifier.align(Alignment.TopEnd).padding(4.dp)) { trailing() } }
        }
    }
}

private fun Color.dimmed(faded: Boolean): Color = if (faded) copy(alpha = DISABLED_ALPHA) else this

private const val DISABLED_ALPHA = 0.6f
