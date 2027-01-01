package ovh.battistella.sillon.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ovh.battistella.sillon.data.plex.PlexDirectory
import ovh.battistella.sillon.data.session.Session
import ovh.battistella.sillon.data.settings.LoudnessMode
import ovh.battistella.sillon.data.settings.StreamQuality
import ovh.battistella.sillon.data.settings.ThemeAccent
import ovh.battistella.sillon.data.settings.ThemeMode
import ovh.battistella.sillon.data.settings.ThemePreferences
import ovh.battistella.sillon.desktop.discord.DiscordStatus
import ovh.battistella.sillon.desktop.i18n.LocalStrings
import ovh.battistella.sillon.desktop.ui.AppState
import ovh.battistella.sillon.desktop.ui.openPage
import ovh.battistella.sillon.desktop.update.UpdateState
import ovh.battistella.sillon.ui.kit.Button
import ovh.battistella.sillon.ui.kit.ButtonVariant
import ovh.battistella.sillon.ui.kit.Card
import ovh.battistella.sillon.ui.kit.GroupLabel
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.RadioItem
import ovh.battistella.sillon.ui.kit.Select
import ovh.battistella.sillon.ui.kit.Separator
import ovh.battistella.sillon.ui.kit.Spinner
import ovh.battistella.sillon.ui.kit.Switch

