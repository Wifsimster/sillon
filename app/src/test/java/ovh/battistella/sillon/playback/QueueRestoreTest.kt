package ovh.battistella.sillon.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ovh.battistella.sillon.data.settings.SavedQueue

class QueueRestoreTest {
    @Test
    fun `an empty player on the phone gets the saved queue back`() {
        assertTrue(QueueRestore.wanted(queued = 0, grouped = false, onSpeaker = false))
        assertTrue(QueueRestore.applies(restored = 12, queued = 0, grouped = false, onSpeaker = false))
    }

    @Test
    fun `a queue already playing is never replaced`() {
        assertFalse(QueueRestore.wanted(queued = 1, grouped = false, onSpeaker = false))
        assertFalse(QueueRestore.applies(restored = 12, queued = 3, grouped = false, onSpeaker = false))
    }

    @Test
    fun `listening together or on a speaker keeps its own queue`() {
        assertFalse(QueueRestore.wanted(queued = 0, grouped = true, onSpeaker = false))
        assertFalse(QueueRestore.wanted(queued = 0, grouped = false, onSpeaker = true))
        assertFalse(QueueRestore.applies(restored = 12, queued = 0, grouped = true, onSpeaker = false))
        assertFalse(QueueRestore.applies(restored = 12, queued = 0, grouped = false, onSpeaker = true))
    }

    @Test
    fun `nothing saved or nothing playable leaves the player empty`() {
        assertFalse(QueueRestore.applies(restored = 0, queued = 0, grouped = false, onSpeaker = false))
    }

    @Test
    fun `a long queue is saved around the track playing, mostly what comes next`() {
        assertEquals(0 until 12, QueueRestore.window(index = 3, size = 12, max = 500))
        assertEquals(0 until 500, QueueRestore.window(index = 20, size = 2_000, max = 500))
        assertEquals(800 until 1_300, QueueRestore.window(index = 900, size = 2_000, max = 500))
        assertEquals(1_500 until 2_000, QueueRestore.window(index = 1_990, size = 2_000, max = 500))
    }

    private val saved = SavedQueue(keys = listOf("a", "b", "c", "d"), index = 2, positionMs = 42_000L)

    @Test
    fun `a queue only partly restored is held whole until something plays`() {
        val held = HeldQueue()
        held.place(saved, restored = listOf("a", "d"), startIndex = 0) { held.queueChanged() }

        assertEquals(saved, held.full)
        assertEquals(saved, held.from("a", 0L))
        assertEquals(saved.copy(index = 3, positionMs = 5L), held.from("d", 5L))
        held.queueChanged()
        assertNull(held.full)
    }

    @Test
    fun `the position moved to while the queue is held is kept`() {
        val held = HeldQueue()
        held.place(saved, restored = listOf("a", "c"), startIndex = 1) {}

        assertEquals(saved.copy(positionMs = 60_000L), held.from("c", 60_000L))
    }

    @Test
    fun `a queue restored whole isn't held`() {
        val held = HeldQueue()
        held.place(saved, restored = saved.keys, startIndex = 2) {}

        assertNull(held.full)
    }
}
