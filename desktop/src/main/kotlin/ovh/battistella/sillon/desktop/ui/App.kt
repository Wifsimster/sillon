package ovh.battistella.sillon.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ovh.battistella.sillon.data.session.Session
import ovh.battistella.sillon.desktop.i18n.LocalStrings
import ovh.battistella.sillon.desktop.ui.components.SillonMark
import ovh.battistella.sillon.desktop.ui.player.NowPlaying
import ovh.battistella.sillon.desktop.ui.player.PlayerBar
import ovh.battistella.sillon.desktop.ui.player.QueuePanel
import ovh.battistella.sillon.desktop.ui.screens.ActivityScreen
import ovh.battistella.sillon.desktop.ui.screens.ArtistScreen
import ovh.battistella.sillon.desktop.ui.screens.CollectionKind
import ovh.battistella.sillon.desktop.ui.screens.CollectionScreen
import ovh.battistella.sillon.desktop.ui.screens.DownloadsScreen
import ovh.battistella.sillon.desktop.ui.screens.GenreScreen
import ovh.battistella.sillon.desktop.ui.screens.GenresScreen
import ovh.battistella.sillon.desktop.ui.screens.ListenScreen
import ovh.battistella.sillon.desktop.ui.screens.PlaylistsScreen
import ovh.battistella.sillon.desktop.ui.screens.SearchScreen
import ovh.battistella.sillon.desktop.ui.screens.SectionGridScreen
import ovh.battistella.sillon.desktop.ui.screens.ServersScreen
import ovh.battistella.sillon.desktop.ui.screens.SettingsScreen
import ovh.battistella.sillon.desktop.ui.screens.SignInScreen
import ovh.battistella.sillon.desktop.ui.theme.Fraunces
import ovh.battistella.sillon.ui.kit.Alert
import ovh.battistella.sillon.ui.kit.IconButton
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.Spinner

@Composable
fun SillonApp(app: AppState) {
    Box(Modifier.fillMaxSize()) {
        Pages(app)
        UpdateCurtain(app)
    }
}

@Composable
private fun Bare(app: AppState, page: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column {
            TitleStrip()
            page()
        }
        UpdateCard(app, Modifier.align(Alignment.BottomStart).padding(16.dp).width(240.dp))
    }
}

@Composable
private fun Pages(app: AppState) {
    val session by app.graph.repository.session.collectAsState(null)
    when (val s = session) {
        null -> Surface(Modifier.fillMaxSize()) {
            Column {
                TitleStrip()
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner() }
            }
        }
        Session.SignedOut -> {
            LaunchedEffect(Unit) { app.clear() }
            Bare(app) { SignInScreen(app) }
        }
        is Session.NeedsServer -> {
            LaunchedEffect(Unit) { app.clear() }
            Bare(app) { ServersScreen(app) }
        }
        is Session.Ready -> key(s.server.machineId) {
            LaunchedEffect(Unit) {
                app.reset(Screen.Listen)
                app.graph.playback.restore()
            }
            Shell(app)
        }
    }
}

@Composable
private fun Shell(app: AppState) {
    val strings = LocalStrings.current
    val unavailable by app.graph.playback.unavailable.collectAsState()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column {
            Row(Modifier.weight(1f)) {
                Sidebar(app)
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    TitleStrip()
                    ResumedBanner(app)
                    unavailable?.let { reason ->
                        Alert(strings.audioUnavailable(reason), BannerPadding, icon = Lucide.CircleAlert, destructive = true)
                    }
                    Row(Modifier.weight(1f)) {
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            Content(app)
                            if (app.playerOpen) NowPlaying(app)
                        }
                        if (app.queueOpen) {
                            QueuePanel(app, Modifier.width(360.dp).fillMaxHeight())
                        }
                    }
                }
            }
            if (!app.playerOpen) PlayerBar(app)
        }
    }
}

internal val BannerPadding = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)

internal enum class Edge { TOP, START, END }

@Composable
internal fun Modifier.edge(side: Edge): Modifier {
    val color = MaterialTheme.colorScheme.outlineVariant
    return drawBehind {
        val line = 1.dp.toPx()
        when (side) {
            Edge.TOP -> drawRect(color, size = size.copy(height = line))
            Edge.START -> drawRect(color, size = size.copy(width = line))
            Edge.END -> drawRect(color, topLeft = Offset(size.width - line, 0f), size = size.copy(width = line))
        }
    }
}

