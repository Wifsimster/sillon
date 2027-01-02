package ovh.battistella.sillon.ui.screens.library

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ovh.battistella.sillon.R
import ovh.battistella.sillon.activity.ServerActivityWatch
import ovh.battistella.sillon.data.network.NetworkMonitor
import ovh.battistella.sillon.data.plex.PlexDirectory
import ovh.battistella.sillon.data.repository.PlexRepository
import ovh.battistella.sillon.ui.components.ConfirmDialog
import ovh.battistella.sillon.ui.kit.DropdownMenu
import ovh.battistella.sillon.ui.kit.DropdownMenuItem
import ovh.battistella.sillon.ui.kit.IconButton
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.Separator

data class LibraryMenuUi(val sections: List<PlexDirectory> = emptyList(), val currentKey: String? = null)

@HiltViewModel
class LibraryMenuViewModel @Inject constructor(
    private val repository: PlexRepository,
    activityWatch: ServerActivityWatch,
    network: NetworkMonitor,
) : ViewModel() {
    private val _state = MutableStateFlow(LibraryMenuUi())
    val state = _state.asStateFlow()

    /** Listen together runs on Jellyfin SyncPlay; Plex has no equivalent, so the entry is not offered there. */
    val together = repository.isJellyfin.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val activity = activityWatch.allowed

    init {
        viewModelScope.launch {
            combine(repository.musicSectionKey, network.online) { key, online -> key to online }.distinctUntilChanged().collect {
                runCatching {
                    _state.value = LibraryMenuUi(repository.musicSections(), repository.currentMusicSection()?.key)
                }
            }
        }
    }

    fun select(key: String) {
        viewModelScope.launch { repository.selectMusicSection(key) }
    }

    fun changeServer() {
        viewModelScope.launch { repository.changeServer() }
    }

    fun signOut() {
        viewModelScope.launch { repository.signOut() }
    }
}

val LocalOpenSettings = staticCompositionLocalOf<() -> Unit> { {} }
val LocalOpenTogether = staticCompositionLocalOf<() -> Unit> { {} }
val LocalOpenActivity = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
fun LibraryMenu(viewModel: LibraryMenuViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val together by viewModel.together.collectAsStateWithLifecycle()
    val activity by viewModel.activity.collectAsStateWithLifecycle()
    LibraryMenu(
        state = state,
        together = together,
        activity = activity,
        onSelect = viewModel::select,
        onChangeServer = viewModel::changeServer,
        onSignOut = viewModel::signOut,
    )
}

@Composable
fun LibraryMenu(
    state: LibraryMenuUi,
    together: Boolean,
    onSelect: (String) -> Unit,
    onChangeServer: () -> Unit,
    onSignOut: () -> Unit,
    activity: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    if (leaving) {
        ConfirmDialog(
            title = stringResource(R.string.sign_out_title),
            body = stringResource(R.string.sign_out_body),
            confirm = stringResource(R.string.action_sign_out),
            onDismiss = { leaving = false },
            onConfirm = onSignOut,
        )
    }

    IconButton(onClick = { open = true }) {
        Icon(Lucide.EllipsisVertical, contentDescription = stringResource(R.string.action_more))
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        if (state.sections.size > 1) {
            state.sections.forEach { section ->
                DropdownMenuItem(
                    section.title,
                    trailing = if (section.key == state.currentKey) Lucide.Check else null,
                    onClick = {
                        open = false
                        onSelect(section.key)
                    },
                )
            }
            Separator(Modifier.padding(vertical = 4.dp))
        }
        if (together) {
            val openTogether = LocalOpenTogether.current
            DropdownMenuItem(
                stringResource(R.string.together_open),
                icon = Lucide.Users,
                onClick = {
                    open = false
                    openTogether()
                },
            )
        }
        if (activity) {
            val openActivity = LocalOpenActivity.current
            DropdownMenuItem(
                stringResource(R.string.activity_open),
                icon = Lucide.Activity,
                onClick = {
                    open = false
                    openActivity()
                },
            )
        }
        val openSettings = LocalOpenSettings.current
        DropdownMenuItem(
            stringResource(R.string.settings),
                icon = Lucide.Settings,
            onClick = {
                open = false
                openSettings()
            },
        )
        DropdownMenuItem(
            stringResource(R.string.action_change_server),
                icon = Lucide.Server,
            onClick = {
                open = false
                onChangeServer()
            },
        )
        DropdownMenuItem(
            stringResource(R.string.action_sign_out),
                icon = Lucide.LogOut,
            onClick = {
                open = false
                leaving = true
            },
        )
    }
}
