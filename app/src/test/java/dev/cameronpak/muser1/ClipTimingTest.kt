package dev.cameronpak.muser1

import org.junit.Assert.*
import org.junit.Test

class ClipTimingTest {
    private val frame = 1000f / 24
    /** Two new pictures, then a repeat: how Muse's clips are stored. */
    private val stored = (0 until 120).filter { it % 3 != 1 }
    private fun changes(timing: ClipTiming): List<Int> {
        var last = -1
        return (0 until timing.durationMs.toInt()).filter { ms -> timing.shot(ms.toFloat()).picture.let { p -> (p != last).also { last = p } } }
    }
    @Test fun unevenPicturesAreSpacedEvenly() {
        val gaps = changes(ClipTiming(stored, 120, frame)).zipWithNext { a, b -> b - a }.drop(2).dropLast(2)
        assertTrue(gaps.size > 60)
        for (gap in gaps) assertEquals(62.5, gap.toDouble(), 1.01)
    }
    @Test fun aLongHoldStaysAHoldAndOnlyItsEndFades() {
        val timing = ClipTiming(listOf(0, 40, 41), 60, frame)
        val early = timing.shot(20 * frame)
        assertEquals(0, early.picture); assertEquals(0f, early.mix, 0f); assertEquals(18 * frame, early.stillMs, .5f)
        assertTrue(timing.shot(39 * frame).mix > .4f)
    }
    @Test fun theEndLeadsIntoTheStart() {
        val end = ClipTiming(stored, 120, frame).shot(120 * frame - 1)
        assertEquals(stored.lastIndex, end.picture); assertEquals(0, end.next); assertTrue(end.mix > .9f)
    }
    @Test fun everyMomentHasAPicture() {
        for (kept in listOf(listOf(0), listOf(0, 1), stored)) { val timing = ClipTiming(kept, 120, frame)
            for (ms in 0..timing.durationMs.toInt()) timing.shot(ms.toFloat()).let { assertTrue(it.picture in kept.indices && it.next in kept.indices && it.mix in 0f..1f) } }
    }
    @Test fun slowMovementAddsUp() {
        val start = IntArray(1000) { 100 }
        assertFalse(AvatarClip.differs(start, IntArray(1000) { if (it < 50) 101 else 100 }))
        assertTrue(AvatarClip.differs(start, IntArray(1000) { if (it < 100) 101 else 100 }))
    }
    /** A round head with two eyes and a hat on black, [size] as large as in the idle clip and moved. */
    private fun muse(size: Float, left: Float, top: Float) = IntArray(FaceMatch.SIDE * FaceMatch.SIDE) { i ->
        val x = ((i % FaceMatch.SIDE + .5f) / FaceMatch.SIDE - left) / size; val y = ((i / FaceMatch.SIDE + .5f) / FaceMatch.SIDE - top) / size
        fun inside(cx: Float, cy: Float, r: Float) = (x - cx) * (x - cx) + (y - cy) * (y - cy) < r * r
        when { inside(.42f, .30f, .025f) || inside(.58f, .30f, .025f) -> 10; y < .18f && inside(.5f, .3f, .24f) -> 110; inside(.5f, .3f, .24f) -> 215; y > .5f && x in .2f.. .8f -> 60; else -> 0 }
    }
    @Test fun findsHowFarBackTheMuseStands() {
        val idle = listOf(muse(1f, 0f, 0f))
        for ((size, left, top) in listOf(Triple(.6f, .2f, .04f), Triple(.92f, .04f, 0f))) {
            val part = FaceMatch.find(idle, listOf(muse(size, left, top)))!!
            assertEquals(size, part.size, .03f); assertEquals(left, part.left, .03f); assertEquals(top, part.top, .03f)
        }
        assertNull(FaceMatch.find(idle, idle))                                            // already as large
        assertNull(FaceMatch.find(idle, listOf(IntArray(FaceMatch.SIDE * FaceMatch.SIDE) { it % 7 * 36 }))) // no face at all
    }
}
