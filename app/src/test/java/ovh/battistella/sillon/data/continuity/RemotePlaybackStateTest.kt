package ovh.battistella.sillon.data.continuity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ovh.battistella.sillon.data.settings.SavedMystery
import ovh.battistella.sillon.data.settings.SavedMysteryTrack
import ovh.battistella.sillon.data.settings.SavedQueue

class RemotePlaybackStateTest {
    private fun ids(n: Int) = (0 until n).map { "%032x".format(it) }

    private fun saved(n: Int, index: Int, positionMs: Long = 92_000) =
        SavedQueue(keys = ids(n), index = index, positionMs = positionMs, title = "Jellyfin", artist = "Leap Fidei")

    private fun state(n: Int = 20, index: Int = 6) =
        RemotePlayback.from(saved(n, index), playing = false, deviceId = "pixel", deviceName = "Pixel", updatedAt = 1_000, previousRev = 4)!!

    @Test
    fun `builds a state from the saved queue`() {
        val s = state()

        assertEquals(RemotePlayback.SCHEMA_VERSION, s.schema)
        assertEquals(20, s.keys.size)
        assertEquals(6, s.index)
        assertEquals(s.keys[6], s.trackId)
        assertEquals(92_000, s.positionMs)
        assertEquals(5, s.rev)
        assertFalse(s.playing)
        assertTrue(s.isValid)
    }

    @Test
    fun `the first write starts at revision one`() {
        val s = RemotePlayback.from(saved(3, 0), playing = true, deviceId = "pc", deviceName = "PC", updatedAt = 1, previousRev = null)!!

        assertEquals(1, s.rev)
    }

    @Test
    fun `an empty queue gives no state`() {
        assertNull(RemotePlayback.from(SavedQueue(emptyList(), 0, 0), true, "pc", "PC", 1, null))
    }

    @Test
    fun `an index outside the queue gives no state`() {
        assertNull(RemotePlayback.from(saved(3, 3), true, "pc", "PC", 1, null))
    }

    @Test
    fun `a negative position is stored as zero`() {
        val s = RemotePlayback.from(saved(3, 1, positionMs = -5), true, "pc", "PC", 1, null)!!

        assertEquals(0, s.positionMs)
    }

    @Test
    fun `a long queue keeps 200 tracks around the current one`() {
        val s = RemotePlayback.from(saved(5_000, 2_500), false, "pc", "PC", 1, null)!!

        assertEquals(RemotePlayback.MAX_KEYS, s.keys.size)
        assertEquals(RemotePlayback.KEYS_BEFORE, s.index)
        assertEquals(ids(5_000)[2_500], s.trackId)
        assertEquals(ids(5_000)[2_480], s.keys.first())
    }

    @Test
    fun `the window shifts at the start and at the end of the queue`() {
        assertEquals(0 until 200, RemotePlayback.window(5_000, 3))
        assertEquals(4_800 until 5_000, RemotePlayback.window(5_000, 4_999))
        assertEquals(0 until 7, RemotePlayback.window(7, 6))
        assertTrue(RemotePlayback.window(0, 0).isEmpty())
    }

    @Test
    fun `the window always holds the current track`() {
        for (size in listOf(1, 2, 199, 200, 201, 1_000)) {
            for (index in 0 until size step maxOf(1, size / 50)) {
                val w = RemotePlayback.window(size, index, maxKeys = 200, keysBefore = 20)
                assertTrue("size=$size index=$index", index in w)
                assertEquals(minOf(size, 200), w.count())
            }
        }
    }

    @Test
    fun `200 track ids fit in a few kilobytes`() {
        val encoded = RemotePlayback.encode(RemotePlayback.from(saved(5_000, 2_500), false, "pc", "PC Bureau", 1, 9)!!)

        assertTrue(encoded.length < 8_000)
    }

    @Test
    fun `encodes and decodes the same state`() {
        val s = state()

        assertEquals(s, RemotePlayback.decode(RemotePlayback.encode(s)))
    }

    @Test
    fun `the schema version is always written`() {
        assertTrue(RemotePlayback.encode(state()).contains("\"schema\":1"))
    }

    @Test
    fun `a mystery sleeve travels, but never as an offline one`() {
        val mystery = SavedMystery("album", listOf(SavedMysteryTrack("t", 1, 1)), offline = true)
        val s = RemotePlayback.from(saved(3, 0).copy(mystery = mystery), false, "pc", "PC", 1, null)!!

        val back = RemotePlayback.decode(RemotePlayback.encode(s))!!

        assertEquals("album", back.mystery!!.albumKey)
        assertFalse(back.mystery!!.offline)
        assertEquals(back.mystery, back.toSavedQueue().mystery)
    }

    @Test
    fun `turns back into a saved queue`() {
        val q = state().toSavedQueue()

        assertEquals(6, q.index)
        assertEquals(92_000, q.positionMs)
        assertEquals("Jellyfin", q.title)
    }

    @Test
    fun `a newer schema is ignored`() {
        val json = RemotePlayback.encode(state()).replace("\"schema\":1", "\"schema\":2")

        assertNull(RemotePlayback.decode(json))
    }

    @Test
    fun `an older or missing schema is ignored`() {
        val json = RemotePlayback.encode(state())

        assertNull(RemotePlayback.decode(json.replace("\"schema\":1", "\"schema\":0")))
        assertNull(RemotePlayback.decode(json.replace("\"schema\":1,", "")))
    }

    @Test
    fun `unknown fields from a later version of the same schema are ignored`() {
        val json = RemotePlayback.encode(state()).replace("{", "{\"sides\":[1,2],")

        assertNotNull(RemotePlayback.decode(json))
    }

    @Test
    fun `garbage, blank and missing values give no state`() {
        assertNull(RemotePlayback.decode(null))
        assertNull(RemotePlayback.decode(""))
        assertNull(RemotePlayback.decode("not json"))
        assertNull(RemotePlayback.decode("[1,2]"))
        assertNull(RemotePlayback.decode("{\"schema\":\"one\"}"))
        assertNull(RemotePlayback.decode("{\"schema\":1}"))
    }

    @Test
    fun `an inconsistent state is rejected`() {
        val s = state()

        assertNull(RemotePlayback.decode(RemotePlayback.encode(s.copy(trackId = "other"))))
        assertNull(RemotePlayback.decode(RemotePlayback.encode(s.copy(index = 20))))
        assertNull(RemotePlayback.decode(RemotePlayback.encode(s.copy(keys = emptyList(), index = 0))))
        assertNull(RemotePlayback.decode(RemotePlayback.encode(s.copy(deviceId = " "))))
        assertNull(RemotePlayback.decode(RemotePlayback.encode(s.copy(positionMs = -1))))
    }
}
