package ovh.battistella.sillon.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextOverflow

/** The page's name in the top bar, once the large one has scrolled away. */
@Composable
fun ScrolledTitle(text: String, shown: Boolean) {
    AnimatedVisibility(shown, enter = fadeIn(), exit = fadeOut()) {
        Text(text, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
