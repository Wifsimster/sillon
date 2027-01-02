package ovh.battistella.sillon.ui.screens.listen

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ovh.battistella.sillon.R
import ovh.battistella.sillon.data.home.SearchHome
import ovh.battistella.sillon.data.home.SearchHomeRepository
import ovh.battistella.sillon.data.repository.PlexRepository
import ovh.battistella.sillon.data.session.Session
import ovh.battistella.sillon.download.DownloadManager
import ovh.battistella.sillon.data.network.NetworkMonitor
import ovh.battistella.sillon.ui.kit.GroupLabel
import ovh.battistella.sillon.ui.screens.library.TILE_ART_PX
import ovh.battistella.sillon.ui.screens.library.TileUi
import ovh.battistella.sillon.ui.screens.search.AlbumRow
import ovh.battistella.sillon.ui.screens.search.downloadedAlbums
import java.io.File
import javax.inject.Inject

/** The albums played lately, the same as on the Search page. Offline, only the downloaded ones. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ListenRecentViewModel @Inject constructor(
    private val repository: PlexRepository,
    private val home: SearchHomeRepository,
    downloads: DownloadManager,
    network: NetworkMonitor,
) : ViewModel() {
    val online: StateFlow<Boolean> = network.online.stateIn(viewModelScope, SharingStarted.Eagerly, network.isOnline())

    private val onPhone = repository.session
        .map { (it as? Session.Ready)?.server?.machineId }
        .distinctUntilChanged()
        .flatMapLatest { serverId -> if (serverId == null) flowOf(emptyList()) else downloads.observe(serverId) }
        .map { downloadedAlbums(it) }

    val albums: StateFlow<List<TileUi>> = combine(home.cached, onPhone, online) { cached, phone, isOnline ->
        val server = runCatching { repository.endpoint() }.getOrNull()
        val recent = SearchHome.rows(cached, home.hidden(cached?.sealed.orEmpty())).first
        (if (isOnline) recent else SearchHome.offline(recent, phone.keys)).map { album ->
            val local = phone[album.key]?.let { Uri.fromFile(File(it)).toString() }
            TileUi(album.key, album.title, album.artist, local ?: server?.let { repository.artworkUrl(it, album.thumb, TILE_ART_PX) })
        }
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch { online.filter { it }.collect { runCatching { home.refreshRecent() } } }
    }
}

@Composable
internal fun RecentSection(albums: List<TileUi>, onAlbum: (String) -> Unit) {
    Column {
        GroupLabel(stringResource(R.string.search_home_recent), Modifier.padding(top = 8.dp, bottom = 6.dp))
        Box(Modifier.bleedRow()) { AlbumRow(albums, onAlbum) }
    }
}
