package ovh.battistella.sillon.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ovh.battistella.sillon.desktop.i18n.LocalStrings

@Composable
fun ResumedBanner(app: AppState) {
    val strings = LocalStrings.current
    val playback = app.graph.playback
    val resumed by playback.resumed.collectAsState()
    val shown = resumed ?: return
    val tint = MaterialTheme.colorScheme.onSecondaryContainer
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer).padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Filled.Devices, null, Modifier.size(20.dp), tint = tint)
        Text(
            shown.deviceName.takeIf { it.isNotBlank() }?.let(strings::resumedFrom) ?: strings.resumedFromElsewhere,
            Modifier.weight(1f),
            color = tint,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        TextButton(onClick = playback::undoResume) { Text(strings.resumeUndo) }
        IconButton(onClick = playback::dismissResume) { Icon(Icons.Filled.Close, strings.close, tint = tint) }
    }
}
