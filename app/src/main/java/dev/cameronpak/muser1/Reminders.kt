package dev.cameronpak.muser1

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator

/**
 * Local addition: a reminder whose time has come. Unlike an alarm it does not ring until it is stopped: the screen
 * lights up with a card that stays until it is tapped, with one chime and a vibration, like the Charm's notifications.
 */
internal object Reminders {
    /** The state of a reminder that is on the screen, or waits to be. */
    const val SHOWN = "shown"
    fun waiting(context: Context) = LocalClock.entries(context).filter { it.kind == "reminder" && it.state == SHOWN }.sortedBy { it.due }

    /**
     * As Meta describes the Charm's notifications: a chime and a vibration besides what the screen shows. Silent mode
     * leaves out the chime only; Do not disturb leaves out all of it and keeps the notification for later.
     */
    fun alert(context: Context) {
        val app = context.applicationContext
        if (!app.getSharedPreferences("reply_options", Context.MODE_PRIVATE).getBoolean("quiet", false)) Sounds.always(Sound.NEWS)
        val twice = VibrationEffect.createWaveform(longArrayOf(0, 180, 120, 260), -1)
        val vibrator = app.getSystemService(Vibrator::class.java)
        if (android.os.Build.VERSION.SDK_INT >= 33) vibrator.vibrate(twice, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM)) else vibrator.vibrate(twice)
    }
    fun doNotDisturb(context: Context) = context.getSharedPreferences("gadget_ui", Context.MODE_PRIVATE).getBoolean("do_not_disturb", false)
    /** When the last one came up. Muse's own message about it arrives soon after, and needs no second chime. */
    @Volatile var announcedAt = 0L
        private set

    @Suppress("DEPRECATION")
    fun announce(context: Context) {
        val app = context.applicationContext
        if (doNotDisturb(app)) return
        announcedAt = android.os.SystemClock.elapsedRealtime()
        app.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "muser1:reminder").acquire(6000)
        alert(app)
        MainActivity.foreground?.let { it.runOnUiThread { it.showReminders() } }
            ?: runCatching { app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { android.util.Log.w("MuseR1", "reminder: cannot open the screen", it) }
    }
}
