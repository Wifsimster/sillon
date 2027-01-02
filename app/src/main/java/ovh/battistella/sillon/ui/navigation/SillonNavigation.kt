package ovh.battistella.sillon.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ovh.battistella.sillon.R
import ovh.battistella.sillon.data.session.Session
import ovh.battistella.sillon.ui.components.LocalOpenDownloads
import ovh.battistella.sillon.ui.components.MiniPlayer
import ovh.battistella.sillon.ui.components.ResumedBanner
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.Separator
import ovh.battistella.sillon.ui.screens.activity.ActivityEntryViewModel
import ovh.battistella.sillon.ui.screens.activity.ActivityScreen
import ovh.battistella.sillon.ui.screens.downloads.DownloadedAlbumScreen
import ovh.battistella.sillon.ui.screens.downloads.DownloadsScreen
import ovh.battistella.sillon.ui.screens.library.AlbumScreen
import ovh.battistella.sillon.ui.screens.library.AlbumsScreen
import ovh.battistella.sillon.ui.screens.library.ArtistScreen
import ovh.battistella.sillon.ui.screens.library.ArtistsScreen
import ovh.battistella.sillon.ui.screens.library.FiveStarsScreen
import ovh.battistella.sillon.ui.screens.library.LocalOpenActivity
import ovh.battistella.sillon.ui.screens.library.LocalOpenSettings
import ovh.battistella.sillon.ui.screens.library.LocalOpenTogether
import ovh.battistella.sillon.ui.screens.library.PlaylistScreen
import ovh.battistella.sillon.ui.screens.library.PlaylistsScreen
import ovh.battistella.sillon.ui.screens.listen.ListenRecentViewModel
import ovh.battistella.sillon.ui.screens.listen.ListenScreen
import ovh.battistella.sillon.ui.screens.listen.RecentSection
import ovh.battistella.sillon.ui.screens.player.PlayerScreen
import ovh.battistella.sillon.ui.screens.player.PlayerViewModel
import ovh.battistella.sillon.ui.screens.search.GenreScreen
import ovh.battistella.sillon.ui.screens.search.GenresScreen
import ovh.battistella.sillon.ui.screens.search.SearchScreen
import ovh.battistella.sillon.ui.screens.servers.ServersScreen
import ovh.battistella.sillon.ui.screens.settings.ListeningCacheSection
import ovh.battistella.sillon.ui.screens.settings.SettingsScreen
import ovh.battistella.sillon.ui.screens.settings.ThemeScreen
import ovh.battistella.sillon.ui.screens.signin.SignInScreen
import ovh.battistella.sillon.ui.screens.together.TogetherScreen
import ovh.battistella.sillon.ui.screens.update.UpdateCard
import ovh.battistella.sillon.ui.screens.update.UpdateViewModel
import ovh.battistella.sillon.ui.screens.update.UpdateWatch
import ovh.battistella.sillon.ui.screens.update.UpdatesSection

@Composable
fun SillonRoot(viewModel: RootViewModel = hiltViewModel()) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    when (val s = session) {
        null -> Unit
        Session.SignedOut -> SignInScreen()
        is Session.NeedsServer -> ServersScreen()
        is Session.Ready -> key(s.server.machineId) { LibraryNavHost() }
    }
}

private data class Tab(val route: String, val label: Int, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.LISTEN, R.string.listen_tab, Lucide.Headphones),
    Tab(Routes.PLAYLISTS, R.string.library_playlists, Lucide.ListMusic),
    Tab(Routes.SEARCH, R.string.library_search, Lucide.Search),
)

internal const val START_DESTINATION = Routes.LISTEN

internal fun restoredTab(saved: String?): String =
    saved?.takeIf { route -> tabs.any { it.route == route } } ?: START_DESTINATION

internal val CurrentTabSaver: Saver<MutableState<String>, String> = Saver(
    save = { it.value },
    restore = { mutableStateOf(restoredTab(it)) },
)

