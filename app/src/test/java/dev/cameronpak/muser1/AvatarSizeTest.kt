package dev.cameronpak.muser1

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AvatarSizeTest {
    private fun box(choice: Int, upright: Boolean = true, working: Boolean = false) = AvatarSize.box(480f, 640f, choice, upright, working, false)

    @Test fun `all but the close-up fit the screen`() {
        for (choice in listOf(AvatarSize.LARGE, AvatarSize.MEDIUM, AvatarSize.SMALL)) for (working in listOf(false, true)) {
            val (side, top) = box(choice, working = working)
            assertTrue(top >= 0); assertEquals("the soles are on the bottom edge", 640f, top + side * AvatarSize.SOLES, .01f)
            assertTrue("square clips are cut at the sides", side * AvatarSize.SQUARE_SHARE <= 480f)
            assertTrue(box(choice, upright = false, working = working)[0] <= 480f)
        }
    }
    @Test fun `each size is smaller than the one before`() {
        assertTrue(box(AvatarSize.LARGE)[0] > box(AvatarSize.MEDIUM)[0] && box(AvatarSize.MEDIUM)[0] > box(AvatarSize.SMALL)[0])
        assertTrue(box(AvatarSize.CLOSE_UP)[0] > box(AvatarSize.LARGE)[0])
    }
    @Test fun `work does not change the size of a whole avatar`() {
        assertEquals(box(AvatarSize.LARGE)[0], box(AvatarSize.LARGE, working = true)[0], 0f)
    }

    @Test fun `a stretch played there and back shows every picture and turns slowly`() {
        val order = ClipTiming.thereAndBack(50); val timing = ClipTiming.turning(50, 40f)
        assertEquals(98, order.size); assertEquals(0, order.first()); assertEquals(49, order.max()); assertEquals(1, order.last())
        val seen = ArrayList<Int>(); var t = 0f
        while (t < timing.durationMs) { order[timing.shot(t).picture].let { if (seen.lastOrNull() != it) seen += it }; t += 5f }
        assertEquals(order, seen)
        fun held(picture: Int) = (0 until timing.durationMs.toInt()).count { order[timing.shot(it.toFloat()).picture] == picture }
        assertTrue(held(49) > held(25))
    }
    @Test fun `the longest run is found, also at the end`() {
        val clear = listOf(true, false, true, true, false, true, true, true)
        assertEquals(5..7, ClipTiming.longestRun(clear, 2)); assertEquals(null, ClipTiming.longestRun(clear, 4))
        assertEquals(null, ClipTiming.longestRun(listOf(false, false), 1))
    }
}
