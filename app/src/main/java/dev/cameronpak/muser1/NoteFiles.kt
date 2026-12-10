package dev.cameronpak.muser1

import java.io.File
import java.io.RandomAccessFile

/**
 * Local addition: the recording of one voice note on disk, as parts of under a minute, because a minute is the most
 * Muse takes in one upload. Every part is a WAV file from its first byte on, so a note survives the app being closed.
 * Not thread safe: one thread writes, and it has ended before anything else is called.
 */
internal class NoteFiles(private val draft: File, private val queue: File) {
    private var file: RandomAccessFile? = null
    private var inPart = 0L
    /** Bytes of sound in the whole note. */
    @Volatile var bytes = 0L
        private set
    val seconds get() = (bytes / BYTES_A_SECOND).toInt()
    val full get() = bytes >= LIMIT_SECONDS * BYTES_A_SECOND
    private val parts get() = draft.listFiles()?.filter { it.name.endsWith(".wav") }?.sortedBy { it.name } ?: emptyList()

    init { bytes = parts.sumOf { (it.length() - HEADER).coerceAtLeast(0) } }

    /** Adds 16-bit samples. `quiet` says nobody is speaking in them, which makes their end a good place to cut. */
    fun write(buffer: ByteArray, count: Int, quiet: Boolean) {
        val size = minOf(count.toLong(), LIMIT_SECONDS * BYTES_A_SECOND - bytes).toInt() and -2
        if (size <= 0) return
        val out = file ?: open()
        out.write(buffer, 0, size)
        inPart += size; bytes += size
        if (inPart >= PART_MOST || (inPart >= PART_LEAST && quiet)) close()
    }
    private fun open(): RandomAccessFile {
        draft.mkdirs()
        val next = (parts.lastOrNull()?.name?.substringBefore('.')?.toIntOrNull() ?: 0) + 1
        return RandomAccessFile(File(draft, "%03d.wav".format(next)), "rw").also { it.write(Wave.encode(ByteArray(0))); file = it; inPart = 0 }
    }
    /** Ends the part being written. The next sound starts another. */
    fun close() { file?.let { out -> file = null; runCatching { seal(out) }; runCatching { out.close() } } }
    /** Writes the sizes a WAV header has to state, which are known only at the end. */
    private fun seal(out: RandomAccessFile) {
        val sound = (out.length() - HEADER).coerceAtLeast(0).toInt()
        fun int(at: Long, value: Int) { out.seek(at); out.write(byteArrayOf(value.toByte(), (value shr 8).toByte(), (value shr 16).toByte(), (value shr 24).toByte())) }
        int(4, 36 + sound); int(40, sound)
    }

    fun discard() { close(); parts.forEach { it.delete() }; bytes = 0 }

    /** Hands the note over for sending. Returns how many parts it has, 0 if there was nothing worth sending. */
    fun finish(stamp: Long): Int {
        close()
        val (keep, scraps) = parts.partition { it.length() - HEADER >= BYTES_A_SECOND / 2 }
        scraps.forEach { it.delete() }
        queue.mkdirs()
        keep.forEachIndexed { index, part ->
            // The app may have been closed while this part was written, which left its header without sizes.
            runCatching { RandomAccessFile(part, "rw").use(::seal) }
            part.renameTo(File(queue, name(stamp, index + 1, keep.size)))
        }
        // Muse does not get words sent along with a recording, so what it has to do goes out as messages of their own.
        if (keep.isNotEmpty()) for (number in listOf(keep.size + 1, 0)) File(queue, name(stamp, number, keep.size, "txt")).writeText("")
        bytes = 0
        return keep.size
    }

    /** Which part of how many a queued file is. Part 0 is the message that announces the note, the one after the last says it is complete. */
    data class Part(val note: String, val number: Int, val of: Int) { val opening get() = number == 0; val closing get() = number > of }

    companion object {
        const val HEADER = 44L
        const val BYTES_A_SECOND = Wave.RATE * 2L
        /** As on the Charm. */
        const val LIMIT_SECONDS = 3 * 60 * 60
        const val WARN_SECONDS = LIMIT_SECONDS - 15 * 60
        private const val PART_LEAST = 48 * BYTES_A_SECOND
        private const val PART_MOST = 58 * BYTES_A_SECOND
        fun name(stamp: Long, number: Int, of: Int, kind: String = "wav") = "note-%d-%03d-%03d.%s".format(java.util.Locale.ROOT, stamp, number, of, kind)
        private val pattern = Regex("note-(\\d+)(?:-(\\d+)-(\\d+))?\\.(?:wav|txt)")
        /** Files without a part number are notes queued by an earlier version of the app. */
        fun part(name: String): Part? = pattern.matchEntire(name)?.destructured?.let { (note, number, of) -> Part(note, number.toIntOrNull() ?: 1, of.toIntOrNull() ?: 1) }
    }
}
