package dev.cameronpak.muser1

import dev.cameronpak.muser1.transport.CharmCommands
import dev.cameronpak.muser1.transport.ChatLine
import dev.cameronpak.muser1.transport.chatLines
import dev.cameronpak.muser1.transport.isNotePartAnswer
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CharmFeaturesTest {
    @Test fun correctionKeepsGreysAndHelpsTellColoursApart() {
        for (fix in ColourFix.entries) fix.matrix?.toList()?.chunked(3)?.forEach { row -> assertEquals(fix.name, 1f, row.sum(), .002f) }
        assertNull(ColourFix.OFF.matrix)
        // Pure red, for an eye weak in green, gains light in the channels that eye can use.
        val green = ColourFix.GREEN.matrix!!
        assertEquals(1f, green[0], .001f); assertTrue(green[6] > .3f)
        assertEquals(ColourFix.BLUE, ColourFix.of("blue")); assertEquals(ColourFix.OFF, ColourFix.of("nonsense"))
    }
    @Test fun aSpaceNeedsATitleAndSomethingToSay() {
        val space = SpaceStore.read(JSONObject("""{"title":"Daily Quote","body":"Less is more.","value":null}"""), 9)
        assertEquals(Space("daily-quote", "Daily Quote", "", "Less is more.", 9), space)
        assertEquals("città-oggi", SpaceStore.read(JSONObject("""{"title":"Città, oggi!","value":"18°"}"""), 0).id)
        for (bad in listOf("""{"body":"x"}""", """{"title":"x"}""", """{"title":"!!","value":"1"}"""))
            assertThrows(IllegalArgumentException::class.java) { SpaceStore.read(JSONObject(bad), 0) }
    }
    @Test fun everyCommandIsDescribed() = CharmCommands.specs.forEach { (name, spec) ->
        assertTrue(name, spec.getString("description").length > 40 && spec.has("required") && spec.has("optional") && spec.getInt("timeout_ms") >= 15000)
    }
    @Test fun historyShowsBothSidesOnceAndOldestFirst() {
        val history = JSONObject("""{"ok":true,"result":{"chat_events":[
            {"seq":4,"event_name":"message.assistant","payload":{"message_id":"b","content":"It is 15."}},
            {"seq":3,"event_name":"message.assistant","payload":{"message_id":"b","content":"It is"}},
            {"seq":2,"event_name":"message.user","message_id":"a","display_text":"What is 23 minus 8?\n[file:audio/wav voice_note.wav]"},
            {"seq":1,"event_name":"message.user","message_id":"z","display_text":"[Voice note]"},
            {"seq":5,"event_name":"tool.call","payload":{}}]}}""")
        assertEquals(listOf(ChatLine(true, "What is 23 minus 8?"), ChatLine(false, "It is 15.")), chatLines(history))
        assertEquals(emptyList<ChatLine>(), chatLines(JSONObject("{}")))
    }
    @Test fun partsOfALongNoteStayOutOfTheHistory() {
        // The history holds what was said in a part, not the request sent along with it, so a part is known by its id.
        fun event(seq: Int, own: Boolean, text: String) = JSONObject().put("seq", seq).put("event_name", if (own) "message.user" else "message.assistant").put("message_id", "m$seq")
            .let { if (own) it.put("display_text", text) else it.put("payload", JSONObject().put("content", text)) }
        val rows = listOf(event(1, true, "The dinner is on Saturday"), event(2, false, "Ok, noted: dinner on Saturday"), event(3, true, ""), event(4, false, "OK"), event(5, false, "Your flight is late"),
            event(6, true, "That was the note"), event(7, false, "Summary"))
        val history = JSONObject().put("result", JSONObject().put("chat_events", org.json.JSONArray(rows)))
        assertEquals(listOf("Your flight is late", "That was the note", "Summary"), chatLines(history, setOf("m1", "m3")).map { it.text })
        assertEquals(6, chatLines(history).size)
    }
    @Test fun onlyAnAcknowledgementEndsAPartOfALongNote() {
        assertTrue(isNotePartAnswer(" **OK**! ", true)); assertTrue(isNotePartAnswer("Ok, segnato anche questo pezzo.", false))
        assertFalse(isNotePartAnswer("Ok, your flight is late", true)); assertFalse(isNotePartAnswer("Okra is on the list", false))
    }
    @Test fun noteMessagesAreInItalian() {
        assertTrue(ItalianText.of("I am about to send a voice note from my Rabbit r1. Number of recordings: 5. Until I write that it is complete, do nothing with them and answer each one only with: OK").contains("Numero di registrazioni: 5. "))
        assertTrue(ItalianText.of("The voice note is complete. Put all its recordings together and save them as one note, then answer with a short summary and the tasks you found.").startsWith("La nota vocale è completa."))
    }
}
