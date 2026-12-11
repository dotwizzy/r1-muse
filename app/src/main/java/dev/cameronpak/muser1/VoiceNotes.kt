package dev.cameronpak.muser1

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.min

/**
 * Local addition: the voice-notes recorder, modelled on the Charm's yellow screen: a waveform, the Muse in a circle, a
 * LIVE timer and large buttons. A note lasts up to three hours, can be paused, and is sent to Muse or deleted at the
 * end. It pauses by itself when the screen locks, when the r1 is laid face down, and when this page is left.
 */
internal class VoiceNotes(context: Context) : View(context) {
    var onBack: () -> Unit = {}
    /** A finished note is waiting in the queue, in this many parts. */
    var onQueued: (Int) -> Unit = {}
    var picture: Bitmap? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val clip = Path()
    private val yellow = Color.rgb(248, 204, 70); private val amber = Color.rgb(226, 170, 36); private val ink = Color.rgb(48, 36, 8); private val red = Color.rgb(222, 62, 46)
    private fun dp(value: Float) = value * resources.displayMetrics.density
    private val files = NoteFiles(File(context.filesDir, "note-draft"), File(context.filesDir, "notes"))
    private val active = AtomicBoolean(false)
    private var recorder: AudioRecord? = null
    private var thread: Thread? = null
    private val levels = FloatArray(7)
    @Volatile private var level = 0f
    private var warned = false
    /** A line under the timer that replaces the usual one until the next tap. */
    private var notice = ""
    private var deleteAskedAt = 0L
    init { defaultFocusHighlightEnabled = false }

    val isRecording get() = active.get()
    /** A note has been started and neither sent nor deleted yet. */
    val hasDraft get() = files.bytes > 0

