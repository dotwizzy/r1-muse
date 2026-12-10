package dev.cameronpak.muser1

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.cameronpak.muser1.transport.ChatLine

/**
 * Local addition: the latest messages of the one conversation the owner has with Muse, whichever device they were
 * written on, as the Charm shows with a swipe down. Read from Muse each time and not kept here.
 */
@SuppressLint("ViewConstructor")
internal class ChatHistoryPage(context: Context, private val accent: Int, private val onBack: () -> Unit) : LinearLayout(context) {
    private val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(12), dp(24)) }
    private val scroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false; addView(list, LayoutParams(-1, -2)) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    init {
        orientation = VERTICAL; setBackgroundColor(Color.BLACK); isClickable = true
        // The way back stays in place: the page opens at its end, far from its top.
        val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(12), dp(12), dp(8)) }
        row.addView(TextView(context).apply {
            text = "‹"; textSize = 26f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; contentDescription = UiText.translate(context, "Back")
            background = GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(Color.rgb(28, 28, 30)) }
            setOnClickListener { onBack() }
        }, LinearLayout.LayoutParams(dp(52), dp(44)))
        row.addView(TextView(context).apply {
            text = UiText.translate(context, "History").uppercase(); textSize = 15f; setTextColor(Color.WHITE); setPadding(dp(18), 0, 0, 0)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD); letterSpacing = .2f
        })
        addView(row, LayoutParams(-1, -2)); addView(scroll, LayoutParams(-1, 0, 1f))
        say("Loading…")
    }
    fun say(line: String) {
        list.removeAllViews()
        list.addView(TextView(context).apply { text = UiText.translate(context, line); textSize = 16f; setTextColor(Color.rgb(170, 172, 184)); gravity = Gravity.CENTER; setPadding(dp(16), dp(60), dp(16), 0) })
    }
    fun show(lines: List<ChatLine>) {
        if (lines.isEmpty()) { say("No messages yet"); return }
        list.removeAllViews()
        val hsv = FloatArray(3).also { Color.colorToHSV(accent, it) }
        for (line in lines) list.addView(TextView(context).apply {
            // Markers and Markdown marks are for the conversation page, which draws them.
            text = line.text.replace(Regex("\\[\\[[a-z0-9_]+:[^\\]]*]]|!\\[[^\\]]*]\\([^)]*\\)"), "").replace("**", "").trim()
            textSize = ReadingSettings.size(context) * .8f; setPadding(dp(14), dp(10), dp(14), dp(10)); setTextIsSelectable(false)
            setTextColor(if (line.own) Color.WHITE else Color.rgb(232, 232, 240))
            background = GradientDrawable().apply { cornerRadius = dp(20).toFloat(); setColor(if (line.own) Color.HSVToColor(floatArrayOf(hsv[0], hsv[1].coerceAtMost(.7f), .55f)) else Color.rgb(34, 34, 42)) }
        }, LinearLayout.LayoutParams(-2, -2).apply {
            gravity = if (line.own) Gravity.END else Gravity.START; topMargin = dp(8)
            if (line.own) leftMargin = dp(36) else rightMargin = dp(36)
        })
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }
}
