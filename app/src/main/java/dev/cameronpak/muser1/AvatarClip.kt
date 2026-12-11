package dev.cameronpak.muser1

import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import java.io.File

/**
 * When each distinct picture of a clip is due. Muse's clips are drawn at 16 pictures a second and stored at 24,
 * so every third frame repeats the one before and the rest are spaced 1, 2, 1, 2: played as stored, they judder.
 */
internal class ClipTiming private constructor(private val at: FloatArray, val durationMs: Float, private val frameMs: Float) {
    constructor(kept: List<Int>, frames: Int, frameMs: Float) : this(FloatArray(kept.size) { i ->
        val here = kept[i]; val before = kept.getOrNull(i - 1); val after = kept.getOrNull(i + 1)
        // Averaging with both neighbours evens out a 1, 2, 1, 2 run. A longer hold is meant, and stays.
        if (before != null && after != null && here - before <= 2 && after - here <= 2) (before + 2 * here + after) / 4f * frameMs
        else here * frameMs
    }, frames * frameMs, frameMs)
    companion object {
        /** The order of `count` pictures played forwards and then backwards, without showing either end twice. */
        fun thereAndBack(count: Int) = (0 until count) + (count - 2 downTo 1)
        /** For that order: slower towards both ends, so that the movement turns round gently. */
        fun turning(count: Int, frameMs: Float): ClipTiming {
            fun gap(i: Int) = frameMs * (1 + 2.5f * kotlin.math.exp(-minOf(i, count - 2 - i) / 4f))
            val gaps = List(count - 1) { gap(it) } + List(count - 1) { gap(count - 2 - it) }
            val at = FloatArray(gaps.size); for (i in 1 until gaps.size) at[i] = at[i - 1] + gaps[i - 1]
            return ClipTiming(at, gaps.sum(), frameMs)
        }
        /** The longest run of true, or null when it is shorter than `least`. */
        fun longestRun(clear: List<Boolean>, least: Int): IntRange? {
            var best = IntRange.EMPTY; var from = 0
            for (i in 0..clear.size) if (i == clear.size || !clear[i]) { if (i - from > best.count()) best = from until i; from = i + 1 }
            return best.takeIf { it.count() >= least }
        }
    }
    /** What to show at a moment: one picture, the one fading in over it, and how far in it is, 0 to 1. */
    class Shot(val picture: Int, val next: Int, val mix: Float, /** Until the fade starts, or 0 during one. */ val stillMs: Float)
    fun shot(positionMs: Float): Shot {
        var i = at.binarySearch(positionMs).let { if (it >= 0) it else -it - 2 }.coerceAtLeast(0)
        if (i > at.lastIndex) i = at.lastIndex
        val next = if (i == at.lastIndex) 0 else i + 1
        val due = if (next == 0) durationMs else at[next]
        val fade = minOf(due - at[i], 2 * frameMs).coerceAtLeast(1f)
        val mix = ((positionMs - (due - fade)) / fade).coerceIn(0f, 1f)
        return Shot(i, next, mix, (due - fade - positionMs).coerceAtLeast(0f))
    }
}

/**
 * Finds the face of the idle clip in another clip of the same avatar, smaller. How close the idle clip stands
 * differs from one avatar to the next, so it is measured. Pictures are greys, [SIDE] by [SIDE].
 */
