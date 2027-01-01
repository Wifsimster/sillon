package ovh.battistella.sillon.desktop.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.awt.Desktop
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ovh.battistella.sillon.desktop.i18n.LocalStrings
import ovh.battistella.sillon.desktop.i18n.Strings
import ovh.battistella.sillon.desktop.update.Changelog
import ovh.battistella.sillon.desktop.update.Release
import ovh.battistella.sillon.desktop.update.UpdateState
import ovh.battistella.sillon.ui.kit.Button
import ovh.battistella.sillon.ui.kit.ButtonVariant
import ovh.battistella.sillon.ui.kit.Card
import ovh.battistella.sillon.ui.kit.CutGroove
import ovh.battistella.sillon.ui.kit.Dialog
import ovh.battistella.sillon.ui.kit.IconButton
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.Progress

internal fun openPage(url: String) {
    runCatching { Desktop.getDesktop().browse(URI(url)) }
}

internal data class UpdateNotice(
    val kind: Kind,
    val version: String,
    val title: String,
    val text: String,
    val progress: Float? = null,
    val release: Release? = null,
    val pageUrl: String? = null,
) {
    enum class Kind { DOWNLOADING, READY, AVAILABLE, FAILED, INSTALLED }

    val icon: ImageVector
        get() = when (kind) {
            Kind.FAILED -> Lucide.CircleAlert
            Kind.INSTALLED -> Lucide.Check
            else -> Lucide.CircleArrowDown
        }
}

internal fun updateNotice(state: UpdateState, installed: Release?, restartFailed: Boolean, strings: Strings): UpdateNotice? {
    fun name(release: Release) = strings.updateVersion(release.version)
    return when (state) {
        is UpdateState.Ready -> if (restartFailed) {
            UpdateNotice(UpdateNotice.Kind.FAILED, state.release.version, name(state.release), strings.updateInstallFailed, release = state.release, pageUrl = state.release.pageUrl)
        } else {
            UpdateNotice(UpdateNotice.Kind.READY, state.release.version, strings.updateReadyTitle, strings.updateReady(state.release.version), release = state.release)
        }
        is UpdateState.Downloading -> if (state.quiet) {
            null
        } else {
            UpdateNotice(
                UpdateNotice.Kind.DOWNLOADING, state.release.version, name(state.release),
                strings.updateDownloading((state.progress * 100).toInt()), progress = state.progress, release = state.release,
            )
        }
        is UpdateState.Available ->
            UpdateNotice(UpdateNotice.Kind.AVAILABLE, state.release.version, name(state.release), strings.updateAvailable(state.release.version), release = state.release, pageUrl = state.release.pageUrl)
        is UpdateState.Failed -> state.release?.let {
            UpdateNotice(UpdateNotice.Kind.FAILED, it.version, name(it), strings.updateFailed(it.version), pageUrl = it.pageUrl)
        }
        is UpdateState.NotInstalled ->
            UpdateNotice(UpdateNotice.Kind.FAILED, state.version, strings.updateVersion(state.version), strings.updateNotInstalled(state.version), pageUrl = state.pageUrl)
        UpdateState.Idle, UpdateState.Checking, UpdateState.UpToDate -> installed?.let {
            UpdateNotice(UpdateNotice.Kind.INSTALLED, it.version, strings.updateInstalledTitle(it.version), strings.updateInstalledHint, release = it)
        }
    }
}

@Composable
fun UpdateCard(app: AppState, modifier: Modifier = Modifier) {
    val strings = LocalStrings.current
    val updater = app.graph.updater
    val state by updater.state.collectAsState()
    val installed by updater.whatsNew.collectAsState()
    val notice = updateNotice(state, installed, app.restartFailed, strings)
    var last by remember { mutableStateOf(notice) }
    if (notice != null) last = notice
    var notes by remember { mutableStateOf<Release?>(null) }

    AnimatedVisibility(
        visible = notice != null,
        modifier = modifier,
        enter = expandVertically(tween(320)) + fadeIn(tween(320, delayMillis = 80)),
        exit = shrinkVertically(tween(220)) + fadeOut(tween(140)),
    ) {
        last?.let { shown ->
            UpdateNoticeCard(
                shown,
                onDismiss = { if (shown.kind == UpdateNotice.Kind.INSTALLED) updater.dismissWhatsNew() else updater.later() },
                onRestart = app::restartToUpdate,
                onRetry = updater::retry,
                onNotes = { notes = shown.release },
            )
        }
    }
    notes?.let { shown ->
        val fresh = installed?.version == shown.version
        val ready = state is UpdateState.Ready && !app.restartFailed
        NotesDialog(
            release = shown,
            onDismiss = {
                notes = null
                if (fresh) updater.dismissWhatsNew()
            },
            confirm = if (ready) strings.updateInstall to { notes = null; app.restartToUpdate() } else null,
            skip = if (fresh) null else strings.updateSkip to { notes = null; updater.skip() },
        )
    }
}

