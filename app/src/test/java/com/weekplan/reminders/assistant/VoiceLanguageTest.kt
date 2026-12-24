package com.weekplan.reminders.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceLanguageTest {

    @Test
    fun `VoiceLocale exposes expected tags and toggles cleanly`() {
        assertEquals("en-US", VoiceLocale.ENGLISH.tag)
        assertEquals("ar-EG", VoiceLocale.ARABIC.tag)
        assertEquals(VoiceLocale.ARABIC, VoiceLocale.ENGLISH.toggle())
        assertEquals(VoiceLocale.ENGLISH, VoiceLocale.ARABIC.toggle())
    }

    @Test
    fun `normalizeSpokenText trims and collapses whitespace`() {
        assertEquals(
            "add meeting tomorrow",
            VoiceLanguage.normalizeSpokenText("  add   meeting\n\ttomorrow  "),
        )
    }

    @Test
    fun `mergeInputText handles empty existing and spoken text`() {
        assertEquals("gym at 6", VoiceLanguage.mergeInputText("", "  gym   at 6 "))
        assertEquals("hello", VoiceLanguage.mergeInputText("  hello  ", "   "))
    }

    @Test
    fun `mergeInputText appends spoken text after existing text`() {
        assertEquals(
            "Add event ضيف الجيم بكرة",
            VoiceLanguage.mergeInputText("Add event  ", "ضيف   الجيم بكرة"),
        )
    }
}