internal object FaceMatch {
    const val SIDE = 96
    /** Shares of the picture. */
    class Part(val left: Float, val top: Float, val size: Float)
    // Where the face is in an idle clip.
    private const val ACROSS = 22; private const val DOWN = 20
    private fun x(i: Int) = .28f + .44f * i / (ACROSS - 1)
    private fun y(i: Int) = .08f + .38f * i / (DOWN - 1)
    /** Mean difference in grey above which it is not the same face seen from farther away. */
    private const val ALIKE = 25
    /** Null when the face is not found, or is as large as in the idle clip already. */
    fun find(idle: List<IntArray>, clip: List<IntArray>): Part? {
        val points = ACROSS * DOWN
        val faces = idle.map { picture -> IntArray(points) { picture[(y(it / ACROSS) * SIDE).toInt() * SIDE + (x(it % ACROSS) * SIDE).toInt()] } }
        val at = IntArray(points)
        var best = Int.MAX_VALUE; var found: Part? = null; var percentFound = 0; var leftFound = 0; var topFound = 0
        fun look(percents: IntProgression, lefts: (Int) -> IntProgression, tops: (Int) -> IntProgression, every: Int) {
            best = Int.MAX_VALUE
            for (percent in percents) {
                val size = percent / 100f; val room = ((1 - size) * SIDE + .01f).toInt()
                for (top in tops(room)) for (left in lefts(room)) {
                    if (top !in 0..room || left !in 0..room) continue
                    for (i in 0 until points step every) at[i] = (top + y(i / ACROSS) * size * SIDE).toInt() * SIDE + (left + x(i % ACROSS) * size * SIDE).toInt()
                    for (face in faces) for (picture in clip) {
                        var sum = 0; var i = 0
                        while (i < points && sum < best) { sum += kotlin.math.abs(picture[at[i]] - face[i]); i += every }
                        if (sum < best) { best = sum; percentFound = percent; leftFound = left; topFound = top; found = Part(left / SIDE.toFloat(), top / SIDE.toFloat(), size) }
                    }
                }
            }
        }
        // Roughly first, with a third of the points and every other place, then closely around the best of those.
        look(52..100 step 4, { 0..it step 2 }, { 0..it step 2 }, 3)
        if (found == null) return null
        val percent = percentFound; val left = leftFound; val top = topFound
        look((percent - 4).coerceAtLeast(50)..(percent + 4).coerceAtMost(100) step 2, { left - 3..left + 3 }, { top - 3..top + 3 }, 1)
        if (best > ALIKE * points) return null
        return found?.takeIf { it.size < .97f }
    }
}

