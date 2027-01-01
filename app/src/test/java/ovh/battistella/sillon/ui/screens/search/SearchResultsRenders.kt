package ovh.battistella.sillon.ui.screens.search

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ovh.battistella.sillon.data.search.SearchEntry
import ovh.battistella.sillon.data.search.SearchIndex
import ovh.battistella.sillon.data.search.SearchKind
import ovh.battistella.sillon.data.search.SearchPage
import ovh.battistella.sillon.ui.kit.Input
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.Startup
import ovh.battistella.sillon.ui.search.RecentSearches
import ovh.battistella.sillon.ui.search.SearchFilters
import ovh.battistella.sillon.ui.search.SearchResults
import ovh.battistella.sillon.ui.theme.Fraunces
import ovh.battistella.sillon.ui.theme.SillonTheme

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class SearchResultsRenders {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(RegisterActivity()).around(compose)

    private val out = File("build/search-results-renders").apply { mkdirs() }
    private val opened = mutableListOf<String>()

    private val index = SearchIndex(
        listOf(SearchEntry(SearchKind.ARTIST, "x", "Blue Velours", count = 7), SearchEntry(SearchKind.ARTIST, "y", "Bluebird Trio", count = 2)) +
            listOf("Blue Hour", "Kind of Blue", "Deep Blue Something", "Bluebirds", "True Blue", "Almost Blue").mapIndexed { i, t ->
                SearchEntry(SearchKind.ALBUM, "a$i", t, "Demo Artist ${i + 1}")
            } +
            listOf("Blue in Green", "Blue Monday").mapIndexed { i, t -> SearchEntry(SearchKind.TRACK, "t$i", t, "Demo Artist · Blue Hour") } +
            listOf(SearchEntry(SearchKind.PLAYLIST, "p", "Blue mornings", count = 42), SearchEntry(SearchKind.GENRE, "blues", "Blues", count = 18)),
    )

    private fun show(page: SearchPage, dark: Boolean = false) = compose.setContent {
        SillonTheme(darkTheme = dark) {
            Surface(Modifier.fillMaxSize()) {
                var filter by remember { mutableStateOf<SearchKind?>(null) }
                val words = searchWords()
                Column {
                    Input(page.query, {}, Modifier.fillMaxWidth().padding(16.dp), icon = Lucide.Search)
                    SearchFilters(page, filter, words, { filter = it })
                    SearchResults(
                        page, filter, words,
                        onFilter = { filter = it },
                        onOpen = { opened += it.entry.key },
                        onPlay = { opened += "play ${it.entry.key}" },
                        onRetry = { opened += "retry" },
                        art = { hit, modifier ->
                            Box(modifier.clip(if (hit.entry.kind == SearchKind.ARTIST) CircleShape else RectangleShape).background(Color(0xFF8899AA)))
                        },
                    )
                }
            }
        }
    }

    private fun save(name: String) {
        compose.activity.runOnUiThread {
            val view = compose.activity.window.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(image))
            File(out, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun `renders in light`() {
        show(SearchPage("blue", index.find("blue")))
        save("all-light")
    }

    @Test
    fun `renders in dark`() {
        show(SearchPage("blue", index.find("blue")), dark = true)
        save("all-dark")
    }

    @Test
    fun `showing all of a kind selects its filter, and a row opens`() {
        show(SearchPage("blue", index.find("blue")))
        compose.onNodeWithText("Show all").performClick()
        compose.onAllNodesWithText("Albums").onFirst().assertIsSelected()
        save("albums-light")
        compose.onNodeWithText("Almost Blue").performClick()
        assertEquals(listOf("a5"), opened)
    }

    @Test
    fun `a server that fails leaves the library's answers and a way to retry`() {
        show(SearchPage("blue", index.find("blue"), failure = "timeout"))
        save("partial-light")
        compose.onNodeWithText("Retry").performClick()
        compose.onAllNodesWithText("Blue Velours").onFirst().assertIsDisplayed()
        assertEquals(listOf("retry"), opened)
    }

    @Test
    fun `finding nothing says what to try`() {
        show(SearchPage("zzz"))
        save("nothing-light")
        compose.onNodeWithText("Nothing found for “zzz”.").assertIsDisplayed()
    }

    @Test
    fun `past searches come back with a press and can be forgotten`() {
        compose.setContent {
            SillonTheme(darkTheme = false) {
                Surface { RecentSearches(listOf("blue", "jazz"), searchWords(), { opened += it }, { opened += "forget $it" }, { opened += "clear" }) }
            }
        }
        compose.onNodeWithText("jazz").performClick()
        compose.onNodeWithContentDescription("Forget “blue”").performClick()
        compose.onNodeWithText("Clear").performClick()
        assertEquals(listOf("jazz", "forget blue", "clear"), opened)
    }

    @Test
    fun `the opening leaves the app usable, and a press skips it`() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            SillonTheme(darkTheme = false) {
                Startup(play = true, name = Fraunces, modifier = Modifier.testTag("startup")) { Text("Home", Modifier.padding(40.dp)) }
            }
        }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Home").assertExists()
        save("startup")
        compose.onNodeWithTag("startup").performClick()
        compose.mainClock.advanceTimeBy(350)
        save("startup-skipped")
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        save("startup-done")
    }

    private class RegisterActivity : TestWatcher() {
        override fun starting(description: Description) {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    private companion object {
        const val ROOT = "root"
    }
}
