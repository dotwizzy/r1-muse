package dev.cameronpak.muser1

import android.app.Activity
import android.app.Application
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager

/**
 * Local addition: keeps Android's status bar and its panels out of reach while one of this app's pages is in front.
 *
 * The bar is hidden, but a swipe from the top edge brings it back for some seconds, and a second one then pulls the
 * panels down. So an unseen strip lies over the place of the bar and hands each touch on to the page below it.
 * Android also shows the bar by itself for some seconds when the microphone opens. For that time the strip repeats what
 * the page shows there, so the bar does not appear over the Muse, with a green dot in place of Android's indicator: whoever
 * holds the device has to be able to see that the microphone is open. After that Android's own dot is there.
 * The strip belongs to the side-button accessibility service; without that service Android behaves as usual.
 */
@android.annotation.TargetApi(30)
internal object TopShield : Application.ActivityLifecycleCallbacks {
    private const val COVER_MS = 5000L       // the indicator's own entrance takes about four seconds
    private const val INDICATOR_DP = 78      // at the right end
    private const val INDICATOR_GREEN = 0xFF3DDC84.toInt()
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var coverUntil = 0L
    private var ownMicrophone = false        // else another app's indicator may be in the corner, which then stays free
    private val dot = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = INDICATOR_GREEN }
    private var strip: View? = null
    private var front: Activity? = null

    /** Call it when the microphone is about to open, from any thread. */
    fun cover() { main.post { android.util.Log.i("MuseR1", "top strip: cover"); ownMicrophone = true; coverUntil = SystemClock.uptimeMillis() + COVER_MS; strip?.invalidate() } }

    fun raise() {
        val service = SideButtonService.instance ?: return
        if (Build.VERSION.SDK_INT < 30 || strip != null || front == null) return
        val windows = service.getSystemService(WindowManager::class.java)
        val view = object : View(service) {
            private var target: View? = null
            private var copy: android.graphics.Bitmap? = null
            private val at = IntArray(2)
            override fun onDraw(canvas: android.graphics.Canvas) {
                // Only over the main page: the others hold a web page or a camera picture, which cannot be repeated like this.
                if (SystemClock.uptimeMillis() >= coverUntil || front !is MainActivity || width == 0 || height == 0) { copy = null; return }
                // Drawn by way of a picture, since a window's own drawing lists must not be used by another window.
                val picture = copy?.takeIf { it.width == width && it.height == height }
                    ?: android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888).also { copy = it }
                picture.eraseColor(android.graphics.Color.BLACK)
                val page = android.graphics.Canvas(picture)
                getLocationOnScreen(at); val x = at[0]; val y = at[1]
                val drawn = runCatching {
                    for (root in android.view.inspector.WindowInspector.getGlobalWindowViews()) if (root !== this && root.isShown) {
                        root.getLocationOnScreen(at)
                        page.save(); page.translate((at[0] - x).toFloat(), (at[1] - y).toFloat()); root.draw(page); page.restore()
                    }
                }.onFailure { android.util.Log.w("MuseR1", "top strip: cannot repeat the page", it); coverUntil = 0L }.isSuccess
                if (!drawn) return
                val dp = resources.displayMetrics.density
                if (!ownMicrophone) canvas.clipRect(0f, 0f, width - INDICATOR_DP * dp, height.toFloat())
                canvas.drawBitmap(picture, 0f, 0f, null)
                if (ownMicrophone) canvas.drawCircle(width - 14 * dp, height / 2f, 4 * dp, dot)
                postInvalidateOnAnimation()
            }
            @android.annotation.SuppressLint("ClickableViewAccessibility")
            override fun onTouchEvent(event: MotionEvent): Boolean {
                if (event.actionMasked == MotionEvent.ACTION_DOWN) target = android.view.inspector.WindowInspector.getGlobalWindowViews()
                    .lastOrNull { it !== this && it.hasWindowFocus() }
                // A swipe from the edge brings the bar too.
                if (event.actionMasked == MotionEvent.ACTION_DOWN && SystemClock.uptimeMillis() >= coverUntil) {
                    ownMicrophone = false; coverUntil = SystemClock.uptimeMillis() + COVER_MS; invalidate()
                }
                val to = target ?: return true
                val mine = IntArray(2).also(::getLocationOnScreen); val its = IntArray(2).also(to::getLocationOnScreen)
                MotionEvent.obtain(event).let { it.offsetLocation((mine[0] - its[0]).toFloat(), (mine[1] - its[1]).toFloat()); to.dispatchTouchEvent(it); it.recycle() }
                if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) target = null
                return true
            }
        }
        val bar = windows.maximumWindowMetrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
        val height = maxOf(bar, (24 * service.resources.displayMetrics.density).toInt())
        val place = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, height, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP; setFitInsetsTypes(0); title = "Muse top strip"
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        runCatching { windows.addView(view, place); strip = view }.onFailure { android.util.Log.w("MuseR1", "top strip", it) }
    }
    fun lower() {
        val view = strip ?: return
        strip = null
        runCatching { view.context.getSystemService(WindowManager::class.java).removeViewImmediate(view) }
    }

    override fun onActivityResumed(activity: Activity) { front = activity; raise() }
    override fun onActivityPaused(activity: Activity) { if (front === activity) { front = null; lower() } }
    override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
