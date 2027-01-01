package ovh.battistella.sillon.desktop.ui

import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import ovh.battistella.sillon.desktop.i18n.LocalStrings
import ovh.battistella.sillon.ui.kit.Alert
import ovh.battistella.sillon.ui.kit.Button
import ovh.battistella.sillon.ui.kit.ButtonVariant
import ovh.battistella.sillon.ui.kit.IconButton
import ovh.battistella.sillon.ui.kit.Lucide

@Composable
fun ResumedBanner(app: AppState) {
    val strings = LocalStrings.current
    val playback = app.graph.playback
    val resumed by playback.resumed.collectAsState()
    val shown = resumed ?: return
    Alert(
        shown.deviceName.takeIf { it.isNotBlank() }?.let(strings::resumedFrom) ?: strings.resumedFromElsewhere,
        BannerPadding,
        icon = Lucide.MonitorSmartphone,
        maxLines = 1,
    ) {
        Button(onClick = playback::undoResume, variant = ButtonVariant.GHOST) { Text(strings.resumeUndo) }
        IconButton(onClick = playback::dismissResume) { Icon(Lucide.X, strings.close) }
    }
}
