package dev.cameronpak.muser1

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class NoteFilesTest {
    @get:Rule val folder = TemporaryFolder()
    private val draft get() = File(folder.root, "draft")
    private val queue get() = File(folder.root, "queue")
    private val sounds get() = queue.listFiles()!!.filter { it.extension == "wav" }.sortedBy { it.name }
    private val second = ByteArray(Wave.RATE * 2)
    private fun NoteFiles.record(seconds: Int, quiet: Boolean = false) = repeat(seconds) { write(second, second.size, quiet) }
    private fun sound(file: File) = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN).let { wav ->
        assertEquals(file.length().toInt() - 8, wav.getInt(4)); assertEquals(file.length().toInt() - 44, wav.getInt(40)); wav.getInt(40) / second.size }

    @Test fun shortNoteIsOneFile() {
        val note = NoteFiles(draft, queue)
        note.record(10); assertEquals(10, note.seconds)
        assertEquals(1, note.finish(5))
        assertEquals(listOf("note-5-000-001.txt", "note-5-001-001.wav", "note-5-002-001.txt"), queue.list()!!.sorted())
        assertEquals(10, sound(sounds[0])); assertEquals(0, note.seconds)
    }
    @Test fun longNoteIsCutBelowWhatMuseTakesAndLosesNothing() {
        val note = NoteFiles(draft, queue)
        note.record(130)
        assertEquals(3, note.finish(5))
        val files = sounds
        assertEquals(130, files.sumOf(::sound))
        assertTrue(files.all { it.length() <= 2 * 1024 * 1024 && sound(it) <= Wave.MAX_SECONDS })
        assertEquals(NoteFiles.Part("5", 3, 3), NoteFiles.part(files.last().name))
    }
    @Test fun itIsCutWhereNobodySpeaks() {
        val note = NoteFiles(draft, queue)
        note.record(50); note.record(1, quiet = true); note.record(5)
        assertEquals(2, note.finish(5))
        assertEquals(listOf(51, 5), sounds.map(::sound))
    }
    @Test fun pausedNoteGoesOnAfterTheAppWasClosed() {
        NoteFiles(draft, queue).record(7) // never closed: the app was killed
        val again = NoteFiles(draft, queue)
        assertEquals(7, again.seconds)
        again.record(3)
        assertEquals(2, again.finish(5))
        assertEquals(10, sounds.sumOf(::sound))
    }
    @Test fun discardedAndEmptyNotesLeaveNothing() {
        val note = NoteFiles(draft, queue)
        note.record(3); note.discard()
        assertEquals(0, note.finish(5)); assertEquals(0, queue.list()!!.size); assertEquals(0, draft.list()!!.size)
    }
    @Test fun stopsAtThreeHours() {
        val note = NoteFiles(draft, queue); val minute = ByteArray(second.size * 50)
        repeat(220) { note.write(minute, minute.size, false) }
        assertTrue(note.full); assertEquals(NoteFiles.LIMIT_SECONDS, note.seconds); note.discard()
    }
    @Test fun notesQueuedByOlderVersionsStillGoOut() {
        assertEquals(NoteFiles.Part("1765000000000", 1, 1), NoteFiles.part("note-1765000000000.wav"))
        assertNull(NoteFiles.part("note-1-002.tmp"))
        assertTrue(NoteFiles.part(NoteFiles.name(1, 0, 3, "txt"))!!.opening); assertTrue(NoteFiles.part(NoteFiles.name(1, 4, 3, "txt"))!!.closing); assertFalse(NoteFiles.part(NoteFiles.name(1, 3, 3))!!.closing)
        assertTrue(NoteFiles.name(10, 2, 12) < NoteFiles.name(10, 11, 12))
    }
}
