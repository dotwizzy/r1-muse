package dev.cameronpak.muser1

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.AtomicFile
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import java.io.File
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

/** One card Muse keeps on this device: a small label, a large figure or phrase, and a few lines. */
internal data class HomeCard(val id: String, val title: String, val value: String, val body: String, val updated: Long)

/** Local addition: the cards behind the Cards page. They stay until Muse or the owner removes them. */
internal class CardStore(private val file: File) {
    constructor(context: Context) : this(File(context.filesDir, "spaces.json") /* its name from when these were called Spaces */)
    fun all(): List<HomeCard> = try {
        val rows = JSONArray(AtomicFile(file).readFully().toString(Charsets.UTF_8))
        (0 until rows.length()).map { rows.getJSONObject(it) }.map { HomeCard(it.getString("id"), it.getString("title"), it.optString("value"), it.optString("body"), it.optLong("updated")) }
    } catch (_: Exception) { emptyList() }
    /** Adds a card, or replaces the one with the same id where it stands. Returns false when there is no room for another. */
    fun put(card: HomeCard): Boolean {
        val now = all().toMutableList()
        val at = now.indexOfFirst { it.id == card.id }
        if (at >= 0) now[at] = card else if (now.size >= MOST) return false else now += card
        save(now); return true
    }
    fun remove(id: String): Boolean { val now = all(); val left = now.filter { it.id != id }; if (left.size == now.size) return false; save(left); return true }
    fun clear() { AtomicFile(file).delete() }
    private fun save(cards: List<HomeCard>) {
        val text = JSONArray(cards.map { JSONObject().put("id", it.id).put("title", it.title).put("value", it.value).put("body", it.body).put("updated", it.updated) }).toString()
        val target = AtomicFile(file); val out = target.startWrite()
        try { out.write(text.toByteArray()); target.finishWrite(out) } catch (error: Exception) { target.failWrite(out); throw error }
    }
    companion object {
        const val MOST = 12
        /** A card from what Muse sent, or the reason there is none. */
        fun read(params: JSONObject, now: Long): HomeCard {
            fun word(key: String, most: Int) = params.optString(key).let { if (it == "null") "" else it.trim() }.take(most)
            val title = word("title", 40); val value = word("value", 24); val body = word("body", 400)
            require(title.isNotBlank()) { "title is required" }
            require(value.isNotBlank() || body.isNotBlank()) { "value or body is required" }
            val id = word("id", 40).ifBlank { title }.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "-").trim('-')
            require(id.isNotBlank()) { "id must have letters or digits" }
            return HomeCard(id, title, value, body, now)
        }
    }
}

