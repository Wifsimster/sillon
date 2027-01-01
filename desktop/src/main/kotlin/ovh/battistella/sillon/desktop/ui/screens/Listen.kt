package ovh.battistella.sillon.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ovh.battistella.sillon.data.repository.LIBRARY_SHUFFLE_STATION
import ovh.battistella.sillon.desktop.i18n.LocalStrings
import ovh.battistella.sillon.desktop.ui.AppState
import ovh.battistella.sillon.desktop.ui.Screen
import ovh.battistella.sillon.desktop.ui.StackEntry
import ovh.battistella.sillon.desktop.ui.components.Tooltip
import ovh.battistella.sillon.ui.kit.Alert
import ovh.battistella.sillon.ui.kit.Card
import ovh.battistella.sillon.ui.kit.IconButton
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.Spinner

@Composable
fun ListenScreen(app: AppState, entry: StackEntry) {
    val strings = LocalStrings.current
    val model = entry.model("listen") { scope -> ListenModel(app.graph, scope) }
    val online by model.online.collectAsState()
    val jellyfin by model.isJellyfin.collectAsState()
    val stations by model.stations.collectAsState()
    val starting by model.starting.collectAsState()
    val notice by model.notice.collectAsState()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).wrapContentWidth(Alignment.Start).widthIn(max = 1200.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (!online) Alert(strings.listenOffline, icon = Lucide.CloudOff)
        notice?.let {
            Notice(
                when (it) {
                    ListenNotice.SHUFFLE_FROM_DOWNLOADS -> strings.listenFromDownloads
                    ListenNotice.FIVE_STARS_FROM_DOWNLOADS -> strings.listenFiveStarsFromDownloads
                    ListenNotice.NO_FIVE_STARS -> if (jellyfin) strings.listenNoFavourites else strings.listenNoFiveStars
                    ListenNotice.NOTHING -> strings.listenNothing
                    ListenNotice.FAILED -> strings.listenFailed
                },
            )
        }
        ShuffleHero(starting == ListenTile.SHUFFLE.name, starting == null, model::shuffle)
        EvenGrid(minWidth = 260.dp, gap = 16.dp, count = if (jellyfin) 3 else 4) { index, modifier ->
            when (index) {
                0 -> ListenCard(
                    Lucide.Star,
                    if (jellyfin) strings.favourites else strings.fiveStars,
                    if (jellyfin) strings.favouritesHint else strings.fiveStarsHint,
                    starting == ListenTile.FIVE_STARS.name,
                    starting == null,
                    model::fiveStars,
                    modifier,
                ) {
                    Tooltip(strings.fiveStarsList) {
                        IconButton(onClick = { app.open(Screen.FiveStars) }) {
                            Icon(Lucide.List, strings.fiveStarsList, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                1 -> ListenCard(
                    Lucide.ChartNoAxesColumn, strings.listenMostPlayed, strings.listenMostPlayedHint,
                    starting == ListenTile.MOST_PLAYED.name, starting == null && online, model::mostPlayed, modifier.offlineFaded(online),
                )
                2 -> ListenCard(
                    Lucide.Compass, strings.neverPlayed, strings.neverPlayedHint,
                    starting == ListenTile.NEVER_PLAYED.name, starting == null && online, model::neverPlayed, modifier.offlineFaded(online),
                )
                else -> ListenCard(
                    Lucide.TrendingUp, strings.listenPopular, strings.listenPopularHint,
                    starting == ListenTile.POPULAR.name, starting == null && online, model::popular, modifier.offlineFaded(online),
                )
            }
        }
        if (stations.isNotEmpty()) {
            Text(strings.radios, style = MaterialTheme.typography.titleLarge)
            EvenGrid(minWidth = 260.dp, gap = 16.dp, count = stations.size) { index, modifier ->
                val station = stations[index]
                val title = station.title?.takeIf { it.isNotBlank() && station.key != LIBRARY_SHUFFLE_STATION } ?: strings.radioLibrary
                Card(modifier.offlineFaded(online), onClick = { model.station(station) }, enabled = starting == null && online) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (starting == station.key) {
                            Spinner(Modifier.size(20.dp))
                        } else {
                            Icon(Lucide.Radio, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun Notice(text: String) {
    Alert(text)
}

private fun Modifier.offlineFaded(online: Boolean): Modifier = if (online) this else alpha(0.5f)

@Composable
private fun EvenGrid(minWidth: Dp, gap: Dp, count: Int, cell: @Composable (index: Int, modifier: Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fitting = ((maxWidth + gap) / (minWidth + gap)).toInt().coerceAtLeast(1)
        val columns = if (count > fitting && count % fitting == 1 && fitting > 2) fitting - 1 else fitting.coerceAtMost(count.coerceAtLeast(2))
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            (0 until count).chunked(columns).forEach { row ->
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { cell(it, Modifier.weight(1f).fillMaxHeight()) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun ShuffleHero(busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val strings = LocalStrings.current
    val colors = MaterialTheme.colorScheme
    Card(Modifier.fillMaxWidth(), onClick = onClick, enabled = enabled) {
        Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(strings.listenShuffle, style = MaterialTheme.typography.headlineSmall)
                Text(strings.listenShuffleHint, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.width(24.dp))
            Box(Modifier.size(48.dp).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                if (busy) Spinner(Modifier.size(20.dp), color = colors.onPrimary) else Icon(Lucide.Shuffle, null, tint = colors.onPrimary)
            }
        }
    }
}

@Composable
private fun ListenCard(
    icon: ImageVector,
    title: String,
    hint: String,
    busy: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    extra: (@Composable () -> Unit)? = null,
) {
    Card(modifier, onClick = onClick, enabled = enabled) {
        Box {
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                    if (busy) {
                        Spinner(Modifier.size(20.dp))
                    } else {
                        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(title, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
                Text(
                    hint,
                    Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (extra != null) Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { extra() }
        }
    }
}