@Composable
private fun Sidebar(app: AppState) {
    val strings = LocalStrings.current
    Column(Modifier.width(232.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceContainerLow).edge(Edge.END).padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        DragArea(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                SillonMark(Modifier.size(30.dp), groove = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.width(10.dp))
                Text("Sillon", style = MaterialTheme.typography.titleLarge.copy(fontFamily = Fraunces))
            }
        }
        Spacer(Modifier.height(8.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            NavItem(app, Screen.Listen, Lucide.Headphones, strings.listen)
            NavItem(app, Screen.Search, Lucide.Search, strings.search)
            NavLabel(strings.library)
            NavItem(app, Screen.Artists, Lucide.User, strings.artists)
            NavItem(app, Screen.Albums, Lucide.Disc3, strings.albums)
            NavItem(app, Screen.Playlists, Lucide.ListMusic, strings.playlists)
            NavItem(app, Screen.Genres, Lucide.Tags, strings.genres)
            NavItem(app, Screen.Downloads, Lucide.Download, strings.downloads)
            val activity by produceState(false) { value = runCatching { app.graph.repository.activityAllowed() }.getOrDefault(false) }
            if (activity) NavItem(app, Screen.Activity, Lucide.Activity, strings.activity)
        }
        UpdateCard(app, Modifier.padding(vertical = 8.dp))
        NavItem(app, Screen.Settings, Lucide.Settings, strings.settings)
    }
}

@Composable
private fun NavLabel(text: String) {
    Text(
        text,
        Modifier.padding(start = 10.dp, top = 20.dp, bottom = 6.dp).semantics { heading() },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun NavItem(app: AppState, screen: Screen, icon: ImageVector, label: String) {
    val selected = app.root == screen
    Row(
        Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(if (selected) MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f) else Color.Transparent)
            .selectable(selected = selected, role = Role.Tab) { app.reset(screen) }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val quiet = MaterialTheme.colorScheme.onSurfaceVariant
        Icon(icon, null, Modifier.size(18.dp), tint = if (selected) MaterialTheme.colorScheme.primary else quiet)
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, color = if (selected) MaterialTheme.colorScheme.onSurface else quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Content(app: AppState) {
    val strings = LocalStrings.current
    val entry = app.current ?: return
    val holder = rememberSaveableStateHolder()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (app.stack.size > 1) {
                IconButton(onClick = { app.back() }) { Icon(Lucide.ArrowLeft, strings.back) }
            } else {
                Spacer(Modifier.width(12.dp))
            }
            // The rest of the header moves the window. Off while the player covers it, so its
            // buttons stay clickable under the native frame.
            DragArea(Modifier.weight(1f).fillMaxHeight(), enabled = !app.playerOpen) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    Text(
                        when (entry.screen) {
                            Screen.Listen -> strings.listen
                            Screen.Search -> strings.search
                            Screen.Artists -> strings.artists
                            Screen.Albums -> strings.albums
                            Screen.Playlists -> strings.playlists
                            Screen.Genres -> strings.genres
                            Screen.Downloads -> strings.downloads
                            Screen.Activity -> strings.activity
                            Screen.Settings -> strings.settings
                            else -> ""
                        },
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            }
        }
        Box(Modifier.weight(1f)) {
            holder.SaveableStateProvider(entry.id) {
                when (val screen = entry.screen) {
                    Screen.Listen -> ListenScreen(app, entry)
                    Screen.Search -> SearchScreen(app, entry)
                    Screen.Artists -> SectionGridScreen(app, entry, artists = true)
                    Screen.Albums -> SectionGridScreen(app, entry, artists = false)
                    Screen.Playlists -> PlaylistsScreen(app, entry)
                    Screen.Genres -> GenresScreen(app, entry)
                    is Screen.Genre -> GenreScreen(app, entry, screen.key)
                    Screen.Downloads -> DownloadsScreen(app, entry)
                    Screen.Activity -> ActivityScreen(app, entry)
                    Screen.Settings -> SettingsScreen(app)
                    Screen.FiveStars -> CollectionScreen(app, entry, CollectionKind.FIVE_STARS, "")
                    is Screen.Artist -> ArtistScreen(app, entry, screen.key)
                    is Screen.Album -> CollectionScreen(app, entry, CollectionKind.ALBUM, screen.key)
                    is Screen.Playlist -> CollectionScreen(app, entry, CollectionKind.PLAYLIST, screen.key)
                }
            }
        }
    }
}