/** Local addition: what the Charm calls Spaces, one card to a screen. A swipe turns the page, a tap on the arrow goes back. */
@SuppressLint("ViewConstructor")
internal class CardsPage(context: Context, private val accent: Int, private val store: CardStore, private val onBack: () -> Unit) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private var cards = store.all()
    private var index = 0
    private var drag = 0f
    private var downX = 0f; private var downY = 0f
    private var removeAskedAt = 0L
    private fun dp(v: Float) = v * resources.displayMetrics.density
    private val hsv = FloatArray(3).also { Color.colorToHSV(accent, it) }
    private fun tone(turn: Float, s: Float, v: Float) = Color.HSVToColor(floatArrayOf((hsv[0] + turn + 360f) % 360f, if (hsv[1] < .12f) 0f else s, v))
    init { defaultFocusHighlightEnabled = false; isClickable = true }
    /** Read the cards again, and show the one Muse has just written if there is one. */
    fun refresh(show: String? = null) {
        cards = store.all()
        index = (if (show == null) index else cards.indexOfFirst { it.id == show }).coerceIn(0, (cards.size - 1).coerceAtLeast(0))
        contentDescription = cards.getOrNull(index)?.let { "${it.title}. ${it.value}. ${it.body}" } ?: UiText.translate(context, "No cards yet")
        invalidate()
    }
    private fun block(words: String, size: Float, room: Int, lines: Int): StaticLayout {
        text.textSize = size
        return StaticLayout.Builder.obtain(words, 0, words.length, TextPaint(text), room).setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).setLineSpacing(dp(3f), 1f).build()
    }
    private fun card(c: Canvas, card: HomeCard, at: Int, shift: Float) {
        c.save(); c.translate(shift, 0f)
        val box = RectF(dp(14f), dp(66f), width - dp(14f), height - dp(40f))
        val turn = (at % 4) * 24f - 24f
        p.style = Paint.Style.FILL; p.color = tone(turn, .62f, .34f); c.drawRoundRect(box, dp(34f), dp(34f), p)
        val room = (box.width() - dp(36f)).toInt()
        text.typeface = Typeface.MONOSPACE; text.letterSpacing = .14f; text.color = tone(turn, .28f, 1f)
        val title = block(card.title.uppercase(), dp(13f), room, 2)
        text.letterSpacing = 0f; text.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); text.color = Color.WHITE
        val value = card.value.takeIf { it.isNotBlank() }?.let { block(it, dp(if (it.length <= 8) 54f else 30f), room, 2) }
        text.typeface = Typeface.DEFAULT; text.color = tone(turn, .10f, .96f)
        val body = card.body.takeIf { it.isNotBlank() }?.let { block(it, dp(18f) * (ReadingSettings.size(context) / 20f), room, 20) }?.let { whole ->
            // As many lines as fit above the date, whatever the text size.
            val left = box.height() - dp(24f) - dp(28f) - title.height - dp(14f) - (value?.let { it.height + dp(14f) } ?: 0f)
            val lines = (left / (whole.height.toFloat() / whole.lineCount)).toInt().coerceAtLeast(1)
            if (lines >= whole.lineCount) whole else block(card.body, dp(18f) * (ReadingSettings.size(context) / 20f), room, lines)
        }
        val parts = listOfNotNull(title, value, body); val gap = dp(14f)
        var y = box.top + ((box.height() - dp(24f) - parts.sumOf { it.height } - gap * (parts.size - 1)) / 2).coerceAtLeast(dp(14f))
        c.save(); c.clipRect(box)
        for (part in parts) { c.save(); c.translate(box.left + dp(18f), y); part.draw(c); c.restore(); y += part.height + gap }
        c.restore()
        text.typeface = Typeface.MONOSPACE; text.textSize = dp(10.5f); text.color = tone(turn, .25f, .78f); text.textAlign = Paint.Align.CENTER
        c.drawText(android.text.format.DateUtils.formatDateTime(context, card.updated, android.text.format.DateUtils.FORMAT_SHOW_TIME or android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_ABBREV_ALL),
            box.centerX(), box.bottom - dp(14f), text)
        text.textAlign = Paint.Align.LEFT
        c.restore()
    }
    private fun bin() = RectF(width - dp(64f), dp(12f), width - dp(12f), dp(52f))
    override fun onDraw(c: Canvas) {
        c.drawColor(Color.BLACK)
        text.textAlign = Paint.Align.CENTER; text.letterSpacing = 0f
        p.style = Paint.Style.FILL; p.color = Color.rgb(28, 28, 30); c.drawRoundRect(dp(12f), dp(12f), dp(64f), dp(52f), dp(20f), dp(20f), p)
        text.color = Color.WHITE; text.typeface = Typeface.DEFAULT_BOLD; text.textSize = dp(22f); c.drawText("‹", dp(38f), dp(40f), text)
        text.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD); text.letterSpacing = .2f; text.textSize = dp(14f)
        val asking = android.os.SystemClock.uptimeMillis() - removeAskedAt < 4000
        c.drawText(UiText.translate(context, if (asking) "Remove?" else "Cards").uppercase(), width / 2f, dp(37f), text); text.letterSpacing = 0f
        if (cards.isEmpty()) {
            text.textAlign = Paint.Align.LEFT; text.typeface = Typeface.DEFAULT; text.color = Color.rgb(190, 192, 204)
            val line = block(UiText.translate(context, "Nothing here yet. Ask Muse for a card on your Rabbit, such as a daily quote or the weather."), dp(18f), (width - dp(60f)).toInt(), 8)
            c.save(); c.translate(dp(30f), (height - line.height) / 2f); line.draw(c); c.restore(); return
        }
        p.color = if (asking) Color.rgb(214, 48, 49) else Color.rgb(28, 28, 30); c.drawRoundRect(bin(), dp(20f), dp(20f), p)
        p.style = Paint.Style.STROKE; p.strokeWidth = dp(2.4f); p.strokeCap = Paint.Cap.ROUND; p.color = Color.WHITE
        bin().let { b -> val r = dp(6f); c.drawLine(b.centerX() - r, b.centerY() - r, b.centerX() + r, b.centerY() + r, p); c.drawLine(b.centerX() + r, b.centerY() - r, b.centerX() - r, b.centerY() + r, p) }
        p.style = Paint.Style.FILL; text.textAlign = Paint.Align.LEFT
        for (i in index - 1..index + 1) cards.getOrNull(i)?.let { card(c, it, i, (i - index) * width + drag) }
        val start = width / 2f - (cards.size - 1) * dp(7f)
        if (cards.size > 1) for (i in cards.indices) { p.color = if (i == index) accent else Color.rgb(70, 72, 84); c.drawCircle(start + i * dp(14f), height - dp(20f), dp(if (i == index) 4f else 3f), p) }
    }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y }
            MotionEvent.ACTION_MOVE -> { drag = e.x - downX; if (cards.getOrNull(index - drag.compareTo(0f)) == null) drag *= .3f; invalidate() }
            MotionEvent.ACTION_CANCEL -> { drag = 0f; invalidate() }
            MotionEvent.ACTION_UP -> {
                val moved = e.x - downX; drag = 0f
                if (abs(moved) > dp(50f) && abs(moved) > abs(e.y - downY)) {
                    val next = (index - moved.compareTo(0f)).coerceIn(0, (cards.size - 1).coerceAtLeast(0))
                    removeAskedAt = 0
                    if (next != index) { index = next; performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); refresh() }
                    else if (moved > 0) onBack()          // back past the first card is back to the Muse
                } else if (e.x < dp(76f) && e.y < dp(64f)) onBack()
                else if (cards.isNotEmpty() && bin().contains(e.x, e.y)) {
                    val now = android.os.SystemClock.uptimeMillis()
                    if (now - removeAskedAt < 4000) { removeAskedAt = 0; store.remove(cards[index].id); refresh() } else { removeAskedAt = now; postInvalidateDelayed(4050) }
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                }
                invalidate()
            }
        }
        return true
    }
}

