package dev.cameronpak.muser1

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.view.TextureView
import android.view.View

/**
 * Finds the plain white backdrop of a call's picture: the white that is connected to the top and the sides. White on
 * the avatar itself, such as a stripe or an eye, is not connected to them and stays. The one exception is a small patch
 * of pure white low in the middle: the backdrop seen between the legs when the feet touch.
 */
internal class BackdropFinder(private val width: Int, private val height: Int) {
    private val found = BooleanArray(width * height)
    private val queue = IntArray(width * height)
    private val grown = IntArray(width * height)
    private val sums = IntArray(width * height)

    private fun white(colour: Int): Boolean {
        val r = colour shr 16 and 255; val g = colour shr 8 and 255; val b = colour and 255
        return minOf(r, g, b) >= 232 && maxOf(r, g, b) - minOf(r, g, b) <= 16
    }

    /**
     * Writes black over the backdrop into [cover], see-through elsewhere, with a soft edge. False if the picture does
     * not look like an avatar on white: nothing white around it, or the white runs through where the avatar should be.
     */
    fun cover(picture: IntArray, cover: IntArray): Boolean {
        found.fill(false)
        var end = 0
        fun add(at: Int) { if (!found[at] && white(picture[at])) { found[at] = true; queue[end++] = at } }
        for (x in 0 until width) add(x)
        for (y in 0 until height) { add(y * width); add(y * width + width - 1) }
        var next = 0
        fun spread() {
            while (next < end) {
                val at = queue[next++]; val x = at % width
                if (x > 0) add(at - 1)
                if (x < width - 1) add(at + 1)
                if (at >= width) add(at - width)
                if (at < width * (height - 1)) add(at + width)
            }
        }
        spread()
        if (end < found.size * 15 / 100 || end > found.size * 90 / 100) return false
        var middle = 0; var eaten = 0
        for (y in height * 35 / 100 until height * 65 / 100) for (x in width * 42 / 100 until width * 58 / 100) { middle++; if (found[y * width + x]) eaten++ }
        if (eaten * 10 > middle) return false
        for (y in height * 66 / 100 until height * 88 / 100) for (x in width * 40 / 100 until width * 60 / 100) {
            val at = y * width + x
            if (found[at] || picture[at] and 0xf8f8f8 != 0xf8f8f8) continue
            val before = end
            add(at); spread()
            // Too large for a gap: white trousers, say. Give it back.
            if (end - before > found.size / 50) { for (i in before until end) found[queue[i]] = false; end = before; next = before; break }
        }
        // One pixel wider, over the blend of avatar and white at the edge, then softened.
        for (y in 0 until height) for (x in 0 until width) {
            val at = y * width + x
            grown[at] = if (found[at] || x > 0 && found[at - 1] || x < width - 1 && found[at + 1] ||
                y > 0 && found[at - width] || y < height - 1 && found[at + width]) 255 else 0
        }
        for (y in 0 until height) for (x in 0 until width) {
            val at = y * width + x
            sums[at] = grown[if (x > 0) at - 1 else at] + 2 * grown[at] + grown[if (x < width - 1) at + 1 else at]
        }
        for (y in 0 until height) for (x in 0 until width) {
            val at = y * width + x
            val alpha = (sums[if (y > 0) at - width else at] + 2 * sums[at] + sums[if (y < height - 1) at + width else at]) / 16
            cover[at] = alpha shl 24
        }
        return true
    }
}

/** Lies over a call's picture and blackens its white backdrop, so that the avatar stands on black as on the main screen. */
internal class CallBackdrop(context: Context, private val picture: TextureView, /** The picture has no such backdrop. */ private val onUnfit: () -> Unit) : View(context) {
    private val finder = BackdropFinder(WIDTH, HEIGHT)
    private val small = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
    private val mask = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
    private val pixels = IntArray(WIDTH * HEIGHT); private val cover = IntArray(WIDTH * HEIGHT)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val area = Rect()
    private var ready = false; private var misses = 0; private var given = false
    // Looking for the backdrop takes longer than a picture may. It runs beside the screen, one picture at a time.
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var busy = false

    /** Call for every new picture. */
    fun update() {
        if (given || busy || worker.isShutdown) return
        busy = true
        picture.getBitmap(small)
        worker.execute {
            small.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT)
            val fits = finder.cover(pixels, cover)
            post { busy = false; show(fits) }
        }
    }
    private fun show(fits: Boolean) {
        if (fits) {
            misses = 0; ready = true
            mask.setPixels(cover, 0, WIDTH, 0, 0, WIDTH, HEIGHT)
            invalidate()
        } else if (++misses >= 12) { given = true; ready = false; visibility = GONE; onUnfit() }   // a single odd picture keeps the last mask
    }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); worker.shutdown() }
    /** Black until the first picture has been looked at, so no white flashes up. */
    override fun onDraw(canvas: Canvas) {
        if (!ready) { canvas.drawColor(Color.BLACK); return }
        area.set(0, 0, width, height)
        canvas.drawBitmap(mask, null, area, paint)
    }
    private companion object { const val WIDTH = 168; const val HEIGHT = 288 }
}
