package dev.cameronpak.muser1.transport

import org.json.JSONObject

/** When a reminder set by Muse comes up, in milliseconds. Throws, with words for Muse, when the time is wrong or past. */
internal fun reminderDue(params: JSONObject, now: java.time.ZonedDateTime): Long {
    val hour = params.optInt("hour", -1); val minute = params.optInt("minute", -1)
    require(hour in 0..23 && minute in 0..59) { "hour must be 0 to 23 and minute 0 to 59" }
    val date = params.optString("date").takeIf { it.isNotBlank() && it != "null" }
    val day = date?.let { requireNotNull(runCatching { java.time.LocalDate.parse(it) }.getOrNull()) { "date must be YYYY-MM-DD" } }
    val at = (day ?: now.toLocalDate()).atTime(hour, minute).atZone(now.zone)
    if (at.isAfter(now)) return at.toInstant().toEpochMilli()
    require(day == null) { "that time is past: it is now " + now.toLocalDateTime().withNano(0) }
    return at.plusDays(1).toInstant().toEpochMilli()
}

/** Local addition: the device commands that give Muse what a Muse Charm lets it do, beyond the cards and clocks. */
internal object CharmCommands {
    private fun field(type: String, description: String) = JSONObject().put("type", type).put("description", description)
    private fun fields(vararg all: Pair<String, JSONObject>) = JSONObject().apply { all.forEach { put(it.first, it.second) } }
    private fun command(description: String, required: JSONObject = JSONObject(), optional: JSONObject = JSONObject(), timeout: Int = 15000) =
        JSONObject().put("description", description).put("required", required).put("optional", optional).put("timeout_ms", timeout)

    val specs: Map<String, JSONObject> = linkedMapOf(
        "notes.open" to command("Open the voice-notes recorder on this device. Use it when the owner says start taking notes, record this meeting, or similar. Recording does not begin by itself: the owner has to tap the red button. A note lasts up to three hours and reaches you as voice messages once they send it."),
        "device.settings" to command("Read or change this device's settings. With no parameters it only reports them. Use it when the owner asks for a louder or quieter voice, a brighter screen, larger text, colour correction, silent mode and the like. Returns all settings as they are afterwards.",
            optional = fields(
                "volume_percent" to field("integer", "Loudness of your voice, 0 to 100."),
                "spoken_replies" to field("boolean", "False is silent mode: replies are shown but not spoken."),
                "do_not_disturb" to field("boolean", "True keeps your messages and reminders silent and dark; they wait on the device for later. Alarms and timers still ring."),
                "sound_effects" to field("boolean", "The small sounds of the interface, e.g. when the microphone opens. Silent mode turns them off too."),
                "brightness_percent" to field("integer", "Screen brightness, 10 to 100; 0 hands it back to Android."),
                "text_size" to field("integer", "Size of the text in the conversation, 1 (small) to 5 (largest)."),
                "colour_correction" to field("string", "off, red, green, blue (the colour the owner's eyes are weak in) or grey."),
                "screen_timeout_seconds" to field("integer", "How long the screen stays on: 30, 60, 120, 300, or 0 for always."),
                "turn_when_upside_down" to field("boolean", "Whether the screen turns over when the device is held upside down."),
                "double_press" to field("string", "What two presses of the side button open: call or camera."))),
        "device.location" to command("Where this device is now: latitude, longitude, accuracy in metres and the age of the reading. Use it for nearby places, directions and local weather. It fails unless the owner has switched on Settings > Security > Location for Muse. Indoors it can take up to 25 seconds or find nothing.", timeout = 40000),
        "device.ring" to command("Help the owner find this device: it rings at full volume, lights up and shows a message until someone taps Found it. Use it when the owner, on another device, says they cannot find or have lost the Rabbit.",
            optional = fields(
                "seconds" to field("integer", "How long to ring, 5 to 120. Default 60. 0 stops the ringing and takes the message away."),
                "message" to field("string", "Up to 120 characters to show whoever finds it, e.g. a phone number the owner gave for this. It stays on the screen, also after a restart, until Found it is tapped."))),
        "card.set" to command("Put a card on this device's dashboard, where it stays, or update it. Use it when the owner asks for a card or for something to keep an eye on: a daily quote, share prices, a countdown, the next train. Call it again with the same id whenever the facts change; if they should stay fresh, schedule that for yourself.",
            required = fields("title" to field("string", "Up to 40 characters.")),
            optional = fields(
                "id" to field("string", "A short stable name, e.g. daily-quote. The title is used if it is missing."),
                "value" to field("string", "The one large figure or phrase, up to 24 characters, e.g. 18° or +2.4%."),
                "body" to field("string", "Up to 400 characters, lines separated by line breaks. value or body is needed."),
                "show" to field("boolean", "True to open the card on the screen now."))),
        "card.list" to command("List the cards on this device's dashboard with their ids, texts and the time each was last updated."),
        "tasks.set" to command("Write the list on this device's Tasks page: what you are working on, what waits for the owner, what is scheduled and what you finished lately. It replaces the whole list, so send every task. Use it when the owner asks to see or refresh their tasks on the Rabbit, and afterwards whenever one starts, needs them or ends.",
            required = fields("tasks" to field("string", "One task to a line, at most 20, as: state | title | detail. state is running, waiting (for the owner), scheduled or done; title up to 80 characters; detail, optional, up to 160, e.g. when it runs next. An empty string if there are none."))),
        "card.remove" to command("Remove one card from this device's dashboard.", required = fields("id" to field("string", "The card's id, from card.list."))),
    )
    const val GUIDE = """
Voice notes: notes.open shows the recorder for meetings and long thoughts, up to three hours. The owner starts it with a tap. A long note arrives as several voice messages numbered "part 2 of 5": wait for the last one, then save the whole as one note.

Cards: the owner's dashboard of small text cards, opened with a swipe to the left. They are not Spaces: when the owner asks for a Space, a game or an app, build a real Space, which this device opens and runs. Write and refresh cards with card.set, see them with card.list, remove them with card.remove.

Tasks: tasks.set writes the whole list on the Tasks page. List only real tasks of yours, never invented ones.

Settings: device.settings reads and changes volume, silent mode, brightness, text size, colour correction, screen timeout and what a double press does. Change them when asked instead of explaining where the setting is.

Location: device.location reports where the device is, if the owner allowed it.

Lost: device.ring makes the device ring and show a message.
"""
}