/** Local addition: shown while the device is being looked for, or after it was marked as lost. One button ends it. */
@SuppressLint("ViewConstructor")
internal class FindCard(context: Context, private val message: String, private val onFound: () -> Unit) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val born = android.os.SystemClock.uptimeMillis()
    private fun dp(v: Float) = v * resources.displayMetrics.density
    private fun button() = RectF(dp(40f), height - dp(104f), width - dp(40f), height - dp(36f))
    init { isClickable = true; defaultFocusHighlightEnabled = false; contentDescription = message }
    override fun onDraw(c: Canvas) {
        c.drawColor(Color.BLACK)
        val t = (android.os.SystemClock.uptimeMillis() - born) % 1500 / 1500f; val x = width / 2f; val y = height * .27f
        p.style = Paint.Style.STROKE; p.strokeWidth = dp(3f)
        for (ring in 0..2) { val f = (t + ring / 3f) % 1f; p.color = Color.argb(((1 - f) * 220).toInt(), 255, 170, 60); c.drawCircle(x, y, dp(22f) + f * dp(64f), p) }
        p.style = Paint.Style.FILL; p.color = Color.rgb(255, 150, 40); c.drawCircle(x, y, dp(20f), p)
        text.color = Color.WHITE; text.textSize = dp(22f); text.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); text.textAlign = Paint.Align.LEFT
        val block = StaticLayout.Builder.obtain(message, 0, message.length, text, (width - dp(48f)).toInt()).setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(5).setEllipsize(TextUtils.TruncateAt.END).build()
        c.save(); c.translate(dp(24f), height * .5f); block.draw(c); c.restore()
        val b = button(); p.color = Color.rgb(255, 150, 40); c.drawRoundRect(b, dp(34f), dp(34f), p)
        text.textAlign = Paint.Align.CENTER; text.color = Color.rgb(60, 28, 0); text.textSize = dp(20f); c.drawText(UiText.translate(context, "Found it"), b.centerX(), b.centerY() + dp(7f), text)
        postInvalidateOnAnimation()
    }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_UP && button().contains(e.x, e.y)) onFound(); return true }
}
