package ovh.battistella.sillon.playback

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

class ShuffleOrderTest {
    private fun next(before: String, order: String, now: String, current: Char): String =
        ShuffleKeeper.next(before.toList(), order.toList(), now.toList(), now.indexOf(current)) { it.reversed() }
            .joinToString("")

    @Test
    fun `a shuffled queue starts on the track chosen, so every other one is still to come`() {
        assertEquals("cedba", next("", "", "abcde", 'c'))
    }

    @Test
    fun `another queue of the same length starts on its own track`() {
        assertEquals("yzx", next("abc", "cab", "xyz", 'y'))
    }

    @Test
    fun `a track added to play next plays next, at the end it plays last`() {
        assertEquals("caXb", next("abc", "cab", "aXbc", 'a'))
        assertEquals("cabX", next("abc", "cab", "abcX", 'a'))
        assertEquals("caXYb", next("abc", "cab", "aXYbc", 'a'))
    }

    @Test
    fun `a track removed leaves the others in their order`() {
        assertEquals("cb", next("abc", "cab", "bc", 'c'))
    }

    @Test
    fun `a track whose stream is renewed keeps its turn`() {
        assertEquals("cAb", next("abc", "cab", "Abc", 'c'))
        assertEquals("Cab", next("abc", "cab", "abC", 'C'))
    }
}

@RunWith(RobolectricTestRunner::class)
class ShuffleKeeperTest {
    private val exo = ExoPlayer.Builder(ApplicationProvider.getApplicationContext()).build()

    init {
        exo.addListener(ShuffleKeeper(exo, Random(7)))
    }

    @After fun release() = exo.release()

    private fun items(prefix: String, count: Int) = List(count) { MediaItem.Builder().setMediaId("$prefix$it").setUri("https://s.test/$prefix$it").build() }

    private fun played(): List<String> {
        val timeline = exo.currentTimeline
        val keys = mutableListOf<String>()
        var index = exo.currentMediaItemIndex
        while (index != C.INDEX_UNSET) {
            keys += exo.getMediaItemAt(index).mediaId
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, exo.shuffleModeEnabled)
        }
        return keys
    }

    @Test
    fun `a shuffled album plays whole, from whichever track it starts on`() {
        repeat(8) { start ->
            exo.shuffleModeEnabled = true
            exo.setMediaItems(items("a", 8), start, 0L)

            assertEquals("a$start", played().first())
            assertEquals(8, played().toSet().size)
        }
    }

    @Test
    fun `shuffling a queue already playing leaves no track out`() {
        exo.setMediaItems(items("a", 8), 5, 0L)
        exo.shuffleModeEnabled = true

        assertEquals("a5", played().first())
        assertEquals(8, played().toSet().size)
    }

    @Test
    fun `a track added to play next is the next one`() {
        exo.setMediaItems(items("a", 6), 2, 0L)
        exo.shuffleModeEnabled = true
        exo.addMediaItems(3, items("next", 1))

        assertEquals("next0", played()[1])
        exo.addMediaItems(items("last", 1))
        assertEquals("last0", played().last())
        assertTrue(played().size == 8)
    }

    @Test
    fun `without shuffle the queue keeps its own order`() {
        exo.setMediaItems(items("a", 4), 0, 0L)
        exo.shuffleModeEnabled = true
        exo.shuffleModeEnabled = false

        assertEquals(listOf("a0", "a1", "a2", "a3"), played())
    }
}
