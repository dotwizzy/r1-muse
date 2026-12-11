package dev.cameronpak.muser1

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AtomicFile
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** One thing Muse is working on, waiting with, or has planned. */
internal data class MuseTask(val state: State, val title: String, val detail: String) {
    enum class State(val label: String, val colour: Int) {
        RUNNING("Running", 0xFF48C774.toInt()), WAITING("Waiting for you", 0xFFFFB340.toInt()),
        SCHEDULED("Scheduled", 0xFF60A5FA.toInt()), DONE("Finished", 0xFF8C8E9A.toInt());
        companion object { fun of(word: String) = entries.firstOrNull { it.name.equals(word.trim(), true) } }
    }
}

/**
 * Local addition: the list behind the Tasks page. A gadget has no call that reads Muse's tasks, so Muse writes the
 * list here (tasks.set), whole each time. Muse does say when its tasks change (tasks.updated), without saying how.
 */
internal class TaskStore(private val file: File) {
    constructor(context: Context) : this(File(context.filesDir, "tasks.json"))
    private fun read(): JSONObject = try { JSONObject(AtomicFile(file).readFully().toString(Charsets.UTF_8)) } catch (_: Exception) { JSONObject() }
    val updated get() = read().optLong("updated")
    fun all(): List<MuseTask> { val rows = read().optJSONArray("tasks") ?: return emptyList()
        return (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }.mapNotNull { row ->
            MuseTask.State.of(row.optString("state"))?.let { MuseTask(it, row.optString("title"), row.optString("detail")) } } }
    fun replace(tasks: List<MuseTask>, now: Long) {
        val text = JSONObject().put("updated", now).put("tasks", JSONArray(tasks.map {
            JSONObject().put("state", it.state.name).put("title", it.title).put("detail", it.detail) })).toString()
        val target = AtomicFile(file); val out = target.startWrite()
        try { out.write(text.toByteArray()); target.finishWrite(out) } catch (error: Exception) { target.failWrite(out); throw error }
    }
    companion object {
        const val MOST = 20
        /** The tasks Muse sent, one to a line: "state | title | detail". Blank means there are none. */
        fun parse(lines: String): List<MuseTask> = lines.lines().map { it.trim().trimStart('-', '*').trim() }.filter { it.isNotBlank() }.also {
            require(it.size <= MOST) { "there is room for $MOST tasks. Leave out the oldest finished ones" }
        }.map { line ->
            val parts = line.split("|", limit = 3).map { it.trim() }
            val state = requireNotNull(MuseTask.State.of(parts[0])) { "each line begins with running, waiting, scheduled or done, then | and the title" }
            val title = parts.getOrElse(1) { "" }.take(80)
            require(title.isNotBlank()) { "each line needs a title after the first |" }
            MuseTask(state, title, parts.getOrElse(2) { "" }.take(160))
        }.sortedBy { it.state.ordinal }
        /** Muse reports a change right around writing the list too, so only a later one makes the list old. */
        fun isOld(updated: Long, changed: Long) = updated > 0 && changed > updated + 60_000
    }
}

/** Local addition: what Muse has in hand, with a button that asks it to write the list again. */
@SuppressLint("ViewConstructor")
internal class TasksPage(context: Context, private val store: TaskStore, private val changed: () -> Long,
                         private val onRefresh: () -> Boolean, private val onBack: () -> Unit) : LinearLayout(context) {
    private val list = LinearLayout(context).apply { orientation = VERTICAL; setPadding(dp(12), 0, dp(12), dp(24)) }
    private var asked = false
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun tr(text: String) = UiText.translate(context, text)
    private fun pill(colour: Int) = GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(colour) }
    private val stopAsking = Runnable { asked = false; show() }
    private val button = TextView(context).apply {
        textSize = 15f; gravity = Gravity.CENTER; setTextColor(Color.WHITE); setPadding(dp(12), dp(12), dp(12), dp(12))
        background = pill(Color.rgb(44, 44, 50))
        setOnClickListener { if (!asked && onRefresh()) { asked = true; show(); postDelayed(stopAsking, 120_000) } }
    }
    init {
        orientation = VERTICAL; setBackgroundColor(Color.BLACK); isClickable = true
        val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(12), dp(12), dp(8)) }
        row.addView(TextView(context).apply {
            text = "‹"; textSize = 26f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; contentDescription = tr("Back")
            background = pill(Color.rgb(28, 28, 30)); setOnClickListener { onBack() }
        }, LayoutParams(dp(52), dp(44)))
        row.addView(TextView(context).apply {
            text = tr("Tasks").uppercase(); textSize = 15f; setTextColor(Color.WHITE); setPadding(dp(18), 0, 0, 0)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD); letterSpacing = .2f
        })
        addView(row, LayoutParams(-1, -2))
        addView(ScrollView(context).apply { isVerticalScrollBarEnabled = false; addView(list, LayoutParams(-1, -2)) }, LayoutParams(-1, 0, 1f))
        addView(button, LayoutParams(-1, -2).apply { setMargins(dp(12), dp(6), dp(12), dp(12)) })
        show()
    }
    override fun onDetachedFromWindow() { removeCallbacks(stopAsking); super.onDetachedFromWindow() }
    /** Muse has written the list. */
    fun written() { removeCallbacks(stopAsking); asked = false; show() }
    private fun note(words: String, top: Int) = list.addView(TextView(context).apply {
        text = words; textSize = 15f; setTextColor(Color.rgb(170, 172, 184)); gravity = Gravity.CENTER; setPadding(dp(12), dp(top), dp(12), dp(6)) })
    private fun show() {
        button.text = tr(if (asked) "Asking Muse…" else "Ask Muse to refresh")
        button.alpha = if (asked) .6f else 1f
        list.removeAllViews()
        val tasks = store.all(); val updated = store.updated
        if (updated == 0L) { note(tr("Muse writes what it is working on here. Tap below to ask for the list."), 50); return }
        if (tasks.isEmpty()) note(tr("Muse has no tasks"), 50)
        for (task in tasks) list.addView(LinearLayout(context).apply {
            orientation = VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(12)); background = GradientDrawable().apply { cornerRadius = dp(20).toFloat(); setColor(Color.rgb(34, 34, 42)) }
            addView(TextView(context).apply { text = "● " + tr(task.state.label); textSize = 13f; setTextColor(task.state.colour) })
            addView(TextView(context).apply { text = task.title; textSize = ReadingSettings.size(context) * .85f; setTextColor(Color.WHITE) })
            if (task.detail.isNotBlank()) addView(TextView(context).apply { text = task.detail; textSize = ReadingSettings.size(context) * .7f; setTextColor(Color.rgb(190, 192, 204)) })
        }, LayoutParams(-1, -2).apply { topMargin = dp(8) })
        if (TaskStore.isOld(updated, changed())) note(tr("Something has changed since"), 10)
        note(android.text.format.DateUtils.formatDateTime(context, updated, android.text.format.DateUtils.FORMAT_SHOW_TIME or
            android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_ABBREV_ALL), 6)
    }
}
