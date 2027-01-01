package ovh.battistella.sillon.ui.screens.together

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.abs
import ovh.battistella.sillon.R
import ovh.battistella.sillon.data.jellyfin.GroupState
import ovh.battistella.sillon.data.jellyfin.SyncPlayGroupInfo
import ovh.battistella.sillon.together.EndReason
import ovh.battistella.sillon.together.MyStatus
import ovh.battistella.sillon.together.TogetherState
import ovh.battistella.sillon.ui.kit.Button
import ovh.battistella.sillon.ui.kit.ButtonVariant
import ovh.battistella.sillon.ui.kit.GroupLabel
import ovh.battistella.sillon.ui.kit.IconButton
import ovh.battistella.sillon.ui.kit.Item
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.Separator
import ovh.battistella.sillon.ui.kit.Spinner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TogetherScreen(
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    viewModel: TogetherViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val available by viewModel.available.collectAsStateWithLifecycle()
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    // No entry point leads here on Plex; a restored back stack or a server change still can.
    LaunchedEffect(available) {
        if (available == false) onBack()
    }
    TogetherContent(
        state = state,
        available = available,
        groups = groups,
        actions = TogetherActions(
            onBack = onBack,
            onRefresh = viewModel::refresh,
            onStart = { viewModel.create(viewModel.deviceName) },
            onJoin = viewModel::join,
            onCancel = viewModel::cancel,
            onLeave = viewModel::leave,
            onDismiss = viewModel::dismiss,
        ),
        contentPadding = contentPadding,
    )
}

class TogetherActions(
    val onBack: () -> Unit,
    val onRefresh: () -> Unit,
    val onStart: () -> Unit,
    val onJoin: (SyncPlayGroupInfo) -> Unit,
    val onCancel: () -> Unit,
    val onLeave: () -> Unit,
    val onDismiss: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TogetherContent(
    state: TogetherState,
    available: Boolean?,
    groups: GroupList,
    actions: TogetherActions,
    contentPadding: PaddingValues,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.together_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Lucide.ArrowLeft, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (available == true && state == TogetherState.Off) {
                        IconButton(onClick = actions.onRefresh) {
                            Icon(Lucide.RefreshCw, stringResource(R.string.together_refresh))
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(top = padding.calculateTopPadding()),
            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp),
        ) {
            when {
                available == null -> Unit
                available == false -> notOnPlex()
                else -> when (val s = state) {
                    TogetherState.Off -> lobby(groups, actions)
                    is TogetherState.Connecting -> connecting(actions.onCancel)
                    is TogetherState.InGroup -> inGroup(s, actions.onLeave)
                    is TogetherState.Ended -> ended(s.reason, actions.onDismiss)
                }
            }
        }
    }
}

private fun LazyListScope.intro() {
    item { Body(stringResource(R.string.together_intro)) }
}

private fun LazyListScope.notOnPlex() {
    intro()
    item {
        Item(
            media = { Icon(Lucide.CloudOff, contentDescription = null) },
            title = { Text(stringResource(R.string.together_plex_title)) },
            description = { Text(stringResource(R.string.together_plex_body)) },
        )
    }
}

private fun LazyListScope.lobby(groups: GroupList, actions: TogetherActions) {
    intro()
    item {
        Button(
            onClick = actions.onStart,
            enabled = groups !is GroupList.Unreachable,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        ) { Text(stringResource(R.string.together_start)) }
    }
    item { Body(stringResource(R.string.together_start_hint), small = true) }
    item { Separator(Modifier.padding(vertical = 8.dp)) }
    item { SectionTitle(stringResource(R.string.together_sessions)) }
    when (groups) {
        GroupList.Loading -> item {
            Spinner(Modifier.padding(16.dp))
        }
        GroupList.Unreachable -> item {
            Item(
                media = { Icon(Lucide.CloudOff, contentDescription = null) },
                title = { Text(stringResource(R.string.together_offline)) },
                actions = { Button(onClick = actions.onRefresh, variant = ButtonVariant.GHOST) { Text(stringResource(R.string.action_retry)) } },
            )
        }
        is GroupList.Loaded -> if (groups.groups.isEmpty()) {
            item { Body(stringResource(R.string.together_no_sessions), small = true) }
        } else {
            items(groups.groups, key = { it.groupId }) { group ->
                Item(
                    media = { Icon(Lucide.Users, contentDescription = null) },
                    title = { Text(group.groupName) },
                    description = {
                        Text(
                            pluralStringResource(R.plurals.together_member_count, group.participants.size, group.participants.size) +
                                " · " + group.participants.joinToString(", "),
                        )
                    },
                    actions = {
                        Button(onClick = { actions.onJoin(group) }, variant = ButtonVariant.OUTLINE) { Text(stringResource(R.string.together_join)) }
                    },
                )
            }
        }
    }
}

