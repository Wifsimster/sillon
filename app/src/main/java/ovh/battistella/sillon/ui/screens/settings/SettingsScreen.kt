package ovh.battistella.sillon.ui.screens.settings

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ovh.battistella.sillon.R
import ovh.battistella.sillon.data.repository.PlexRepository
import ovh.battistella.sillon.data.settings.LoudnessMode
import ovh.battistella.sillon.data.settings.SettingsStore
import ovh.battistella.sillon.data.settings.StreamQuality
import ovh.battistella.sillon.data.settings.ThemePreferences
import ovh.battistella.sillon.download.DownloadManager
import ovh.battistella.sillon.ui.components.Group
import ovh.battistella.sillon.ui.kit.Button
import ovh.battistella.sillon.ui.kit.ButtonVariant
import ovh.battistella.sillon.ui.kit.Dialog
import ovh.battistella.sillon.ui.kit.IconButton
import ovh.battistella.sillon.ui.kit.Item
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.RadioItem
import ovh.battistella.sillon.ui.kit.Separator
import ovh.battistella.sillon.ui.kit.Switch
import ovh.battistella.sillon.ui.screens.downloads.DownloadsTotal

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsStore,
    private val downloads: DownloadManager,
    repository: PlexRepository,
) : ViewModel() {
    val downloadsTotal: StateFlow<DownloadsTotal?> = flow {
        val serverId = runCatching { repository.currentServerId() }.getOrNull()
        if (serverId == null) emit(DownloadsTotal.NONE) else emitAll(downloads.observe(serverId).map(DownloadsTotal::of))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val wifiQuality = settings.wifiQuality.stateIn(viewModelScope, SharingStarted.Eagerly, StreamQuality.ORIGINAL)
    val mobileQuality = settings.mobileQuality.stateIn(viewModelScope, SharingStarted.Eagerly, StreamQuality.KBPS_320)
    val downloadWifiOnly = settings.downloadOnWifiOnly.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val loudness = settings.loudness.stateIn(viewModelScope, SharingStarted.Eagerly, LoudnessMode.TRACK)
    val theme = settings.theme.stateIn(viewModelScope, SharingStarted.Eagerly, ThemePreferences())
    val sleeveWear = settings.sleeveWear.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setSleeveWear(value: Boolean) {
        viewModelScope.launch { settings.setSleeveWear(value) }
    }

    val listenBySide = settings.listenBySide.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setListenBySide(value: Boolean) {
        viewModelScope.launch { settings.setListenBySide(value) }
    }

    val skipOneStar = settings.skipOneStar.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setSkipOneStar(value: Boolean) {
        viewModelScope.launch { settings.setSkipOneStar(value) }
    }

    val hiddenArtists = settings.hiddenArtists.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    fun restoreArtist(name: String) {
        viewModelScope.launch { settings.setArtistHidden(name, false) }
    }

    fun setLoudness(value: LoudnessMode) {
        viewModelScope.launch { settings.setLoudness(value) }
    }

    fun setWifiQuality(value: StreamQuality) {
        viewModelScope.launch { settings.setWifiQuality(value) }
    }

    fun setMobileQuality(value: StreamQuality) {
        viewModelScope.launch { settings.setMobileQuality(value) }
    }

    fun setDownloadWifiOnly(value: Boolean) {
        viewModelScope.launch { downloads.setWifiOnly(value) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onDownloads: () -> Unit,
    contentPadding: PaddingValues,
    viewModel: SettingsViewModel = hiltViewModel(),
    /** Opens the theme page: light or dark, accent colour, pure black, Material You. */
    onTheme: () -> Unit = {},
    /** The listening cache settings, shown with the downloads; the app passes [ListeningCacheSection]. */
    listeningCache: @Composable () -> Unit = {},
    updates: (@Composable () -> Unit)? = null,
) {
    val wifiQuality by viewModel.wifiQuality.collectAsStateWithLifecycle()
    val mobileQuality by viewModel.mobileQuality.collectAsStateWithLifecycle()
    val downloadWifiOnly by viewModel.downloadWifiOnly.collectAsStateWithLifecycle()
    val loudness by viewModel.loudness.collectAsStateWithLifecycle()
    val theme by viewModel.theme.collectAsStateWithLifecycle()
    val sleeveWear by viewModel.sleeveWear.collectAsStateWithLifecycle()
    val listenBySide by viewModel.listenBySide.collectAsStateWithLifecycle()
    val skipOneStar by viewModel.skipOneStar.collectAsStateWithLifecycle()
    val hiddenArtists by viewModel.hiddenArtists.collectAsStateWithLifecycle()
    val downloadsTotal by viewModel.downloadsTotal.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Lucide.ArrowLeft, stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(top = padding.calculateTopPadding()),
            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp),
        ) {
            // The downloads come first: they are also the way to the music when there is no connection.
            item {
                Group(stringResource(R.string.library_downloads)) {
                    DownloadsEntry(downloadsTotal, onDownloads)
                    Separator()
                    Item(
                        title = { Text(stringResource(R.string.downloads_wifi_only)) },
                        actions = { Switch(checked = downloadWifiOnly, onCheckedChange = null) },
                        modifier = Modifier.toggleable(
                            value = downloadWifiOnly,
                            role = Role.Switch,
                            onValueChange = viewModel::setDownloadWifiOnly,
                        ),
                    )
                    Separator()
                    listeningCache()
                }
            }
            item {
                Group(stringResource(R.string.settings_playback)) {
                    QualityEntry(stringResource(R.string.settings_quality_wifi), wifiQuality, viewModel::setWifiQuality)
                    Separator()
                    QualityEntry(stringResource(R.string.settings_quality_mobile), mobileQuality, viewModel::setMobileQuality)
                    Separator()
                    ChoiceEntry(
                        title = stringResource(R.string.settings_loudness),
                        hint = stringResource(R.string.settings_loudness_hint),
                        options = LoudnessMode.entries,
                        selected = loudness,
                        label = {
                            stringResource(
                                when (it) {
                                    LoudnessMode.OFF -> R.string.settings_loudness_off
                                    LoudnessMode.TRACK -> R.string.settings_loudness_track
                                    LoudnessMode.ALBUM -> R.string.settings_loudness_album
                                },
                            )
                        },
                        onSelect = viewModel::setLoudness,
                    )
                    Separator()
                    Item(
                        title = { Text(stringResource(R.string.settings_sides)) },
                        description = { Text(stringResource(R.string.settings_sides_hint)) },
                        actions = { Switch(checked = listenBySide, onCheckedChange = null) },
                        modifier = Modifier.toggleable(
                            value = listenBySide,
                            role = Role.Switch,
                            onValueChange = viewModel::setListenBySide,
                        ),
                    )
                    Separator()
                    Item(
                        title = { Text(stringResource(R.string.settings_skip_one_star)) },
                        description = { Text(stringResource(R.string.settings_skip_one_star_hint)) },
                        actions = { Switch(checked = skipOneStar, onCheckedChange = null) },
                        modifier = Modifier.toggleable(
                            value = skipOneStar,
                            role = Role.Switch,
                            onValueChange = viewModel::setSkipOneStar,
                        ),
                    )
                    Separator()
                    Item(
                        title = { Text(stringResource(R.string.settings_hidden_artists)) },
                        description = {
                            Text(
                                stringResource(
                                    if (hiddenArtists.isEmpty()) R.string.settings_hidden_artists_none else R.string.settings_hidden_artists_hint,
                                ),
                            )
                        },
                    )
                    hiddenArtists.sortedBy { it.lowercase() }.forEach { name ->
                        Item(
                            title = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            actions = {
                                Button(onClick = { viewModel.restoreArtist(name) }, variant = ButtonVariant.GHOST) {
                                    Text(stringResource(R.string.settings_hidden_artist_restore))
                                }
                            },
                        )
                    }
                }
            }
            item {
                Group(stringResource(R.string.settings_appearance)) {
                    ThemeEntry(theme, onTheme)
                    Separator()
                    Item(
                        title = { Text(stringResource(R.string.settings_sleeve_wear)) },
                        description = { Text(stringResource(R.string.settings_sleeve_wear_hint)) },
                        actions = { Switch(checked = sleeveWear, onCheckedChange = null) },
                        modifier = Modifier.toggleable(
                            value = sleeveWear,
                            role = Role.Switch,
                            onValueChange = viewModel::setSleeveWear,
                        ),
                    )
                }
            }
            if (updates != null) item { updates() }
        }
    }
}

