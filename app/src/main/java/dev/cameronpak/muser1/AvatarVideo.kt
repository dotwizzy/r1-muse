package dev.cameronpak.muser1

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewOutlineProvider
import java.io.File
import java.util.concurrent.Executors

/**
 * Local addition: loops one of the paired Muse's own animation clips inside a rounded square.
 *
 * The clips are read into memory and drawn from there, not played by a MediaPlayer. This device's video decoder
 * takes three seconds to let go of a clip that is still running, and the avatar stood frozen for that long each
 * time Muse started or stopped working. Drawing them also lets the pictures be spaced evenly and faded into each
 * other, and leaves the decoder idle.
 */
internal class AvatarVideo(context: Context) : View(context) {
    /** Told when frames start or stop, so the still underneath can hide or show. */
    var onPlaying: (Boolean) -> Unit = {}
    /** Corner radius of the cutout as a share of its side: 0 is a square, .5 a circle. */
    var radius = .24f
        set(value) { if (field != value) { field = value; invalidateOutline() } }
    /** How much of the clip's side the cutout leaves out, 0 to .5: a tighter one shows less backdrop. */
    var cut = 0f
        set(value) { if (field != value) { field = value; invalidateOutline() } }
    /** Told whether the clip now playing has a backdrop that is not black. */
    var onBackdrop: (Boolean) -> Unit = {}

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) =
                (view.width * cut / 2).toInt().let { inset ->
                    if (radius >= .5f) outline.setOval(inset, inset, view.width - inset, view.height - inset)
                    else outline.setRoundRect(inset, inset, view.width - inset, view.height - inset, (view.width - 2 * inset) * radius)
                }
        }
        clipToOutline = true
    }

    /** A clip file as it is now: the same path with a newer file is a refreshed avatar. */
    private data class Key(val path: String, val stamp: Long, val asMade: Boolean)
    private fun key(file: File) = Key(file.path, file.lastModified(), asMade)
    /** Show each clip as Muse made it, the whole avatar in it, instead of as close as in the idle clip. Set it before [play]. */
    var asMade = false
    /** An upright clip is shown whole, in the middle of this square view. Beside it a square one is drawn to the same scale. */
    private fun place(picture: Bitmap, w: Int, h: Int, into: Rect) {
        if (asMade && picture.width >= picture.height) {
            val side = (w * AvatarSize.SQUARE_SHARE).toInt(); val left = (w - side) / 2; val top = (h - side) / 2 + (h * AvatarSize.SQUARE_DROP).toInt()
            into.set(left, top, left + side, top + side); return
        }
        val wide = minOf(w, h * picture.width / picture.height); val high = minOf(h, w * picture.height / picture.width)
        into.set((w - wide) / 2, (h - high) / 2, (w + wide) / 2, (h + high) / 2)
    }

    private val edge = Paint()
    private var edgeFor = Rect()
    /** In an upright clip the arms can reach its sides, inside the screen here: they fade out instead of ending in a straight cut. */
    private fun softenSides(canvas: Canvas) {
        val soft = box.width() * .09f
        if (edgeFor != box) {
            edgeFor = Rect(box)
            val black = android.graphics.Color.BLACK; val clear = android.graphics.Color.TRANSPARENT; val part = soft / box.width()
            edge.shader = android.graphics.LinearGradient(box.left.toFloat(), 0f, box.right.toFloat(), 0f, intArrayOf(black, clear, clear, black),
                floatArrayOf(0f, part, 1f - part, 1f), android.graphics.Shader.TileMode.CLAMP)
        }
        canvas.drawRect(box.left - 1f, box.top.toFloat(), box.right + 1f, box.bottom.toFloat(), edge)
    }

    private val reader = Executors.newSingleThreadExecutor()
    /** Clips read so far, the one used longest ago first. */
    private val clips = LinkedHashMap<Key, AvatarClip>(8, .75f, true)
    private val reading = HashSet<Key>()
    private val failed = HashSet<Key>()

    private var loop: Key? = null
    private var once: Key? = null
    private var afterOnce: (() -> Unit)? = null
    private var shown: Key? = null
    private var clip: AvatarClip? = null
    private var startedAt = 0L
    /** The last picture of the clip before this one, faded out when the clip changes. */
    private var leaving: Bitmap? = null
    private var showing: Bitmap? = null

    /** `meanwhile` plays while `next` is still being read. */
    fun play(next: File?, meanwhile: File? = null) {
        val wanted = next?.let(::key)
        if (wanted == loop) return
        if (meanwhile != null && clips[wanted] == null) { loop = key(meanwhile); update() }
        loop = wanted
        update()
    }
    /** Clips that will be wanted at a moment's notice. Reading one takes about two seconds, so they are read ahead. */
    fun prepare(files: List<File>) { ahead = files.map(::key); ahead.forEach { if (clips[it] == null) read(it) } }
    private var ahead = emptyList<Key>()
    /** Play a clip once over the looping one, then return to it. It is dropped if it takes longer than `within` to read. */
    fun playOnce(clip: File, within: Long = 2500, done: () -> Unit = {}) {
        finishOnce()
        once = key(clip); afterOnce = done
        // A clip that is not ready soon would come too late to mean anything.
        val wanted = once
        postDelayed({ if (once == wanted && shown != wanted) { finishOnce(); update() } }, within)
        update()
    }
    /** Something else matters more now: a clip that is still being read is not played after all. */
    fun dropWaiting() { if (once != null && shown != once) { finishOnce(); update() } }
    private fun finishOnce() {
        if (once == null) return
        once = null
        val done = afterOnce; afterOnce = null
        done?.invoke()
    }

    /** Shows what should be playing if it has been read, and reads it if not. The clip before it runs on meanwhile. */
    private fun update() {
        if (once in failed) finishOnce()
        val wanted = once ?: loop
        if (wanted == null || (wanted == loop && wanted in failed)) { stop(); return }
        for (key in listOfNotNull(loop, wanted)) if (clips[key] == null) read(key)
        if (shown == wanted) return
        // Until the new one is ready the old one runs on, unless its file is gone: that is another avatar's clip.
        // After a change between the close-up and the whole avatar the old one would have the wrong size: the still shows.
        val next = clips[wanted] ?: run { if (shown?.let { !File(it.path).exists() || it.asMade != wanted.asMade } == true) stop(); return }
        leaving = showing; shown = wanted; clip = next; startedAt = SystemClock.uptimeMillis()
        trim() // a clip played once is not worth its memory afterwards
        onPlaying(true); onBackdrop(next.pale)
        invalidate()
    }
    private fun stop() {
        if (clip == null) return
        clip = null; shown = null; showing = null; leaving = null
        onPlaying(false); invalidate()
    }
    private fun read(key: Key) {
        if (key in failed || !reading.add(key)) return
        reader.execute {
            val began = SystemClock.uptimeMillis()
            val result = try { AvatarClip.read(File(key.path), key.asMade, TALLEST) } catch (error: Exception) { Log.w("MuseR1", "avatar: cannot read ${File(key.path).name}", error); null }
                catch (error: OutOfMemoryError) { Log.w("MuseR1", "avatar: no memory for ${File(key.path).name}"); null }
            result?.let { Log.i("MuseR1", "avatar: read ${File(key.path).name}, ${it.pictures.size} pictures, ${it.bytes / 1_000_000} MB, ${SystemClock.uptimeMillis() - began} ms") }
            post {
                reading -= key
                if (result == null) failed += key else { clips[key] = result; trim() }
                update()
            }
        }
    }
    private fun trim() {
        // An older copy of a file is dropped, but never one still asked for: it would be read again at once, without end.
        fun wanted(key: Key) = key == shown || key == loop || key == once || key in ahead
        clips.keys.filter { !wanted(it) && it.stamp != File(it.path).lastModified() }.forEach(clips::remove)
        for (key in clips.keys.toList()) {
            if (clips.values.sumOf { it.bytes } <= KEEP_BYTES) return
            if (!wanted(key)) clips.remove(key)
        }
    }

    private val solid = Paint(Paint.FILTER_BITMAP_FLAG)
    private val over = Paint(Paint.FILTER_BITMAP_FLAG)
    private val box = Rect()
    /** Run in the next screen refresh, this asks for a drawing in the one after it. */
    private val nextButOne = Runnable { postInvalidateOnAnimation() }
    override fun onDraw(canvas: Canvas) {
        val clip = clip ?: return
        val now = SystemClock.uptimeMillis()
        if (once != null && shown == once && now - startedAt >= clip.timing.durationMs) {
            post { if (once != null && shown == once) { finishOnce(); update() } }
            showing?.let { place(it, width, height, box); canvas.drawBitmap(it, null, box, solid) }
            return
        }
        val shot = clip.timing.shot((now - startedAt) % clip.timing.durationMs)
        val picture = clip.pictures[shot.picture]
        place(picture, width, height, box)
        canvas.drawBitmap(picture, null, box, solid)
        if (shot.mix > 0f) { over.alpha = (shot.mix * 255).toInt(); canvas.drawBitmap(clip.pictures[shot.next], null, box, over) }
        showing = if (shot.mix > .5f) clip.pictures[shot.next] else picture
        val change = (now - startedAt) / CHANGE_MS
        leaving?.let { if (change >= 1f) leaving = null else { over.alpha = ((1f - change) * 255).toInt(); place(it, width, height, box); canvas.drawBitmap(it, null, box, over) } }
        if (clip.cutAtSides) { place(picture, width, height, box); softenSides(canvas) }
        // Between movements nothing changes on screen, so nothing is drawn.
        when {
            leaving != null -> postInvalidateOnAnimation()
            shot.stillMs > 24f -> postInvalidateDelayed(shot.stillMs.toLong() - 8)
            // Every second screen refresh: the clips have 16 pictures a second, and drawing costs battery.
            // Only one request at a time, or a drawing asked for by something else would start a second series.
            else -> { removeCallbacks(nextButOne); postOnAnimation(nextButOne) }
        }
    }
    override fun onVisibilityAggregated(isVisible: Boolean) { super.onVisibilityAggregated(isVisible); if (isVisible) invalidate() }

    /** Whether a clip is being played once just now. */
    val isBusy get() = once != null
    /** Whether there is a picture for [getBitmap]. */
    val isAvailable get() = showing != null
    /** A small copy of the picture now on screen. */
    fun getBitmap(width: Int, height: Int): Bitmap? = showing?.let { picture ->
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(picture, null, Rect().also { r -> place(picture, width, height, r) }, solid) } }

    private companion object {
        const val CHANGE_MS = 180f
        /** As high as most of Muse's clips. The one for calls is 768, and would take 270 MB. */
        const val TALLEST = 480
        /** Room for the idle, working and waking clips. The r1 has 4 GB and this app is its home screen. */
        const val KEEP_BYTES = 220_000_000L
    }
}
