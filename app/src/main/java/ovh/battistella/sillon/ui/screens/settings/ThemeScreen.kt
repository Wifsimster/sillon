package ovh.battistella.sillon.ui.screens.settings

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ovh.battistella.sillon.R
import ovh.battistella.sillon.data.settings.SettingsStore
import ovh.battistella.sillon.data.settings.ThemeAccent
import ovh.battistella.sillon.data.settings.ThemeMode
import ovh.battistella.sillon.data.settings.ThemePreferences
import ovh.battistella.sillon.ui.components.Group
import ovh.battistella.sillon.ui.components.SillonMark
import ovh.battistella.sillon.ui.kit.IconButton
import ovh.battistella.sillon.ui.kit.Item
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.Progress
import ovh.battistella.sillon.ui.kit.RadioItem
import ovh.battistella.sillon.ui.kit.Separator
import ovh.battistella.sillon.ui.kit.Switch
import ovh.battistella.sillon.ui.theme.SillonTheme

@HiltViewModel
class ThemeViewModel @Inject constructor(
    private val settings: SettingsStore,
) : ViewModel() {
    val theme = settings.theme.stateIn(viewModelScope, SharingStarted.Eagerly, ThemePreferences())

    fun setMode(value: ThemeMode) {
        viewModelScope.launch { settings.setThemeMode(value) }
    }

    fun setAccent(value: ThemeAccent) {
        viewModelScope.launch { settings.setThemeAccent(value) }
    }

    fun setPureBlack(value: Boolean) {
        viewModelScope.launch { settings.setPureBlack(value) }
    }

    fun setWallpaperColors(value: Boolean) {
        viewModelScope.launch { settings.setWallpaperColors(value) }
    }
}

/** Light or dark, the accent colour, pure black and Material You, with a preview at the top. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeScreen(
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    viewModel: ThemeViewModel = hiltViewModel(),
    /** Material You needs Android 12; tests pass a value to render the page either way. */
    wallpaperAvailable: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
) {
    val theme by viewModel.theme.collectAsStateWithLifecycle()
    val dark = theme.isDark(isSystemInDarkTheme())

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_theme)) },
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
            item { ThemePreview(theme, Modifier.padding(16.dp)) }

            item {
                Group(stringResource(R.string.settings_theme_mode)) {
                    Column(Modifier.selectableGroup()) {
                        ThemeMode.entries.forEach { mode ->
                            Item(
                                title = { Text(stringResource(mode.label)) },
                                media = { RadioItem(selected = theme.mode == mode) },
                                modifier = Modifier.selectable(
                                    selected = theme.mode == mode,
                                    role = Role.RadioButton,
                                    onClick = { viewModel.setMode(mode) },
                                ),
                            )
                        }
                    }
                    Separator()
                    Item(
                        title = { Text(stringResource(R.string.settings_theme_pure_black)) },
                        description = { Text(stringResource(R.string.settings_theme_pure_black_hint)) },
                        actions = { Switch(checked = theme.pureBlack, onCheckedChange = null, enabled = dark) },
                        modifier = Modifier.toggleable(
                            value = theme.pureBlack,
                            enabled = dark,
                            role = Role.Switch,
                            onValueChange = viewModel::setPureBlack,
                        ),
                    )
                }
            }
            item {
                Group(stringResource(R.string.settings_theme_accent)) {
                    if (wallpaperAvailable) {
                        Item(
                            title = { Text(stringResource(R.string.settings_wallpaper_colors)) },
                            description = { Text(stringResource(R.string.settings_wallpaper_colors_hint)) },
                            actions = { Switch(checked = theme.wallpaperColors, onCheckedChange = null) },
                            modifier = Modifier.toggleable(
                                value = theme.wallpaperColors,
                                role = Role.Switch,
                                onValueChange = viewModel::setWallpaperColors,
                            ),
                        )
                        Separator()
                    }
                    val accentsOn = !(wallpaperAvailable && theme.wallpaperColors)
                    AccentSwatches(
                        selected = theme.accent,
                        dark = dark,
                        enabled = accentsOn,
                        onSelect = viewModel::setAccent,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    if (!accentsOn) {
                        Text(
                            stringResource(R.string.settings_theme_accent_wallpaper),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                        )
                    }
                }
            }
        }
    }
}

/** A small now-playing card in the chosen theme: accent, surfaces, switches. */
@Composable
private fun ThemePreview(theme: ThemePreferences, modifier: Modifier = Modifier) {
    SillonTheme(theme) {
        val colors = MaterialTheme.colorScheme
        val description = stringResource(R.string.settings_theme_preview)
        Surface(
            modifier = modifier
                .clearAndSetSemantics { contentDescription = description }
                .fillMaxWidth()
                .border(1.dp, colors.outlineVariant, MaterialTheme.shapes.large),
            shape = MaterialTheme.shapes.large,
            color = colors.background,
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    stringResource(R.string.settings_theme_preview),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(56.dp).clip(MaterialTheme.shapes.small).background(colors.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) {
                        SillonMark(Modifier.size(40.dp), groove = colors.onSurfaceVariant, label = colors.primary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.settings_theme_preview_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            stringResource(R.string.settings_theme_preview_artist),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(colors.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Lucide.Pause, contentDescription = null, tint = colors.onPrimary)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Progress(
                    progress = { 0.4f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(checked = true, onCheckedChange = null)
                    Switch(checked = false, onCheckedChange = null)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentSwatches(
    selected: ThemeAccent,
    dark: Boolean,
    enabled: Boolean,
    onSelect: (ThemeAccent) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth().selectableGroup().alpha(if (enabled) 1f else 0.38f),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = 4,
    ) {
        ThemeAccent.entries.forEach { accent ->
            val name = stringResource(accent.label)
            val isSelected = accent == selected
            val ring by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                label = "ring",
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .selectable(
                        selected = isSelected,
                        enabled = enabled,
                        role = Role.RadioButton,
                        onClick = { onSelect(accent) },
                    )
                    .padding(4.dp),
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .border(2.dp, ring, CircleShape)
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(Color(accent.tones(dark).primary)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(
                            Lucide.Check,
                            contentDescription = null,
                            tint = Color(accent.tones(dark).onPrimary),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
        repeat((4 - ThemeAccent.entries.size % 4) % 4) { Spacer(Modifier.weight(1f)) }
    }
}


internal val ThemeMode.label: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.settings_theme_system
        ThemeMode.LIGHT -> R.string.settings_theme_light
        ThemeMode.DARK -> R.string.settings_theme_dark
    }

internal val ThemeAccent.label: Int
    get() = when (this) {
        ThemeAccent.NEUTRAL -> R.string.accent_neutral
        ThemeAccent.AMBER -> R.string.accent_amber
        ThemeAccent.RUST -> R.string.accent_rust
        ThemeAccent.OLIVE -> R.string.accent_olive
        ThemeAccent.TEAL -> R.string.accent_teal
        ThemeAccent.INDIGO -> R.string.accent_indigo
        ThemeAccent.PLUM -> R.string.accent_plum
    }