@Composable
private fun DownloadsEntry(total: DownloadsTotal?, onClick: () -> Unit) {
    val context = LocalContext.current
    Item(
        title = { Text(stringResource(R.string.settings_downloads)) },
        description = {
            Text(
                when {
                    total == null -> ""
                    total.albums == 0 -> stringResource(R.string.settings_downloads_none)
                    else -> pluralStringResource(
                        R.plurals.settings_downloads_summary,
                        total.albums,
                        total.albums,
                        Formatter.formatShortFileSize(context, total.bytes),
                    )
                },
            )
        },
        media = { Icon(Lucide.CircleCheck, contentDescription = null) },
        actions = { Icon(Lucide.ChevronRight, contentDescription = null) },
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

@Composable
private fun ThemeEntry(theme: ThemePreferences, onClick: () -> Unit) {
    val mode = stringResource(theme.mode.label)
    val colours = if (theme.wallpaperColors && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        stringResource(R.string.settings_wallpaper_colors)
    } else {
        stringResource(theme.accent.label)
    }
    Item(
        title = { Text(stringResource(R.string.settings_theme)) },
        description = { Text(stringResource(R.string.settings_theme_summary, mode, colours)) },
        media = { Icon(Lucide.Palette, contentDescription = null) },
        actions = { Icon(Lucide.ChevronRight, contentDescription = null) },
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}


@Composable
private fun <T> ChoiceEntry(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    hint: String? = null,
) {
    var choosing by remember { mutableStateOf(false) }
    Item(
        title = { Text(title) },
        description = { Text(label(selected)) },
        actions = { Icon(Lucide.ChevronRight, contentDescription = null) },
        modifier = Modifier.clickable(role = Role.Button) { choosing = true },
    )
    if (!choosing) return
    Dialog(
        title = title,
        onDismiss = { choosing = false },
        actions = { Button(onClick = { choosing = false }, variant = ButtonVariant.OUTLINE) { Text(stringResource(R.string.together_cancel)) } },
    ) {
        Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
            if (hint != null) Text(hint, Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyMedium)
            options.forEach { option ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(selected = option == selected, role = Role.RadioButton) {
                            choosing = false
                            onSelect(option)
                        },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioItem(selected = option == selected)
                    Text(label(option), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun QualityEntry(title: String, selected: StreamQuality, onSelect: (StreamQuality) -> Unit) {
    ChoiceEntry(
        title = title,
        options = StreamQuality.entries,
        selected = selected,
        label = { quality ->
            quality.kbps?.let { stringResource(R.string.settings_quality_kbps, it) } ?: stringResource(R.string.settings_quality_original)
        },
        onSelect = onSelect,
        hint = stringResource(R.string.settings_quality_original_hint),
    )
}