@Composable
fun SettingsScreen(app: AppState) {
    val strings = LocalStrings.current
    val graph = app.graph
    val settings = graph.settings
    val scope = rememberCoroutineScope()
    val quality by settings.wifiQuality.collectAsState(StreamQuality.ORIGINAL)
    val loudness by settings.loudness.collectAsState(LoudnessMode.TRACK)
    val skipOneStar by settings.skipOneStar.collectAsState(true)
    val hiddenArtists by settings.hiddenArtists.collectAsState(emptySet())
    val sleeveWear by settings.sleeveWear.collectAsState(true)
    val theme by settings.theme.collectAsState(ThemePreferences())
    val autoUpdate by graph.prefs.autoUpdate.collectAsState(true)
    val update by graph.updater.state.collectAsState()
    val discordOn by graph.prefs.discordPresence.collectAsState(false)
    val discordCovers by graph.prefs.discordCovers.collectAsState(false)
    val discordStatus by graph.discord.status.collectAsState()
    val session by graph.repository.session.collectAsState(null)
    val sectionKey by graph.repository.musicSectionKey.collectAsState(null)
    var sections by remember { mutableStateOf<List<PlexDirectory>>(emptyList()) }
    LaunchedEffect(Unit) { sections = runCatching { graph.repository.musicSections() }.getOrDefault(emptyList()) }
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Column(
            Modifier.widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Section(strings.settingsPlayback) {
                Picker(
                    title = strings.settingsQuality,
                    hint = strings.settingsQualityOriginalHint,
                    options = StreamQuality.entries,
                    selected = quality,
                    label = { option -> option.kbps?.let(strings::settingsQualityKbps) ?: strings.settingsQualityOriginal },
                ) { scope.launch { settings.setWifiQuality(it) } }
                Separator()
                Picker(
                    title = strings.settingsLoudness,
                    hint = strings.settingsLoudnessHint,
                    options = LoudnessMode.entries,
                    selected = loudness,
                    label = { option ->
                        when (option) {
                            LoudnessMode.OFF -> strings.settingsLoudnessOff
                            LoudnessMode.TRACK -> strings.settingsLoudnessTrack
                            LoudnessMode.ALBUM -> strings.settingsLoudnessAlbum
                        }
                    },
                ) { scope.launch { settings.setLoudness(it) } }
                Separator()
                Toggle(strings.settingsSkipOneStar, strings.settingsSkipOneStarHint, skipOneStar) { scope.launch { settings.setSkipOneStar(it) } }
                Separator()
                Entry(strings.settingsHiddenArtists, if (hiddenArtists.isEmpty()) strings.settingsHiddenArtistsNone else strings.settingsHiddenArtistsHint)
                hiddenArtists.sortedBy { it.lowercase() }.forEach { name ->
                    Entry(name) {
                        Button(onClick = { scope.launch { settings.setArtistHidden(name, false) } }, variant = ButtonVariant.OUTLINE) {
                            Text(strings.settingsHiddenArtistRestore)
                        }
                    }
                }
            }
            Section(strings.settingsAppearance) {
                Picker(
                    title = strings.settingsThemeMode,
                    options = ThemeMode.entries,
                    selected = theme.mode,
                    label = { mode ->
                        when (mode) {
                            ThemeMode.SYSTEM -> strings.settingsThemeSystem
                            ThemeMode.LIGHT -> strings.settingsThemeLight
                            ThemeMode.DARK -> strings.settingsThemeDark
                        }
                    },
                ) { scope.launch { settings.setThemeMode(it) } }
                Separator()
                Toggle(strings.settingsThemePureBlack, strings.settingsThemePureBlackHint, theme.pureBlack) {
                    scope.launch { settings.setPureBlack(it) }
                }
                Separator()
                Entry(strings.settingsThemeAccent)
                val dark = theme.isDark(isSystemInDarkTheme())
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                    ThemeAccent.entries.forEach { accent ->
                        AccentSwatch(
                            color = Color(accent.tones(dark).primary),
                            check = Color(accent.tones(dark).onPrimary),
                            name = strings.accentName(accent),
                            selected = theme.accent == accent,
                        ) { scope.launch { settings.setThemeAccent(accent) } }
                    }
                }
                Separator()
                Toggle(strings.settingsSleeveWear, strings.settingsSleeveWearHint, sleeveWear) { scope.launch { settings.setSleeveWear(it) } }
            }
            if (sections.size > 1) {
                Section(strings.settingsLibrary) {
                    val chosen = sectionKey ?: sections.first().key
                    sections.forEach { section ->
                        Choice(selected = section.key == chosen, title = section.title) {
                            scope.launch { graph.repository.selectMusicSection(section.key) }
                        }
                    }
                }
            }
            Section(strings.settingsDiscord) {
                Toggle(strings.settingsDiscordPresence, strings.settingsDiscordPresenceHint, discordOn) {
                    scope.launch { graph.prefs.setDiscordPresence(it) }
                }
                Separator()
                Toggle(strings.settingsDiscordCovers, strings.settingsDiscordCoversHint, discordCovers, enabled = discordOn) {
                    scope.launch { graph.prefs.setDiscordCovers(it) }
                }
                val discordLine = when (discordStatus) {
                    DiscordStatus.LIVE -> strings.discordLive
                    DiscordStatus.WAITING -> strings.discordWaiting
                    DiscordStatus.OFF -> null
                }
                if (discordOn && discordLine != null) {
                    Separator()
                    Text(discordLine, Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Section(strings.settingsAccount) {
                (session as? Session.Ready)?.let { Entry(strings.settingsServer(it.server.name)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    Button(
                        onClick = {
                            graph.playback.stop()
                            graph.scope.launch { graph.repository.changeServer() }
                        },
                        variant = ButtonVariant.OUTLINE,
                    ) { Text(strings.changeServer) }
                    Button(
                        onClick = {
                            graph.playback.stop()
                            graph.scope.launch { graph.repository.signOut() }
                        },
                        variant = ButtonVariant.OUTLINE,
                    ) { Text(strings.signOut) }
                }
            }
            Section(strings.settingsAbout) {
                if (graph.updater.enabled) {
                    val current = update
                    Entry(strings.settingsVersion(graph.version), updateStatus(current)) {
                        when (current) {
                            is UpdateState.Ready -> Button(onClick = app::restartToUpdate) { Text(strings.updateInstall) }
                            is UpdateState.Available -> Button(onClick = { openPage(current.release.pageUrl) }) { Text(strings.updateOpenPage) }
                            else -> {
                                val busy = current is UpdateState.Checking || current is UpdateState.Downloading
                                Button(onClick = graph.updater::retry, enabled = !busy, variant = ButtonVariant.OUTLINE) {
                                    if (busy) {
                                        Spinner(Modifier.size(14.dp))
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text(strings.updateCheckNow)
                                }
                            }
                        }
                    }
                    Separator()
                    Toggle(strings.settingsAutoUpdate, strings.settingsAutoUpdateHint, autoUpdate) { scope.launch { graph.prefs.setAutoUpdate(it) } }
                } else {
                    Entry(strings.settingsVersion(graph.version))
                }
            }
        }
    }
}

@Composable
private fun updateStatus(state: UpdateState): String? {
    val strings = LocalStrings.current
    return when (state) {
        UpdateState.Checking -> strings.updateChecking
        UpdateState.UpToDate -> strings.updateUpToDate
        is UpdateState.Failed -> state.release?.let { strings.updateFailed(it.version) } ?: strings.updateCheckFailed
        is UpdateState.Available -> strings.updateAvailable(state.release.version)
        is UpdateState.Downloading -> strings.updateVersion(state.release.version) + " · " + strings.updateDownloading((state.progress * 100).toInt())
        is UpdateState.Ready -> strings.updateReady(state.release.version)
        is UpdateState.NotInstalled -> strings.updateNotInstalled(state.version)
        UpdateState.Idle -> null
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GroupLabel(title)
        Card(Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun Entry(title: String, hint: String? = null, modifier: Modifier = Modifier, control: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (control != null) {
            Spacer(Modifier.width(16.dp))
            control()
        }
    }
}

@Composable
private fun Toggle(title: String, hint: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Entry(title, hint, Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)) {
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun AccentSwatch(color: Color, check: Color, name: String, selected: Boolean, onClick: () -> Unit) {
    val ring = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(4.dp),
    ) {
        Box(
            Modifier.size(34.dp).border(2.dp, ring, CircleShape).padding(4.dp).clip(CircleShape).background(color),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Lucide.Check, contentDescription = null, tint = check, modifier = Modifier.size(16.dp))
        }
        Text(name, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun <T> Picker(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    hint: String? = null,
    onSelect: (T) -> Unit,
) {
    Entry(title, hint) { Select(options, selected, label, onSelect, Modifier.widthIn(max = 300.dp)) }
}

@Composable
private fun Choice(selected: Boolean, title: String, onClick: () -> Unit) {
    Entry(title, modifier = Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)) { RadioItem(selected = selected) }
}
