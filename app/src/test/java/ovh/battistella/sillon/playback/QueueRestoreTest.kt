package ovh.battistella.sillon.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