private fun LazyListScope.connecting(onCancel: () -> Unit) {
    item {
        Item(
            media = { Spinner(Modifier.size(24.dp)) },
            title = { Text(stringResource(R.string.together_connecting)) },
            description = { Text(stringResource(R.string.together_connecting_hint)) },
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    item {
        Button(onClick = onCancel, modifier = Modifier.fillMaxWidth().padding(16.dp), variant = ButtonVariant.OUTLINE) {
            Text(stringResource(R.string.together_cancel))
        }
    }
}

private fun LazyListScope.inGroup(state: TogetherState.InGroup, onLeave: () -> Unit) {
    item {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                state.groupName,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(groupStateText(state)),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
    if (state.reconnecting) {
        item {
            Item(
                media = { Icon(Lucide.CloudOff, contentDescription = null) },
                title = { Text(stringResource(R.string.together_reconnecting)) },
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }
    }
    item { SectionTitle(stringResource(R.string.together_this_phone)) }
    item {
        Item(
            media = { Icon(Lucide.Smartphone, contentDescription = null) },
            title = { Text(stringResource(statusText(state.me))) },
            description = state.driftMs?.let { drift ->
                @Composable { Text(stringResource(R.string.together_drift, abs(drift))) }
            },
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    item {
        SectionTitle(pluralStringResource(R.plurals.together_member_count, state.members.size, state.members.size))
    }
    items(state.members.withIndex().toList(), key = { (index, name) -> "$index:$name" }) { (_, name) ->
        Item(
            media = { Icon(Lucide.User, contentDescription = null) },
            title = { Text(name) },
            description = { Text(stringResource(memberText(state.groupState))) },
        )
    }
    item { Body(stringResource(R.string.together_members_hint), small = true) }
    item {
        Button(onClick = onLeave, modifier = Modifier.fillMaxWidth().padding(16.dp), variant = ButtonVariant.OUTLINE) {
            Text(stringResource(R.string.together_leave))
        }
    }
}

private fun LazyListScope.ended(reason: EndReason, onDismiss: () -> Unit) {
    item {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                stringResource(endedText(reason)),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
            Button(onClick = onDismiss) { Text(stringResource(R.string.together_ok)) }
        }
    }
}

private fun groupStateText(state: TogetherState.InGroup): Int = when {
    state.queue == null -> R.string.together_group_empty
    else -> when (state.groupState) {
        GroupState.Playing -> R.string.together_group_playing
        GroupState.Paused -> R.string.together_group_paused
        GroupState.Waiting -> R.string.together_group_waiting
        GroupState.Idle -> R.string.together_group_empty
    }
}

private fun memberText(state: GroupState): Int = when (state) {
    GroupState.Playing -> R.string.together_member_playing
    GroupState.Paused, GroupState.Idle -> R.string.together_member_paused
    GroupState.Waiting -> R.string.together_member_waiting
}

private fun statusText(status: MyStatus): Int = when (status) {
    MyStatus.Loading -> R.string.together_me_loading
    MyStatus.Ready -> R.string.together_me_ready
    MyStatus.Playing -> R.string.together_me_in_sync
    MyStatus.Paused -> R.string.together_me_paused
    MyStatus.CatchingUp -> R.string.together_me_catching_up
    MyStatus.CantPlay -> R.string.together_me_cant_play
}

private fun endedText(reason: EndReason): Int = when (reason) {
    EndReason.Left -> R.string.together_ended_left
    EndReason.ConnectionLost -> R.string.together_ended_connection
    EndReason.GroupGone -> R.string.together_ended_gone
    EndReason.AccessDenied -> R.string.together_ended_denied
    EndReason.Failed -> R.string.together_ended_failed
    EndReason.TimedOut -> R.string.together_ended_timed_out
}

@Composable
private fun SectionTitle(text: String) {
    GroupLabel(text, Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp))
}

@Composable
private fun Body(text: String, small: Boolean = false) {
    Text(
        text,
        style = if (small) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
