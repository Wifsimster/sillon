package ovh.battistella.sillon.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import ovh.battistella.sillon.R
import ovh.battistella.sillon.ui.kit.Button
import ovh.battistella.sillon.ui.kit.ButtonVariant
import ovh.battistella.sillon.ui.kit.Dialog

/** Asks before something that can't be undone with one press. */
@Composable
fun ConfirmDialog(title: String, body: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    Dialog(
        title = title,
        onDismiss = onDismiss,
        actions = {
            Button(onClick = onDismiss, variant = ButtonVariant.OUTLINE) { Text(stringResource(R.string.together_cancel)) }
            Button(
                onClick = {
                    onDismiss()
                    onConfirm()
                },
                variant = ButtonVariant.DESTRUCTIVE,
            ) { Text(confirm) }
        },
    ) {
        Text(body)
    }
}
