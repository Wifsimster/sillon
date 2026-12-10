package ovh.battistella.sillon.playback

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Test

class RepeatCycleTest {
    @Test
    fun `off goes to the whole queue, then the track, then back off`() {
        assertEquals(Player.REPEAT_MODE_ALL, RepeatCycle.next(Player.REPEAT_MODE_OFF))
        assertEquals(Player.REPEAT_MODE_ONE, RepeatCycle.next(Player.REPEAT_MODE_ALL))
        assertEquals(Player.REPEAT_MODE_OFF, RepeatCycle.next(Player.REPEAT_MODE_ONE))
    }
}
