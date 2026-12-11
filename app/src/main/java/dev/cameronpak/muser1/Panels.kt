package dev.cameronpak.muser1

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** One line of the settings list. `value` is shown at the right and read again after each tap. */
internal class SettingsRow(val group: String, val title: String, val value: () -> String = { "" }, val hold: (() -> Unit)? = null, val action: () -> Unit)

/**
 * Local addition: the settings list, grouped as on the Muse Charm (Device, Agent, Security).
 * Plain rows; a tap runs the row's action and refreshes the values.
 */
@SuppressLint("ViewConstructor")
internal class SettingsPanel(context: Context, private val accent: Int, private val rows: () -> List<SettingsRow>,
                             private val onBack: () -> Unit, private val heading: String = "Settings") : ScrollView(context) {
    private val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    init {
        setBackgroundColor(Color.BLACK); isVerticalScrollBarEnabled = false
        addView(list, LayoutParams(-1, -2))
        rebuild()
    }
    fun rebuild() {
        list.removeAllViews()
        val head = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(14), dp(12), dp(6)) }
        head.addView(TextView(context).apply {
            text = "‹"; textSize = 26f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(Color.rgb(28, 28, 30)) }
            setOnClickListener { onBack() }
        }, LinearLayout.LayoutParams(dp(52), dp(44)))
        head.addView(TextView(context).apply {
            // The Charm heads its settings pages in spaced capitals.
            text = UiText.translate(context, heading).uppercase(); textSize = 15f; setTextColor(Color.WHITE); setPadding(dp(18), 0, 0, 0)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD); letterSpacing = .2f
        })
        list.addView(head)
        var group = ""
        for (row in rows()) {
            if (row.group != group) {
                group = row.group
                list.addView(TextView(context).apply {
                    text = UiText.translate(context, group); textSize = 11f; typeface = Typeface.MONOSPACE; letterSpacing = .18f; isAllCaps = true
                    setTextColor(accent); setPadding(dp(22), dp(18), dp(22), dp(6))
                })
            }
            val line = LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), 0, dp(16), 0)
                background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(Color.rgb(22, 22, 26)) }
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    row.action(); postDelayed({ if (isAttachedToWindow) rebuild() }, 200)
                }
                row.hold?.let { hold -> setOnLongClickListener { performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); hold(); post { if (isAttachedToWindow) rebuild() }; true } }
            }
            line.addView(View(context).apply {
                background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(accent) }
            }, LinearLayout.LayoutParams(dp(12), dp(12)))
            line.addView(TextView(context).apply {
                text = UiText.translate(context, row.title); textSize = 17f; setTextColor(Color.WHITE); setPadding(dp(14), 0, 0, 0); maxLines = 1
            }, LinearLayout.LayoutParams(0, -2, 1f))
            line.addView(TextView(context).apply { text = UiText.translate(context, row.value()); textSize = 15f; setTextColor(Color.rgb(160, 162, 172)) })
            list.addView(line, LinearLayout.LayoutParams(-1, dp(54)).apply { leftMargin = dp(12); rightMargin = dp(12); topMargin = dp(6) })
        }
        list.addView(View(context), LinearLayout.LayoutParams(-1, dp(24)))
    }
}