/** One of Muse's clips, read once into memory: the pictures that differ, and when each is due. */
internal class AvatarClip private constructor(val pictures: List<Bitmap>, val timing: ClipTiming, /** The arms leave the picture at its sides. */ val cutAtSides: Boolean = false) {
    val bytes = pictures.distinct().sumOf { it.allocationByteCount.toLong() }
    /** A clip made for a light screen fills its square with a pale colour; one made for a dark screen is black there. */
    val pale: Boolean = pictures.first().let { picture ->
        val w = picture.width; val h = picture.height
        // The top edge and upper sides: the Muse itself never reaches them, its body can reach the bottom.
        listOf(w / 24 to h / 24, w - 1 - w / 24 to h / 24, w / 24 to h / 4, w - 1 - w / 24 to h / 4).all { (x, y) ->
            val c = picture.getPixel(x, y); Color.red(c) + Color.green(c) + Color.blue(c) > 84
        }
    }
    companion object {
        private const val STEP = 24
        /** Clips in which some avatars stand farther off than in the idle clip. Side by side that looks like a zoom. */
        private val MAY_STAND_BACK = setOf("making_something.mp4", "waking.mp4")
        private val measured = java.util.concurrent.ConcurrentHashMap<String, List<FaceMatch.Part>>()
        /** The part of a clip in which the Muse has the size and place it has in the idle clip beside it, or null for all of it. */
        private fun closeUp(file: File, wanted: MediaMetadataRetriever.BitmapParams): FaceMatch.Part? {
            val idle = File(file.parentFile, "idle.mp4")
            if (file.name !in MAY_STAND_BACK || !idle.exists()) return null
            val key = "${file.path} ${file.lastModified()} ${idle.lastModified()}"
            measured[key]?.let { return it.firstOrNull() } // these clips are read again each time they play
            val began = android.os.SystemClock.uptimeMillis()
            fun greys(from: File, every: Int): List<IntArray> {
                val source = MediaMetadataRetriever()
                try {
                    source.setDataSource(from.path)
                    val frames = source.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull() ?: 0
                    return (0 until frames step every).mapNotNull { source.getFrameAtIndex(it, wanted) }.filter { it.width == it.height }.map { frame ->
                        val small = Bitmap.createScaledBitmap(frame, FaceMatch.SIDE, FaceMatch.SIDE, true)
                        IntArray(FaceMatch.SIDE * FaceMatch.SIDE).also { small.getPixels(it, 0, FaceMatch.SIDE, 0, 0, FaceMatch.SIDE, FaceMatch.SIDE)
                            for (i in it.indices) it[i] = (Color.red(it[i]) * 30 + Color.green(it[i]) * 59 + Color.blue(it[i]) * 11) / 100 }
                    }
                } finally { source.release() }
            }
            return runCatching {
                val near = greys(idle, 60); val far = greys(file, 30); val read = android.os.SystemClock.uptimeMillis()
                FaceMatch.find(near, far).also { android.util.Log.i("MuseR1", "avatar: measured ${file.name}, ${read - began} ms to read, ${android.os.SystemClock.uptimeMillis() - read} ms to look") }
            }.getOrNull().also { measured[key] = listOfNotNull(it) }
        }
        private fun cut(frame: Bitmap, part: FaceMatch.Part): Bitmap {
            val size = (frame.width * part.size).toInt()
            return Bitmap.createBitmap(frame, (frame.width * part.left).toInt(), (frame.height * part.top).toInt(), size, size).also { if (it !== frame) frame.recycle() }
        }
        /** Takes a second or two, so never on the main thread. Throws when the file cannot be read. */
        /** `asMade`: the whole picture, not moved closer to match the idle clip. `height`: pictures taller than this are made smaller, to save memory. */
        fun read(file: File, asMade: Boolean = false, height: Int = Int.MAX_VALUE): AvatarClip {
            val source = MediaMetadataRetriever()
            try {
                source.setDataSource(file.path)
                fun number(key: Int) = source.extractMetadata(key)?.toIntOrNull() ?: 0
                val frames = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)
                val duration = number(MediaMetadataRetriever.METADATA_KEY_DURATION)
                require(frames in 1..600 && duration > 0) { "unexpected clip: $frames frames, $duration ms" }
                val wanted = MediaMetadataRetriever.BitmapParams().apply { preferredConfig = Bitmap.Config.ARGB_8888 }
                val part = if (asMade) null else closeUp(file, wanted)
                fun fit(frame: Bitmap) = if (frame.height <= height) frame else Bitmap.createScaledBitmap(frame, frame.width * height / frame.height, height, true).also { frame.recycle() }
                if (part != null) android.util.Log.i("MuseR1", "avatar: ${file.name} shown from %.2f, %.2f, size %.2f".format(java.util.Locale.ROOT, part.left, part.top, part.size))
                val kept = ArrayList<Int>(); val pictures = ArrayList<Bitmap>(); var last: IntArray? = null
                // A few at a time: all of a clip's frames at once would take over 100 MB before the repeats are dropped.
                for (start in 0 until frames step STEP) source.getFramesAtIndex(start, minOf(STEP, frames - start), wanted).forEachIndexed { i, frame ->
                    val look = sample(frame)
                    if (last?.let { differs(it, look) } != false) { kept += start + i; pictures += if (part != null) cut(frame, part) else fit(frame); last = look } else frame.recycle()
                }
                val frameMs = duration.toFloat() / frames
                if (!asMade || pictures[0].width >= pictures[0].height) return AvatarClip(pictures, ClipTiming(kept, frames, frameMs))
                // The upright clip is made for a screen as narrow as itself: at times the arms swing out of it, and on this
                // wider screen they would look cut off. The longest stretch without that is played there and back instead.
                val clear = pictures.map(::clearSides)
                if (clear.all { it }) return AvatarClip(pictures, ClipTiming(kept, frames, frameMs))
                val run = ClipTiming.longestRun(clear, 40) ?: return AvatarClip(pictures, ClipTiming(kept, frames, frameMs), cutAtSides = true)
                android.util.Log.i("MuseR1", "avatar: ${file.name} shown from picture ${run.first} to ${run.last} of ${pictures.size}")
                val whole = pictures.slice(run)
                pictures.forEachIndexed { i, picture -> if (i !in run) picture.recycle() }
                return AvatarClip(ClipTiming.thereAndBack(whole.size).map(whole::get), ClipTiming.turning(whole.size, frameMs))
            } finally { source.release() }
        }
        /** Nothing but backdrop in the outermost columns, on either side. */
        private fun clearSides(picture: Bitmap): Boolean {
            val strip = IntArray(2 * picture.height)
            return listOf(0, picture.width - 2).all { x ->
                picture.getPixels(strip, 0, 2, x, 0, 2, picture.height)
                strip.count { Color.red(it) + Color.green(it) + Color.blue(it) > 30 } <= 4
            }
        }
        private fun sample(frame: Bitmap): IntArray {
            val rows = frame.height / 6; val line = IntArray(frame.width); val out = IntArray(rows * (frame.width / 3))
            var n = 0
            for (row in 0 until rows) { frame.getPixels(line, 0, frame.width, 0, row * 6, frame.width, 1)
                var x = 0; while (x + 2 < frame.width) { out[n++] = line[x] shr 8 and 255; x += 3 } }
            return out
        }
        /** Compared with the last picture kept, so slow movement adds up until it counts. */
        internal fun differs(a: IntArray, b: IntArray): Boolean {
            var sum = 0L; for (i in a.indices) sum += kotlin.math.abs(a[i] - b[i])
            return sum > a.size * .09
        }
    }
}
