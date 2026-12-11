package dev.cameronpak.muser1

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Local addition: the small sounds of the interface. Meta has not published the Charm's own, so these are made here
 * from scratch: soft wooden and glass notes of one scale, so that any two of them go together.
 */
internal enum class Sound(private val seconds: Double, private vararg val notes: Note) {
    /** The microphone opens: two notes up. Short and soft, since the recording hears it too. */
    LISTEN(.16, Note(.0, 659.3, .16), Note(.06, 987.8, .18)),
    /** The question is on its way: the same two notes down. */
    SENT(.20, Note(.0, 987.8, .16), Note(.06, 659.3, .16)),
    /** The chime of a notification: a message Muse sends of its own accord, or a reminder. */
    NEWS(1.2, Note(.0, 784.0, .5, 4.5), Note(.16, 1174.7, .5, 3.8)),
    /** A long task is done. */
    DONE(1.1, Note(.0, 659.3, .18, 7.0), Note(.10, 784.0, .18, 7.0), Note(.20, 987.8, .18, 6.0), Note(.32, 1318.5, .22, 4.5)),
    LOCK(.14, Note(.0, 493.9, .20, 34.0), Note(.05, 329.6, .20, 30.0)),
    UNLOCK(.14, Note(.0, 329.6, .20, 34.0), Note(.05, 493.9, .20, 30.0)),
    /** A pat on the Muse. */
    PET(.18, Note(.0, 587.3, .20, 22.0, glide = .5)),
    /** The Muse lands after a tumble. */
    LAND(.26, Note(.0, 146.8, .55, 16.0, glide = -.45)),
    /** The tray comes up. */
    TRAY(.09, Note(.0, 880.0, .12, 45.0));

    /** When it starts, its pitch, how loud (0 to 1), how fast it fades, and how far the pitch slides, as a share. */
    private class Note(val at: Double, val pitch: Double, val level: Double, val fade: Double = 18.0, val glide: Double = .0)

    fun render(): ShortArray = ShortArray((RATE * seconds).toInt()).also { out ->
        for (note in notes) {
            var phase = .0
            for (i in (note.at * RATE).toInt() until out.size) {
                val t = i / RATE.toDouble() - note.at
                phase += 2 * PI * note.pitch * (1 + note.glide * (1 - exp(-t * 14))) / RATE
                val swell = (t / .004).coerceAtMost(1.0)                                   // no click at the start
                val rest = ((seconds - note.at - t) / .02).coerceIn(.0, 1.0)               // nor at the end
                val wave = sin(phase) + .28 * exp(-30 * t) * sin(phase * 4) + .10 * exp(-9 * t) * sin(phase * 2)
                out[i] = (out[i] + wave * note.level * exp(-note.fade * t) * swell * rest * 22000).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }
    companion object { const val RATE = 24000 }
}

/** Plays a [Sound] at the media volume, which the wheel sets. Asks no one else to be quiet. */
internal object Sounds {
    private val worker = Executors.newSingleThreadExecutor()
    private val tracks = HashMap<Sound, AudioTrack>()
    /** Says whether a sound may be heard now: set by the main screen. */
    @Volatile var allowed: (Sound) -> Boolean = { false }
    fun play(sound: Sound) { if (allowed(sound)) always(sound) }
    /** For notifications, which do not depend on the switch for sound effects. */
    fun always(sound: Sound) {
        worker.execute { runCatching {
            val track = tracks.getOrPut(sound) { load(sound) }
            if (track.playState != AudioTrack.PLAYSTATE_STOPPED) track.stop()
            track.reloadStaticData(); track.play()
        }.onFailure { android.util.Log.w("MuseR1", "sound $sound", it); tracks.remove(sound)?.let { old -> runCatching { old.release() } } } }
    }
    private fun load(sound: Sound): AudioTrack {
        val samples = sound.render()
        return AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(Sound.RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(samples.size * 2).build().also { it.write(samples, 0, samples.size) }
    }
}