@Composable
internal fun SillonNavigationBar(currentTab: String, onTab: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        Separator()
        Row(Modifier.navigationBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp).selectableGroup()) {
            tabs.forEach { tab ->
                val selected = tab.route == currentTab
                val ink = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                Column(
                    Modifier.weight(1f).clip(MaterialTheme.shapes.medium)
                        .selectable(selected, role = Role.Tab) { onTab(tab.route) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        Modifier.clip(MaterialTheme.shapes.small)
                            .background(if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
                            .padding(horizontal = 16.dp, vertical = 5.dp),
                    ) {
                        Icon(tab.icon, contentDescription = null, Modifier.size(20.dp), tint = ink)
                    }
                    Text(stringResource(tab.label), style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun LibraryNavHost() {
    val navController = rememberNavController()
    val playerViewModel: PlayerViewModel = hiltViewModel()
    val player by playerViewModel.state.collectAsStateWithLifecycle()
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val onPlayerScreen = destination?.route == Routes.PLAYER
    var currentTab by rememberSaveable(saver = CurrentTabSaver) { mutableStateOf(START_DESTINATION) }
    LaunchedEffect(destination?.route) {
        destination?.route?.takeIf { route -> tabs.any { it.route == route } }?.let { currentTab = it }
    }
    val updates: UpdateViewModel = hiltViewModel()
    UpdateWatch(updates)
    val updateNotice by updates.notice.collectAsStateWithLifecycle()
    val continuity: ContinuityViewModel = hiltViewModel()
    val resumed by continuity.notice.collectAsStateWithLifecycle()
    var shownResumed by remember { mutableStateOf(resumed) }
    LaunchedEffect(resumed) { resumed?.let { shownResumed = it } }
    LifecycleStartEffect(continuity) {
        continuity.foreground()
        onStopOrDispose { }
    }
    val activityEntry: ActivityEntryViewModel = hiltViewModel()
    val activityRequested by activityEntry.openRequested.collectAsStateWithLifecycle()
    LaunchedEffect(activityRequested) {
        if (activityRequested) {
            navController.navigate(Routes.ACTIVITY) { launchSingleTop = true }
            activityEntry.opened()
        }
    }

    Scaffold(
        bottomBar = {
            AnimatedVisibility(!onPlayerScreen, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                Column(Modifier.background(MaterialTheme.colorScheme.background)) {
                    AnimatedVisibility(
                        visible = resumed != null,
                        enter = slideInVertically { it },
                        exit = slideOutVertically { it },
                    ) {
                        shownResumed?.let { notice ->
                            ResumedBanner(
                                deviceName = notice.deviceName,
                                onUndo = continuity::undo,
                                onDismiss = continuity::dismiss,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = player.hasMedia,
                        enter = slideInVertically { it },
                        exit = slideOutVertically { it },
                    ) {
                        MiniPlayer(
                            state = player,
                            onOpen = { navController.navigate(Routes.PLAYER) { launchSingleTop = true } },
                            onPlayPause = playerViewModel::playPause,
                            onNext = playerViewModel::next,
                            onPrevious = playerViewModel::previous,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    SillonNavigationBar(currentTab) { route ->
                        if (route == currentTab) {
                            navController.popBackStack(route, inclusive = false)
                        } else {
                            currentTab = route
                            navController.navigate(route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        val bottom = PaddingValues(bottom = padding.calculateBottomPadding())
        val keyArg = listOf(navArgument(Routes.ARG_KEY) { type = NavType.StringType })
        val openArtist: (String) -> Unit = { navController.navigate(Routes.artist(it)) }
        val openAlbum: (String) -> Unit = { navController.navigate(Routes.album(it)) }
        val back: () -> Unit = { if (navController.previousBackStackEntry != null) navController.popBackStack() }
        Box(Modifier.fillMaxSize()) {
            val openTogether: () -> Unit = { navController.navigate(Routes.TOGETHER) { launchSingleTop = true } }
            val openDownloads: () -> Unit = { navController.navigate(Routes.DOWNLOADS) { launchSingleTop = true } }
            CompositionLocalProvider(
                LocalOpenDownloads provides openDownloads,
                LocalOpenSettings provides { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } },
                LocalOpenTogether provides openTogether,
                LocalOpenActivity provides { navController.navigate(Routes.ACTIVITY) { launchSingleTop = true } },
            ) {
                NavHost(
                    navController = navController,
                    startDestination = START_DESTINATION,
                    enterTransition = { Motion.enter(this) },
                    exitTransition = { Motion.exit(this) },
                    popEnterTransition = { Motion.popEnter(this) },
                    popExitTransition = { Motion.popExit(this) },
                ) {
                    composable(Routes.LISTEN) {
                        val recent: ListenRecentViewModel = hiltViewModel()
                        val recentAlbums by recent.albums.collectAsStateWithLifecycle()
                        val online by recent.online.collectAsStateWithLifecycle()
                        ListenScreen(
                            onFiveStarsList = { navController.navigate(Routes.FIVE_STARS) },
                            contentPadding = bottom,
                            update = updateNotice?.let { found ->
                                { UpdateCard(found, onDownload = updates::download, onDismiss = updates::dismiss) }
                            },
                            recent = recentAlbums.takeIf { it.isNotEmpty() }?.let { albums ->
                                {
                                    // Without a connection the album page can't load: the downloaded copy opens instead.
                                    RecentSection(albums, onAlbum = { if (online) openAlbum(it) else navController.navigate(Routes.downloadedAlbum(it)) })
                                }
                            },
                        )
                    }
                    composable(Routes.ARTISTS) { ArtistsScreen(onArtist = openArtist, onBack = back, contentPadding = bottom) }
                    composable(Routes.ALBUMS) { AlbumsScreen(onAlbum = openAlbum, onBack = back, contentPadding = bottom) }
                    composable(Routes.PLAYLISTS) {
                        PlaylistsScreen(
                            onPlaylist = { navController.navigate(Routes.playlist(it)) },
                            contentPadding = bottom,
                        )
                    }
                    composable(Routes.SEARCH) {
                        SearchScreen(
                            onArtist = openArtist,
                            onAlbum = openAlbum,
                            onDownloadedAlbum = { navController.navigate(Routes.downloadedAlbum(it)) },
                            contentPadding = bottom,
                            onArtists = { navController.navigate(Routes.ARTISTS) { launchSingleTop = true } },
                            onAlbums = { navController.navigate(Routes.ALBUMS) { launchSingleTop = true } },
                            onGenre = { navController.navigate(Routes.genre(it)) },
                            onAllGenres = { navController.navigate(Routes.GENRES) { launchSingleTop = true } },
                            onPlaylist = { navController.navigate(Routes.playlist(it)) },
                        )
                    }
                    composable(Routes.GENRES) {
                        GenresScreen(onGenre = { navController.navigate(Routes.genre(it)) }, onBack = back, contentPadding = bottom)
                    }
                    composable(Routes.GENRE, arguments = keyArg) {
                        GenreScreen(
                            onAlbum = openAlbum,
                            onDownloadedAlbum = { navController.navigate(Routes.downloadedAlbum(it)) },
                            onArtist = openArtist,
                            onBack = back,
                            contentPadding = bottom,
                        )
                    }
                    composable(Routes.DOWNLOADS) {
                        DownloadsScreen(
                            onAlbum = { navController.navigate(Routes.downloadedAlbum(it)) },
                            onBack = back,
                            contentPadding = bottom,
                        )
                    }
                    composable(Routes.DOWNLOADED_ALBUM, arguments = keyArg) {
                        DownloadedAlbumScreen(onBack = back, contentPadding = bottom)
                    }
                    composable(Routes.ARTIST, arguments = keyArg) {
                        ArtistScreen(onAlbum = openAlbum, onBack = back, contentPadding = bottom)
                    }
                    composable(Routes.ALBUM, arguments = keyArg) {
                        AlbumScreen(onBack = back, contentPadding = bottom, onArtist = openArtist)
                    }
                    composable(Routes.FIVE_STARS) {
                        FiveStarsScreen(onBack = back, contentPadding = bottom)
                    }
                    composable(Routes.PLAYLIST, arguments = keyArg) {
                        PlaylistScreen(onBack = back, contentPadding = bottom)
                    }
                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            onBack = back,
                            onDownloads = openDownloads,
                            contentPadding = bottom,
                            onTheme = { navController.navigate(Routes.THEME) { launchSingleTop = true } },
                            listeningCache = { ListeningCacheSection() },
                            updates = { UpdatesSection(updates) },
                        )
                    }
                    composable(Routes.THEME) {
                        ThemeScreen(onBack = back, contentPadding = bottom)
                    }
                    composable(Routes.TOGETHER) {
                        TogetherScreen(onBack = back, contentPadding = bottom)
                    }
                    composable(Routes.ACTIVITY) {
                        ActivityScreen(onBack = back, contentPadding = bottom)
                    }
                    composable(Routes.PLAYER) {
                        // The page opens under the player's place: back from it returns to the library, not to the player.
                        val leaveFor: (String) -> Unit = { route ->
                            navController.navigate(route) { popUpTo(Routes.PLAYER) { inclusive = true } }
                        }
                        PlayerScreen(
                            onClose = back,
                            onTogether = openTogether,
                            onArtist = { leaveFor(Routes.artist(it)) },
                            onAlbum = { leaveFor(Routes.album(it)) },
                        )
                    }
                }
            }
        }
    }
}
