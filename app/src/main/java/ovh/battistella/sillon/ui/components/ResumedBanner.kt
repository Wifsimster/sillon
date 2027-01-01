package ovh.battistella.sillon.ui.components

import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import ovh.battistella.sillon.R
import ovh.battistella.sillon.ui.kit.Alert
import ovh.battistella.sillon.ui.kit.Button
import ovh.battistella.sillon.ui.kit.ButtonVariant
import ovh.battistella.sillon.ui.kit.IconButton
import ovh.battistella.sillon.ui.kit.Lucide

@Composable
fun ResumedBanner(
    deviceName: String,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val undoDescription = stringResource(R.string.continuity_undo_description, deviceName)
    Alert(
        stringResource(R.string.continuity_resumed_from, deviceName),
        modifier.semantics { liveRegion = LiveRegionMode.Polite },
        icon = Lucide.MonitorSmartphone,
        maxLines = 2,
    ) {
        Button(
            onClick = onUndo,
            modifier = Modifier.semantics { contentDescription = undoDescription },
            variant = ButtonVariant.OUTLINE,
        ) {
            Text(stringResource(R.string.continuity_undo))
        }
        IconButton(onClick = onDismiss) {
            Icon(Lucide.X, contentDescription = stringResource(R.string.continuity_dismiss))
        }
    }
}
