package dev.cameronpak.muser1

import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class TaskStoreTest {
    @Test fun linesBecomeTasksWithTheOpenOnesFirst() {
        val tasks = TaskStore.parse("done | Book the table\n- Running | Compare flights | 3 of 5 sites | so far\n\nwaiting|Pick a date")
        assertEquals(listOf(MuseTask.State.RUNNING, MuseTask.State.WAITING, MuseTask.State.DONE), tasks.map { it.state })
        assertEquals(MuseTask(MuseTask.State.RUNNING, "Compare flights", "3 of 5 sites | so far"), tasks[0])
        assertTrue(TaskStore.parse("  ").isEmpty())
    }
    @Test fun badLinesAreRefused() {
        for (bad in listOf("Compare flights", "running", "running | ", "someday | x", "done | x\n".repeat(TaskStore.MOST + 1)))
            assertThrows(bad, IllegalArgumentException::class.java) { TaskStore.parse(bad) }
    }
    @Test fun theListIsKeptWholeAndKnowsWhenItIsOld() {
        val dir = Files.createTempDirectory("tasks").toFile()
        try {
            val empty = TaskStore(dir.resolve("none.json")); assertEquals(0L, empty.updated); assertTrue(empty.all().isEmpty())
        } finally { dir.deleteRecursively() }
        assertFalse(TaskStore.isOld(0, 5_000_000)); assertFalse(TaskStore.isOld(1_000, 30_000)); assertTrue(TaskStore.isOld(1_000, 70_000))
    }
}
