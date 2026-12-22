package ovh.battistella.sillon.ui.screens.library

import android.app.Application
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ovh.battistella.sillon.ui.components.Load
import ovh.battistella.sillon.ui.theme.SillonTheme

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en-w411dp-h1600dp-xhdpi")
class RepeatedTrackTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `a playlist holding a track twice opens, and each of the two plays from its own place`() {
        val tracks = listOf("a", "b", "a").mapIndexed { i, key -> TrackUi(key, i + 1, "Track $key", null, 1_000L) }
        val played = mutableListOf<Pair<String?, Int>>()
        compose.setContent {
            SillonTheme(darkTheme = false) {
                TrackCollectionScreen(
                    state = Load.Ready(AlbumUi("Loop", null, null, null, tracks)),
                    nowPlayingKey = null,
                    onBack = {},
                    onRetry = {},
                    onPlay = { played += it to 0 },
                    onShuffle = {},
                    contentPadding = PaddingValues(),
                    onPlayAgain = { key, earlier -> played += key to earlier },
                )
            }
        }

        val rows = compose.onAllNodesWithText("Track a")
        rows[0].performClick()
        rows[1].performClick()

        assertEquals(listOf<Pair<String?, Int>>("a" to 0, "a" to 1), played)
    }
}
