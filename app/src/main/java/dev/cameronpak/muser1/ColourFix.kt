package dev.cameronpak.muser1

import android.content.Context
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.view.View

/**
 * Local addition: colour correction for the app's own screens, one of the Charm's accessibility settings. What an eye
 * cannot tell apart is worked out with the matrices of Machado, Oliveira and Fernandes (2009) and moved into the
 * colours it can, which is the usual "daltonize" method. Greys stay as they are.
 */
internal enum class ColourFix(val key: String, val label: String, private val sees: FloatArray?, private val moves: FloatArray?) {
    OFF("off", "Off", null, null),
    RED("red", "Red weak", floatArrayOf(.152286f, 1.052583f, -.204868f, .114503f, .786281f, .099216f, -.003882f, -.048116f, 1.051998f), RED_GREEN),
    GREEN("green", "Green weak", floatArrayOf(.367322f, .860646f, -.227968f, .280085f, .672501f, .047413f, -.011820f, .042940f, .968881f), RED_GREEN),
    BLUE("blue", "Blue weak", floatArrayOf(1.255528f, -.076749f, -.178779f, -.078411f, .930809f, .147602f, .004733f, .691367f, .303900f), BLUE_YELLOW),
    GREY("grey", "Greyscale", null, null);

    /** Three rows of three: how much of each colour goes into red, green and blue. Null when nothing changes. */
    val matrix: FloatArray? by lazy {
        when {
            this == GREY -> FloatArray(9) { floatArrayOf(.2126f, .7152f, .0722f)[it % 3] }
            sees == null || moves == null -> null
            else -> FloatArray(9) { i ->
                val row = i / 3; val column = i % 3
                val one = if (row == column) 1f else 0f
                var sum = one
                for (k in 0..2) sum += moves[row * 3 + k] * ((if (k == column) 1f else 0f) - sees[k * 3 + column])
                sum
            }
        }
    }
    fun apply(view: View) {
        val m = matrix ?: return view.setLayerType(View.LAYER_TYPE_NONE, null)
        view.setLayerType(View.LAYER_TYPE_HARDWARE, Paint().apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(m[0], m[1], m[2], 0f, 0f, m[3], m[4], m[5], 0f, 0f, m[6], m[7], m[8], 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
        })
    }
    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: OFF
        fun chosen(context: Context) = of(context.getSharedPreferences("gadget_ui", Context.MODE_PRIVATE).getString("colour_fix", null))
    }
}
private val RED_GREEN = floatArrayOf(0f, 0f, 0f, .7f, 1f, 0f, .7f, 0f, 1f)
private val BLUE_YELLOW = floatArrayOf(1f, 0f, .7f, 0f, 1f, .7f, 0f, 0f, 0f)