    private fun start() {
        if (active.get() || files.full) return
        notice = ""
        if (context.filesDir.usableSpace < 100_000_000L) { notice = "Not enough storage for a note"; invalidate(); return }
        val size = maxOf(4096, AudioRecord.getMinBufferSize(Wave.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT))
        val audio = try {
            @SuppressLint("MissingPermission")
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, Wave.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size * 4)
        } catch (_: Exception) { null }
        if (audio == null || audio.state != AudioRecord.STATE_INITIALIZED) { audio?.release(); notice = "Microphone unavailable"; invalidate(); return }
        // The people around should know: a chime at full volume, whatever the volume is set to, as on the Charm.
        if (!hasDraft) Chime.ring(context, 1)
        warned = files.seconds >= NoteFiles.WARN_SECONDS
        recorder = audio
        try { TopShield.cover(); audio.startRecording() } catch (_: Exception) { audio.release(); recorder = null; notice = "Microphone unavailable"; invalidate(); return }
        active.set(true)
        thread = Thread({
            val buffer = ByteArray(size)
            var failed = false
            try {
                while (active.get()) {
                    val read = audio.read(buffer, 0, buffer.size)
                    if (read <= 0) { failed = active.get(); break }
                    var peak = 0
                    var i = 0
                    while (i + 1 < read) { val s = abs((buffer[i].toInt() and 255) or (buffer[i + 1].toInt() shl 8)); if (s > peak) peak = s; i += 2 }
                    level = (peak / 9000f).coerceIn(0f, 1f)
                    files.write(buffer, read, peak < 700)
                    if (files.full) { post { pause("Three hours reached. Send or delete the note") }; break }
                    if (!warned && files.seconds >= NoteFiles.WARN_SECONDS) { warned = true; post { notice = "15 minutes left"; Chime.ring(context, 2) } }
                }
            } catch (_: Exception) { failed = true }
            if (failed) post { pause("The microphone stopped. What was recorded is kept") }
        }, "voice-note").also { it.start() }
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        invalidate()
    }

    /** Stops listening and keeps what there is. Harmless when nothing is being recorded. */
    fun pause(reason: String = "") {
        if (!active.getAndSet(false)) return
        try { recorder?.stop() } catch (_: Exception) {}
        thread?.join(1500)
        recorder?.release(); recorder = null; thread = null
        files.close()
        notice = reason; level = 0f
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        invalidate()
    }
    private fun send() {
        pause(); notice = ""
        val parts = files.finish(System.currentTimeMillis())
        if (parts > 0) onQueued(parts) else { notice = "That note was too short"; invalidate() }
    }
    private fun delete() {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - deleteAskedAt > 4000) { deleteAskedAt = now; notice = "Tap again to delete the note" }
        else { deleteAskedAt = 0; files.discard(); notice = "Note deleted" }
        invalidate()
    }
    fun forget() { pause(); files.discard(); notice = "" }
    override fun onDetachedFromWindow() { pause(); super.onDetachedFromWindow() }
    override fun onVisibilityChanged(changed: View, visibility: Int) { super.onVisibilityChanged(changed, visibility); if (!isShown) pause("Paused") }

    private fun row() = RectF(dp(22f), height - dp(96f), width - dp(22f), height - dp(26f))
    private fun back() = RectF(dp(12f), dp(12f), dp(64f), dp(52f))
    /** The buttons for the state the note is in, each with the part of the row it takes. */
    private fun buttons(): List<Pair<String, RectF>> {
        val row = row()
        if (active.get()) return listOf("pause" to row)
        if (!hasDraft) return listOf("record" to row)
        val names = if (files.full) listOf("delete", "send") else listOf("delete", "record", "send")
        val gap = dp(10f); val wide = (row.width() - gap * (names.size - 1)) / names.size
        return names.mapIndexed { i, name -> name to RectF(row.left + i * (wide + gap), row.top, row.left + i * (wide + gap) + wide, row.bottom) }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(yellow)
        val recording = active.get()
        // Back.
        val b = back(); paint.style = Paint.Style.FILL; paint.color = amber
        canvas.drawRoundRect(b, b.height() / 2, b.height() / 2, paint)
        text.color = ink; text.typeface = Typeface.DEFAULT_BOLD; text.textSize = dp(22f)
        canvas.drawText("‹", b.centerX(), b.centerY() + dp(8f), text)
        // Waveform circle and the Muse beside it.
        val r = min(width * .21f, dp(82f)); val cy = height * .32f
        val left = width / 2f - r - dp(8f); val right = width / 2f + r + dp(8f)
        paint.color = amber; canvas.drawCircle(left, cy, r, paint)
        for (i in levels.indices.reversed()) levels[i] = if (i == 0) level else levels[i - 1] * .86f + levels[i] * .14f
        paint.color = ink
        val gap = r * 1.2f / (levels.size - 1)
        for (i in levels.indices) {
            val h = r * (.18f + .9f * (if (recording) levels[(i + 3) % levels.size].coerceAtLeast(.05f) else .08f))
            val x = left - r * .6f + i * gap
            canvas.drawRoundRect(x - dp(4f), cy - h / 2, x + dp(4f), cy + h / 2, dp(4f), dp(4f), paint)
        }
        paint.color = ink; canvas.drawCircle(right, cy, r, paint)
        picture?.let { image ->
            val side = min(image.width, image.height)
            clip.rewind(); clip.addCircle(right, cy, r - dp(3f), Path.Direction.CW)
            canvas.save(); canvas.clipPath(clip)
            canvas.drawBitmap(image, Rect((image.width - side) / 2, 0, (image.width + side) / 2, side),
                RectF(right - r, cy - r, right + r, cy + r), paint)
            canvas.restore()
        }
        // LIVE and the timer.
        val seconds = files.seconds
        val ty = cy + r + dp(52f)
        if (recording) {
            paint.color = red
            canvas.drawRoundRect(dp(26f), ty - dp(22f), dp(84f), ty + dp(4f), dp(6f), dp(6f), paint)
            text.color = Color.WHITE; text.typeface = Typeface.MONOSPACE; text.textSize = dp(14f)
            canvas.drawText(UiText.translate(context, "LIVE"), dp(55f), ty - dp(4f), text)
        }
        text.color = ink; text.typeface = Typeface.MONOSPACE; text.textSize = dp(32f)
        canvas.drawText(if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60) else "%02d:%02d".format(seconds / 60, seconds % 60),
            if (recording) width / 2f + dp(28f) else width / 2f, ty, text)
        text.typeface = Typeface.DEFAULT; text.textSize = dp(13f)
        val line = notice.ifBlank { if (recording) "Lay it face down to pause" else if (hasDraft) "Paused" else "Tap to record a note, up to 3 hours" }
        canvas.drawText(UiText.translate(context, line), width / 2f, ty + dp(30f), text)
        for ((name, k) in buttons()) {
            paint.color = if (name == "send") ink else amber
            canvas.drawRoundRect(k, dp(34f), dp(34f), paint)
            val x = k.centerX(); val y = k.centerY()
            when (name) {
                "pause" -> { paint.color = ink; canvas.drawRoundRect(x - dp(10f), y - dp(12f), x - dp(3f), y + dp(12f), dp(2f), dp(2f), paint); canvas.drawRoundRect(x + dp(3f), y - dp(12f), x + dp(10f), y + dp(12f), dp(2f), dp(2f), paint) }
                "record" -> { paint.color = red; canvas.drawCircle(x, y, dp(13f), paint) }
                else -> {
                    paint.style = Paint.Style.STROKE; paint.strokeWidth = dp(3f); paint.strokeCap = Paint.Cap.ROUND; paint.color = if (name == "send") yellow else ink
                    if (name == "send") { canvas.drawLine(x - dp(10f), y, x - dp(3f), y + dp(8f), paint); canvas.drawLine(x - dp(3f), y + dp(8f), x + dp(11f), y - dp(8f), paint) }
                    else { canvas.drawLine(x - dp(8f), y - dp(8f), x + dp(8f), y + dp(8f), paint); canvas.drawLine(x + dp(8f), y - dp(8f), x - dp(8f), y + dp(8f), paint) }
                    paint.style = Paint.Style.FILL
                }
            }
        }
        if (recording) postInvalidateOnAnimation()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_DOWN) return true
        if (back().contains(event.x, event.y)) { pause("Paused"); onBack(); return true }
        when (buttons().firstOrNull { it.second.contains(event.x, event.y) }?.first) {
            "record" -> start(); "pause" -> pause(); "send" -> send(); "delete" -> delete()
        }
        return true
    }
}
