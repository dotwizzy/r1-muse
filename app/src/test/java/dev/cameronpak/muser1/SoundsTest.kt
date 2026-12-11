package dev.cameronpak.muser1

import dev.cameronpak.muser1.transport.isWork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundsTest {
    @Test fun soundsAreShortClickFreeAndNeverClipped() {
        for (sound in Sound.entries) {
            val samples = sound.render(); val peak = samples.maxOf { kotlin.math.abs(it.toInt()) }
            assertTrue("$sound is ${samples.size} samples", samples.size in Sound.RATE / 20..Sound.RATE * 3 / 2)
            assertTrue("$sound peaks at $peak", peak in 1500..24000)
            assertEquals("$sound starts with a click", 0, samples.first().toInt())
            assertTrue("$sound ends with a click", kotlin.math.abs(samples.last().toInt()) < 200)
        }
    }
    @Test fun anyKindOfWorkCountsAsWork() {
        for (code in listOf("working", "making_something", "waiting_for_subagents", "something_new")) assertTrue(code, isWork(code))
        for (code in listOf("", "online", "responding", "needs_approval", "out_of_credits")) assertFalse(code, isWork(code))
    }
}
