package dev.cameronpak.muser1

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Local addition: a bell at full volume, for what must be heard whatever the volume is set to. Main thread only. */
internal object Chime {
    private const val RATE = 22050
    /** Two bell strokes a third apart, about a second and a half. */
    private val sound by lazy {
        ShortArray(RATE * 3 / 2) { i ->
            val t = i / RATE.toDouble()
            fun bell(from: Double, pitch: Double) = if (t < from) 0.0 else (t - from).let { s ->
                exp(-4.2 * s) * (sin(2 * PI * pitch * s) + .5 * exp(-3 * s) * sin(2 * PI * pitch * 2.76 * s) + .25 * exp(-5 * s) * sin(2 * PI * pitch * 5.4 * s)) }
            ((bell(0.0, 1046.5) + bell(.22, 1318.5)) / 2.4 * 32000).toInt().coerceIn(-32767, 32767).toShort()
        }
    }
    private val handler = Handler(Looper.getMainLooper())
    private var track: AudioTrack? = null
    private var before: Int? = null
    private var audio: AudioManager? = null
    private val end = Runnable { stop() }

    fun ring(context: Context, times: Int) {
        stop()
        val manager = context.applicationContext.getSystemService(AudioManager::class.java)
        runCatching {
            val playing = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(sound.size * 2).build()
            track = playing
            playing.write(sound, 0, sound.size)
            if (times > 1) playing.setLoopPoints(0, sound.size, times - 1)
            audio = manager; before = manager.getStreamVolume(AudioManager.STREAM_ALARM)
            // Android may refuse this under Do Not Disturb. Then the bell rings as loud as alarms are set.
            runCatching { manager.setStreamVolume(AudioManager.STREAM_ALARM, manager.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0) }
            playing.play()
            handler.postDelayed(end, times * 1500L + 200)
        }.onFailure { stop() }
    }
    /** Silence, and the alarm volume back to what the owner had. */
    fun stop() {
        handler.removeCallbacks(end)
        track?.let { runCatching { it.stop() }; it.release() }; track = null
        before?.let { level -> runCatching { audio?.setStreamVolume(AudioManager.STREAM_ALARM, level, 0) } }; before = null
    }
}
