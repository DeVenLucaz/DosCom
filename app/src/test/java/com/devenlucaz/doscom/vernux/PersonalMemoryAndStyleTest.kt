package com.devenlucaz.doscom.vernux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PersonalMemoryAndStyleTest {

    @Test
    fun phraseMemoryStrengthensAndPersistsToFile() {
        val tempFile = File.createTempFile("vernux_phrases_test", ".json")
        tempFile.deleteOnExit()

        val mem = PersonalPhraseMemory(maxEntries = 3)
        mem.recordConfirmedAlias("light on bro", "tool_torch_on")
        mem.recordConfirmedAlias("light on bro", "tool_torch_on")
        mem.recordConfirmedAlias("sleepy time", "creature_nap")
        mem.recordConfirmedAlias("sword time", "creature_sword")
        // Adding a 4th item should evict one weakest entry (strength 1)
        mem.recordConfirmedAlias("fish pls", "creature_fish")

        assertEquals(3, mem.size())
        assertEquals(2, mem.lookup("light on bro")?.strength)
        assertTrue(mem.saveToFile(tempFile))

        val loaded = PersonalPhraseMemory(maxEntries = 3)
        assertTrue(loaded.loadFromFile(tempFile))
        assertEquals(3, loaded.size())
        assertEquals("tool_torch_on", loaded.lookup("Light On Bro!")?.intentId)
        assertEquals(2, loaded.lookup("light on bro")?.strength)

        tempFile.delete()
    }

    @Test
    fun userStyleAdaptsToCrispVsPlayfulAndMirrorsSafeEmojis() {
        val crispStyle = UserStyleMemory()
        repeat(8) { crispStyle.observeMessage("torch on", wasCommand = true) }
        assertEquals(StyleTone.CRISP, crispStyle.getPreferredTone())
        assertEquals("Torch on ✓", VernuxResponseFormatter.formatReply("Torch on ✓", "Light beam ready!", crispStyle, "🔦"))

        val playfulStyle = UserStyleMemory()
        repeat(8) { playfulStyle.observeMessage("yay lol torch on!! 🔥", wasCommand = true) }
        assertEquals(StyleTone.PLAYFUL, playfulStyle.getPreferredTone())
        assertEquals("🔥", playfulStyle.getFavoriteEmoji())
        val reply = VernuxResponseFormatter.formatReply("Torch on ✓", "Light beam ready!", playfulStyle)
        assertTrue(reply.contains("Light beam ready!"))
        assertTrue(reply.contains("🔥"))

        val sig = playfulStyle.exportSignal()
        assertEquals(StyleTone.PLAYFUL, sig.preferredTone)
        assertTrue(sig.playfulDelta >= 0.08f)
    }

    @Test
    fun userStylePersistsAndResetsCleanly() {
        val tempFile = File.createTempFile("vernux_style_test", ".json")
        tempFile.deleteOnExit()

        val style = UserStyleMemory()
        repeat(5) { style.observeMessage("haha awesome!! ⚡", wasCommand = false) }
        assertTrue(style.saveToFile(tempFile))

        val restored = UserStyleMemory()
        assertTrue(restored.loadFromFile(tempFile))
        assertEquals(5, restored.totalMessages)
        assertEquals("⚡", restored.getFavoriteEmoji())

        restored.reset()
        assertEquals(0, restored.totalMessages)
        assertNull(restored.getFavoriteEmoji())
        assertNotNull(restored.getSummary())

        tempFile.delete()
    }
}
