package ovh.battistella.sillon.ui.screens.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ovh.battistella.sillon.R
import ovh.battistella.sillon.sonos.Output
import ovh.battistella.sillon.sonos.OutputNotice
import ovh.battistella.sillon.sonos.SonosGrouping
import ovh.battistella.sillon.sonos.SonosZone
import ovh.battistella.sillon.ui.kit.Alert
import ovh.battistella.sillon.ui.kit.Button
import ovh.battistella.sillon.ui.kit.ButtonVariant
import ovh.battistella.sillon.ui.kit.Checkbox
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.Separator
import ovh.battistella.sillon.ui.kit.Spinner

/** "Play on…": this phone, or one or more Sonos rooms found on the Wi-Fi, played together. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OutputSheet(onDismiss: () -> Unit, viewModel: OutputViewModel = hiltViewModel()) {
    val output by viewModel.output.collectAsStateWithLifecycle()
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val scanning by viewModel.scanning.collectAsStateWithLifecycle()
    val block by viewModel.block.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.scan() }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        OutputSheetContent(
            output = output,
            rooms = remember(groups) { SonosGrouping.rooms(groups) },
            scanning = scanning,
            block = block,
            reducedMotion = rememberReducedMotion(),
            onPhone = {
                viewModel.backToPhone()
                onDismiss()
            },
            onPlay = { rooms ->
                viewModel.playOn(rooms)
                onDismiss()
            },
            onRescan = viewModel::scan,
        )
    }
}

@Composable
fun OutputSheetContent(
    output: Output,
    rooms: List<SonosZone>,
    scanning: Boolean,
    block: OutputBlock?,
    reducedMotion: Boolean,
    onPhone: () -> Unit,
    onPlay: (List<SonosZone>) -> Unit,
    onRescan: () -> Unit,
    initiallyPicked: Set<String>? = null,
) {
    val group = when (output) {
        is Output.OnSonos -> output.group
        is Output.Connecting -> output.group
        Output.Phone -> null
    }
    val playing = group?.members.orEmpty().map { it.uuid }.toSet()
    var picked by remember(playing) { mutableStateOf(initiallyPicked ?: playing) }
    val chosen = rooms.filter { it.uuid in picked }
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = 16.dp),
    ) {
        Text(
            stringResource(R.string.output_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        PhoneRow(selected = group == null, onClick = onPhone)
        if (rooms.isNotEmpty()) {
            Text(
                stringResource(R.string.output_pick_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 4.dp),
            )
        }
        rooms.forEach { room ->
            RoomRow(
                title = room.name,
                detail = when {
                    room.uuid !in playing -> null
                    output is Output.Connecting -> stringResource(R.string.output_connecting_short)
                    else -> stringResource(R.string.output_room_playing)
                },
                checked = room.uuid in picked,
                enabled = block == null,
                onToggle = { on -> picked = if (on) picked + room.uuid else picked - room.uuid },
            )
        }
        if (rooms.isNotEmpty()) {
            Button(
                onClick = { onPlay(chosen) },
                enabled = block == null && chosen.isNotEmpty() && chosen.map { it.uuid }.toSet() != playing,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .heightIn(min = 48.dp),
            ) {
                Icon(
                    Lucide.Speaker,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(pluralStringResource(R.plurals.output_play_rooms, chosen.size.coerceAtLeast(1), chosen.size.coerceAtLeast(1)))
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                scanning -> {
                    if (!reducedMotion) Spinner(Modifier.size(20.dp))
                    Text(stringResource(R.string.output_searching), style = MaterialTheme.typography.bodyMedium)
                }
                rooms.isEmpty() -> Text(
                    stringResource(R.string.output_none),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                else -> Spacer(Modifier.weight(1f))
            }
            if (!scanning) Button(onClick = onRescan, variant = ButtonVariant.GHOST) { Text(stringResource(R.string.output_rescan)) }
        }
        block?.let {
            Text(
                stringResource(
                    when (it) {
                        OutputBlock.NOTHING_PLAYING -> R.string.output_block_nothing
                        OutputBlock.TOGETHER -> R.string.output_block_together
                        OutputBlock.MYSTERY -> R.string.output_block_mystery
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
        }
        Separator(Modifier.padding(vertical = 8.dp))
        Text(
            stringResource(R.string.output_sonos_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}

@Composable
private fun PhoneRow(selected: Boolean, onClick: () -> Unit) {
    val state = stringResource(if (selected) R.string.output_selected else R.string.output_not_selected)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { stateDescription = state }
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        Icon(Lucide.Smartphone, contentDescription = null, tint = tint)
        Text(
            stringResource(R.string.output_phone),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        if (selected) Icon(Lucide.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun RoomRow(title: String, detail: String?, checked: Boolean, enabled: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onToggle)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val tint = when {
            !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            checked -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        Icon(Lucide.Speaker, contentDescription = null, tint = tint)
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else tint,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            detail?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Checkbox(checked = checked, enabled = enabled)
    }
}

/** Under the player's header: where the music plays, or what just happened to the output. */
@Composable
fun OutputBanner(output: Output, notice: OutputNotice?, onOpen: () -> Unit, onNoticeSeen: () -> Unit) {
    val text = when {
        notice != null -> stringResource(noticeText(notice))
        output is Output.OnSonos -> stringResource(R.string.output_playing_on, output.group.name)
        output is Output.Connecting -> stringResource(R.string.output_connecting, output.group.name)
        else -> return
    }
    Alert(
        text,
        Modifier.clip(MaterialTheme.shapes.medium)
            .then(if (notice == null) Modifier.clickable(onClick = onOpen) else Modifier)
            .semantics { liveRegion = LiveRegionMode.Polite },
        icon = Lucide.Speaker,
        actions = if (notice != null) {
            { Button(onClick = onNoticeSeen, variant = ButtonVariant.GHOST) { Text(stringResource(R.string.output_notice_ok)) } }
        } else {
            null
        },
    )
}

private fun noticeText(notice: OutputNotice): Int = when (notice) {
    OutputNotice.UNREACHABLE -> R.string.output_notice_unreachable
    OutputNotice.COULD_NOT_PLAY -> R.string.output_notice_could_not_play
    OutputNotice.TAKEN_OVER -> R.string.output_notice_taken_over
    OutputNotice.FAILED -> R.string.output_notice_failed
    OutputNotice.PLEX_TOKEN_REFUSED -> R.string.output_notice_plex_token
    OutputNotice.JELLYFIN_TOKEN_REFUSED -> R.string.output_notice_jellyfin_token
    OutputNotice.MYSTERY_ON_PHONE -> R.string.output_notice_mystery
    OutputNotice.MYSTERY_NOT_ADDED -> R.string.output_notice_mystery_not_added
    OutputNotice.TOGETHER_ON_PHONE -> R.string.output_notice_together
}
