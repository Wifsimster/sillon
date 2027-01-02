package ovh.battistella.sillon.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class SwipeSideTest {
    private fun side(offset: Float, velocity: Float = 0f) = swipeSide(offset, velocity, distance = 100f, fling = 500f)

    @Test
    fun `far enough counts, either way`() {
        assertEquals(-1, side(-100f))
        assertEquals(1, side(100f))
    }

    @Test
    fun `let go early does nothing`() {
        assertEquals(0, side(0f))
        assertEquals(0, side(-99f))
        assertEquals(0, side(60f, velocity = 200f))
    }

    @Test
    fun `a short fast flick counts`() {
        assertEquals(-1, side(-20f, velocity = -800f))
        assertEquals(1, side(20f, velocity = 800f))
    }

    @Test
    fun `thrown back to where it was does nothing`() {
        assertEquals(0, side(-150f, velocity = 800f))
        assertEquals(0, side(150f, velocity = -800f))
    }
}
