package ovh.battistella.sillon.ui.screens.update

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ovh.battistella.sillon.R
import ovh.battistella.sillon.data.settings.SettingsStore
import ovh.battistella.sillon.ui.components.Group
import ovh.battistella.sillon.ui.kit.Button
import ovh.battistella.sillon.ui.kit.ButtonVariant
import ovh.battistella.sillon.ui.kit.Card
import ovh.battistella.sillon.ui.kit.IconButton
import ovh.battistella.sillon.ui.kit.Item
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.Progress
import ovh.battistella.sillon.ui.kit.Separator
import ovh.battistella.sillon.ui.kit.Switch
import ovh.battistella.sillon.ui.share.CardFiles
import ovh.battistella.sillon.update.AppUpdate
import ovh.battistella.sillon.update.AppUpdater
import java.io.File
import javax.inject.Inject

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val updater: AppUpdater,
    private val settings: SettingsStore,
) : ViewModel() {
    val enabled = updater.enabled
    val version = updater.currentVersion
    val state = updater.state
    val downloaded = updater.downloaded
    val notice = updater.notice.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val notices = settings.updateNotices.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun foreground() = updater.foreground()
    fun checkNow() = updater.checkNow()
    fun download() = updater.download()
    fun dismiss() = updater.dismiss()

    fun setNotices(value: Boolean) {
        viewModelScope.launch {
            settings.setUpdateNotices(value)
            if (value) updater.foreground()
        }
    }
}

@Composable
fun UpdateWatch(viewModel: UpdateViewModel) {
    val context = LocalContext.current
    LifecycleStartEffect(viewModel) {
        viewModel.foreground()
        onStopOrDispose { }
    }
    LaunchedEffect(viewModel) {
        viewModel.downloaded.collect { openInstaller(context, it) }
    }
}

private fun openInstaller(context: Context, file: File) {
    val opened = runCatching {
        val uri = FileProvider.getUriForFile(context, CardFiles.AUTHORITY, file)
        context.startActivity(installIntent(uri))
    }.isSuccess
    if (!opened) Toast.makeText(context, R.string.update_install_failed, Toast.LENGTH_LONG).show()
}

internal fun installIntent(uri: Uri): Intent = Intent(Intent.ACTION_VIEW).apply {
    setDataAndType(uri, "application/vnd.android.package-archive")
    clipData = ClipData.newRawUri(null, uri)
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
}

@Composable
fun UpdateCard(update: AppUpdate.Found, onDownload: () -> Unit, modifier: Modifier = Modifier, onDismiss: (() -> Unit)? = null) {
    val context = LocalContext.current
    val version = update.release.version
    Card(modifier.fillMaxWidth()) {
        Row(
            Modifier.heightIn(min = if (onDismiss != null) 52.dp else 0.dp).padding(start = 16.dp, end = if (onDismiss != null) 4.dp else 16.dp, top = if (onDismiss != null) 4.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                if (update is AppUpdate.Failed) Lucide.CircleAlert else Lucide.CircleArrowDown,
                contentDescription = null,
                tint = if (update is AppUpdate.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(if (update is AppUpdate.Ready) R.string.update_ready else R.string.update_available, version),
                Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleSmall,
            )
            if (onDismiss != null && update !is AppUpdate.Downloading) {
                IconButton(onClick = onDismiss) { Icon(Lucide.X, stringResource(R.string.update_dismiss)) }
            }
        }
        Column(
            Modifier.padding(start = 16.dp, end = 16.dp, top = if (onDismiss != null) 0.dp else 8.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val detail = when (update) {
                is AppUpdate.Downloading -> stringResource(R.string.update_downloading, (update.progress * 100).toInt())
                is AppUpdate.Ready -> stringResource(R.string.update_ready_hint)
                is AppUpdate.Failed -> stringResource(R.string.update_failed)
                is AppUpdate.Available -> stringResource(
                    R.string.update_available_hint,
                    Formatter.formatShortFileSize(context, update.release.installerSize),
                )
            }
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (update is AppUpdate.Downloading) {
                Progress(progress = { update.progress }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { if (update is AppUpdate.Ready) openInstaller(context, update.file) else onDownload() }) {
                        Text(
                            stringResource(
                                when (update) {
                                    is AppUpdate.Ready -> R.string.update_install
                                    is AppUpdate.Failed -> R.string.action_retry
                                    else -> R.string.update_download
                                },
                            ),
                        )
                    }
                    if (update.release.pageUrl.startsWith("https://")) {
                        Button(
                            onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.release.pageUrl))) }
                            },
                            variant = ButtonVariant.GHOST,
                        ) { Text(stringResource(R.string.update_notes)) }
                    }
                }
            }
        }
    }
}

@Composable
fun UpdatesSection(viewModel: UpdateViewModel) {
    if (!viewModel.enabled) return
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notices by viewModel.notices.collectAsStateWithLifecycle()
    UpdatesSettings(viewModel.version, state, notices, viewModel::checkNow, viewModel::download, viewModel::setNotices)
}

@Composable
fun UpdatesSettings(
    version: String,
    state: AppUpdate,
    notices: Boolean,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onNotices: (Boolean) -> Unit,
) {
    Group(stringResource(R.string.settings_updates)) {
        Item(
            title = { Text(stringResource(R.string.update_version, version)) },
            description = when (state) {
                AppUpdate.Checking -> R.string.update_checking
                AppUpdate.UpToDate -> R.string.update_up_to_date
                AppUpdate.CheckFailed -> R.string.update_check_failed
                else -> null
            }?.let { text -> { Text(stringResource(text)) } },
            actions = if (state is AppUpdate.Found) {
                null
            } else {
                {
                    Button(onClick = onCheck, enabled = state != AppUpdate.Checking, variant = ButtonVariant.OUTLINE) {
                        Text(stringResource(R.string.update_check))
                    }
                }
            },
        )
        Separator()
        Item(
            title = { Text(stringResource(R.string.settings_update_notices)) },
            description = { Text(stringResource(R.string.settings_update_notices_hint)) },
            actions = { Switch(checked = notices, onCheckedChange = null) },
            modifier = Modifier.toggleable(value = notices, role = Role.Switch, onValueChange = onNotices),
        )
    }
    if (state is AppUpdate.Found) UpdateCard(state, onDownload, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
}
