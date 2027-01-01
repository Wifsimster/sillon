package ovh.battistella.sillon.desktop.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ovh.battistella.sillon.data.rating.JellyfinStars
import ovh.battistella.sillon.data.rating.RatingSend
import ovh.battistella.sillon.data.rating.Stars
import ovh.battistella.sillon.desktop.i18n.LocalStrings
import ovh.battistella.sillon.desktop.player.EngineState
import ovh.battistella.sillon.desktop.player.Playback
import ovh.battistella.sillon.desktop.player.RepeatMode
import ovh.battistella.sillon.desktop.ui.AppState
import ovh.battistella.sillon.desktop.ui.Edge
import ovh.battistella.sillon.desktop.ui.components.Cover
import ovh.battistella.sillon.desktop.ui.components.formatDuration
import ovh.battistella.sillon.desktop.ui.edge
import ovh.battistella.sillon.playback.PlayableTrack
import ovh.battistella.sillon.ui.kit.ButtonVariant
import ovh.battistella.sillon.ui.kit.IconButton
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.Slider
import ovh.battistella.sillon.ui.kit.Spinner

@Composable
fun PlayerBar(app: AppState) {
    val strings = LocalStrings.current
    val playback = app.graph.playback
    val state by playback.state.collectAsState()
    val track = state.current
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).edge(Edge.TOP)) {
        Row(Modifier.fillMaxWidth().height(84.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clip(MaterialTheme.shapes.small).clickable(enabled = track != null) { app.playerOpen = !app.playerOpen }.padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(track?.artworkUrl, Modifier.size(52.dp), description = strings.playerOpen)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(track?.title.orEmpty(), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        track?.let(::byline).orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(Modifier.weight(1.4f), horizontalAlignment = Alignment.CenterHorizontally) {
                Transport(playback, state)
                SeekBar(playback, state)
            }
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                VolumeAndQueue(app, state)
            }
        }
    }
}

@Composable
fun VolumeAndQueue(app: AppState, state: EngineState) {
    val strings = LocalStrings.current
    Icon(Lucide.Volume2, strings.volume, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Slider(value = state.volume, onValueChange = { app.graph.playback.setVolume(it) }, modifier = Modifier.width(120.dp).padding(horizontal = 8.dp))
    IconButton(onClick = { app.queueOpen = !app.queueOpen }, pressed = app.queueOpen) { Icon(Lucide.ListMusic, strings.queue) }
}

fun byline(track: PlayableTrack): String =
    listOfNotNull(track.artist, track.album?.takeUnless { it.isBlank() || it.equals(track.title, ignoreCase = true) }).joinToString(" · ")

@Composable
fun Transport(playback: Playback, state: EngineState, large: Boolean = false) {
    val strings = LocalStrings.current
    val enabled = state.current != null
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (large) 12.dp else 4.dp)) {
        IconButton(onClick = { playback.toggleShuffle() }, enabled = enabled, pressed = state.shuffle) {
            Icon(Lucide.Shuffle, strings.shuffle, Modifier.size(18.dp), tint = if (state.shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = { playback.previous() }, enabled = enabled) { Icon(Lucide.SkipBack, strings.previous) }
        IconButton(onClick = { playback.playPause() }, enabled = enabled, modifier = Modifier.size(if (large) 56.dp else 40.dp), variant = ButtonVariant.DEFAULT, shape = CircleShape) {
            when {
                state.buffering -> Spinner(Modifier.size(20.dp))
                state.playing -> Icon(Lucide.Pause, strings.pause)
                else -> Icon(Lucide.Play, strings.play)
            }
        }
        IconButton(onClick = { playback.next() }, enabled = enabled && (state.index < state.queue.lastIndex || state.repeat == RepeatMode.ALL)) {
            Icon(Lucide.SkipForward, strings.next)
        }
        IconButton(onClick = { playback.cycleRepeat() }, enabled = enabled, pressed = state.repeat != RepeatMode.OFF) {
            when (state.repeat) {
                RepeatMode.OFF -> Icon(Lucide.Repeat, strings.repeatOff, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                RepeatMode.ALL -> Icon(Lucide.Repeat, strings.repeatAll, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                RepeatMode.ONE -> Icon(Lucide.Repeat1, strings.repeatOne, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
fun SeekBar(playback: Playback, state: EngineState, modifier: Modifier = Modifier) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val duration = state.durationMs.coerceAtLeast(1)
    val fraction = dragging ?: (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            formatDuration(((dragging ?: fraction) * duration).toLong()),
            Modifier.width(48.dp).padding(end = 8.dp),
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = fraction,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { playback.seekTo((it * duration).toLong()) }
                dragging = null
            },
            enabled = state.current != null && state.durationMs > 0,
            modifier = Modifier.weight(1f).height(24.dp),
        )
        Text(
            if (state.durationMs > 0) formatDuration(state.durationMs) else "",
            Modifier.width(48.dp).padding(start = 8.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun RatingStars(app: AppState, size: Dp) {
    val strings = LocalStrings.current
    val playback = app.graph.playback
    val state by playback.state.collectAsState()
    val ratings by playback.ratings.collectAsState()
    val jellyfin by app.graph.repository.isJellyfin.collectAsState(false)
    val track = state.current ?: return
    val stars = ratings.book.starsOf(track.ratingKey, track.userRating)
    val failed = ratings.book.sendState(track.ratingKey) == RatingSend.FAILED
    Row(verticalAlignment = Alignment.CenterVertically) {
        for (star in 1..Stars.MAX) {
            val supported = !jellyfin || JellyfinStars.supports(star)
            val filled = stars != null && star <= stars
            Box(
                Modifier.size(size + 8.dp).clip(MaterialTheme.shapes.extraSmall).alpha(if (supported) 1f else 0.3f)
                    .clickable(enabled = supported) { playback.rate(track.ratingKey, Stars.toggle(stars, star)) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (filled) Lucide.StarFilled else Lucide.Star,
                    strings.rate(star),
                    Modifier.size(size),
                    tint = when {
                        failed -> MaterialTheme.colorScheme.error
                        filled -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

