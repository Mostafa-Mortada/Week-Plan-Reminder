package com.weekplan.reminders.assistant

enum class VoiceLocale(val tag: String) {
    ENGLISH("en-US"),
    ARABIC("ar-EG");

    fun toggle(): VoiceLocale = if (this == ENGLISH) ARABIC else ENGLISH
}

object VoiceLanguage {
    private val whitespaceRegex = Regex("\\s+")

    fun normalizeSpokenText(text: String): String =
        text.trim().replace(whitespaceRegex, " ")

    fun mergeInputText(existing: String, spoken: String): String {
        val base = existing.trim()
        val addition = normalizeSpokenText(spoken)
        return when {
            addition.isEmpty() -> base
            base.isEmpty() -> addition
            else -> "$base $addition"
        }
    }
}
