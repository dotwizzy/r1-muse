package dev.cameronpak.muser1

import dev.cameronpak.muser1.transport.ReplyTracker
import dev.cameronpak.muser1.transport.reminderDue
import java.time.ZonedDateTime
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderDueTest {
    private val now = ZonedDateTime.parse("2026-12-11T14:00:00+01:00[Europe/Rome]")
    private fun due(json: String) = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(reminderDue(JSONObject(json), now)), now.zone).toLocalDateTime().toString()

    @Test fun ringsAtTheTimeMuseGives() {
        assertEquals("2026-12-11T14:20", due("""{"hour":14,"minute":20}"""))
        assertEquals("2026-12-12T09:00", due("""{"hour":9,"minute":0}"""))
        assertEquals("2026-12-24T18:30", due("""{"hour":18,"minute":30,"date":"2026-12-24"}"""))
    }
    @Test fun refusesWhatCannotRing() {
        for (json in listOf("""{"hour":25,"minute":0}""", """{"minute":5}""", """{"hour":9,"minute":0,"date":"2026-12-11"}""", """{"hour":9,"minute":0,"date":"tomorrow"}"""))
            assertTrue(json, runCatching { reminderDue(JSONObject(json), now) }.exceptionOrNull() is IllegalArgumentException)
    }
    @Test fun knowsTheOwnersMessagesFromOtherDevices() {
        var elsewhere = 0
        val tracker = ReplyTracker { _, _, _ -> }.also { it.onElsewhere = { elsewhere++ } }
        fun user(id: String) = tracker.event(JSONObject().put("type", "event").put("event", "message.user").put("payload", JSONObject().put("message_id", id)).toString())
        user("phone1"); assertEquals(1, elsewhere)
        tracker.begin(); tracker.ack("""{"message_id":"mine"}"""); user("mine"); assertEquals(1, elsewhere)
        user("phone2"); assertEquals(2, elsewhere)
    }
}
