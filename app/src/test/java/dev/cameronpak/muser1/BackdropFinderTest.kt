package dev.cameronpak.muser1

import org.junit.Assert.*
import org.junit.Test

class BackdropFinderTest {
    private val w = 50; private val h = 80
    private val white = 0xffffffff.toInt(); private val dark = 0xff101010.toInt()
    /** A dark figure on white with a white stripe inside it. */
    private fun figure() = IntArray(w * h) { at -> val x = at % w; val y = at / w
        if (x in 12..37 && y in 10..75) (if (x in 22..25 && y in 30..50) white else dark) else white }
    private fun alpha(cover: IntArray, x: Int, y: Int) = cover[y * w + x] ushr 24

    @Test fun coversTheBackdropAndKeepsWhiteOnTheAvatar() {
        val cover = IntArray(w * h)
        assertTrue(BackdropFinder(w, h).cover(figure(), cover))
        assertEquals(255, alpha(cover, 2, 2)); assertEquals(255, alpha(cover, 45, 40)); assertEquals(255, alpha(cover, 25, 78))
        assertEquals(0, alpha(cover, 23, 40)); assertEquals(0, alpha(cover, 18, 40))
    }
    @Test fun secondPictureDoesNotKeepTheFirst() {
        val finder = BackdropFinder(w, h); val cover = IntArray(w * h)
        assertTrue(finder.cover(figure(), cover))
        val moved = IntArray(w * h) { at -> val x = at % w; val y = at / w; if (x in 16..41 && y in 10..75) dark else white }
        assertTrue(finder.cover(moved, cover))
        assertEquals(0, alpha(cover, 39, 40)); assertEquals(255, alpha(cover, 13, 40))
    }
    @Test fun refusesAPictureWithoutAnAvatarOnWhite() {
        val cover = IntArray(w * h)
        assertFalse(BackdropFinder(w, h).cover(IntArray(w * h) { white }, cover))
        assertFalse(BackdropFinder(w, h).cover(IntArray(w * h) { dark }, cover))
    }
    @Test fun opensTheGapBetweenTheLegsButNotWhiteTrousers() {
        fun with(left: Int, right: Int, top: Int) = figure().also { p -> for (y in top..66) for (x in left..right) p[y * w + x] = white }
        val cover = IntArray(w * h)
        assertTrue(BackdropFinder(w, h).cover(with(23, 26, 56), cover)); assertEquals(255, alpha(cover, 24, 60))
        assertTrue(BackdropFinder(w, h).cover(with(15, 34, 54), cover)); assertEquals(0, alpha(cover, 24, 60))
    }
}