@Composable
internal fun UpdateNoticeCard(
    notice: UpdateNotice,
    onDismiss: () -> Unit,
    onRestart: () -> Unit,
    onRetry: () -> Unit,
    onNotes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    Card(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
        AnimatedContent(
            targetState = notice,
            contentKey = { it.kind },
            transitionSpec = { fadeIn(tween(220, delayMillis = 90)) togetherWith fadeOut(tween(90)) using SizeTransform() },
        ) { shown ->
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        shown.icon, null, Modifier.padding(top = 2.dp).size(16.dp),
                        tint = if (shown.kind == UpdateNotice.Kind.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                    Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(shown.title, style = MaterialTheme.typography.titleSmall)
                        Text(shown.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (shown.kind != UpdateNotice.Kind.DOWNLOADING) {
                        IconButton(onClick = onDismiss, Modifier.size(24.dp)) {
                            Icon(Lucide.X, if (shown.kind == UpdateNotice.Kind.INSTALLED) strings.close else strings.updateLater, Modifier.size(14.dp))
                        }
                    }
                }
                when (shown.kind) {
                    UpdateNotice.Kind.DOWNLOADING -> {
                        val progress by animateFloatAsState(shown.progress ?: 0f, tween(400, easing = LinearEasing))
                        Progress({ progress })
                    }
                    UpdateNotice.Kind.READY -> Action(strings.updateInstall, onRestart)
                    UpdateNotice.Kind.AVAILABLE -> Action(strings.updateOpenPage, { shown.pageUrl?.let(::openPage) })
                    UpdateNotice.Kind.FAILED -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (shown.release == null) Action(strings.retry, onRetry, Modifier.weight(1f), ButtonVariant.OUTLINE)
                        Action(strings.updateOpenPageShort, { shown.pageUrl?.let(::openPage) }, Modifier.weight(1f), ButtonVariant.OUTLINE)
                    }
                    UpdateNotice.Kind.INSTALLED -> Unit
                }
                if (shown.release != null && shown.kind != UpdateNotice.Kind.DOWNLOADING && shown.kind != UpdateNotice.Kind.FAILED) {
                    Action(strings.updateWhatsNew, onNotes, variant = if (shown.kind == UpdateNotice.Kind.INSTALLED) ButtonVariant.OUTLINE else ButtonVariant.GHOST)
                }
            }
        }
    }
}

@Composable
private fun Action(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, variant: ButtonVariant = ButtonVariant.DEFAULT) {
    Button(onClick, modifier.fillMaxWidth(), variant = variant) { Text(text, maxLines = 1) }
}

@Composable
fun UpdateCurtain(app: AppState) {
    val version = app.restarting
    var last by remember { mutableStateOf("") }
    if (version != null) last = version
    AnimatedVisibility(version != null, enter = fadeIn(tween(260)), exit = fadeOut(tween(180))) {
        UpdateCurtainFrame(last, turn = rememberTurn(), Modifier.pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } })
    }
    val scope = rememberCoroutineScope()
    LaunchedEffect(version) {
        if (version == null) return@LaunchedEffect
        delay(CURTAIN_MS)
        scope.launch {
            val started = withContext(Dispatchers.IO) { app.graph.updater.install() }
            if (started) app.exit() else app.restartNotStarted()
        }
    }
}

@Composable
private fun rememberTurn(): () -> Float {
    val turn = rememberInfiniteTransition().animateFloat(0f, 360f, infiniteRepeatable(tween(1_800, easing = LinearEasing), RepeatMode.Restart))
    return { turn.value }
}

@Composable
internal fun UpdateCurtainFrame(version: String, turn: () -> Float, modifier: Modifier = Modifier) {
    val strings = LocalStrings.current
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        Column(
            Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CutGroove({ 1f }, Modifier.padding(bottom = 18.dp).size(72.dp), turn = turn)
            Text(strings.updateRestarting(version), style = MaterialTheme.typography.titleMedium)
            Text(strings.updateRestartingHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private const val CURTAIN_MS = 900L

@Composable
private fun NotesDialog(release: Release, onDismiss: () -> Unit, confirm: Pair<String, () -> Unit>?, skip: Pair<String, () -> Unit>?) {
    val strings = LocalStrings.current
    val sections = remember(release) { Changelog.parse(release.notes) }
    Dialog(
        title = strings.updateNotesTitle(release.version),
        onDismiss = onDismiss,
        actions = {
            if (skip != null) Button(onClick = skip.second, variant = ButtonVariant.GHOST) { Text(skip.first) }
            Button(onClick = onDismiss, variant = ButtonVariant.OUTLINE) { Text(strings.close) }
            if (confirm != null) Button(onClick = confirm.second) { Text(confirm.first) }
        },
    ) {
        Column(
            Modifier.widthIn(min = 360.dp).heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (sections.isEmpty()) Text(strings.updateNoNotes)
            sections.forEach { section ->
                section.title?.let {
                    Text(
                        strings.changelogTitle(it),
                        Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                section.items.forEach { item ->
                    Row {
                        Text("•")
                        Spacer(Modifier.width(8.dp))
                        Text(item)
                    }
                }
            }
        }
    }
}
