package com.automateandroid.brain

/** Finds the words that ask for a better wording, as in "tell Ravi politely in Hindi that I'm late". */
internal object PolishRules {
    private const val KIND = """(?:(?:very|more|really|polite|nice|better|formal|proper|good|kind|friendly|warm|short|brief)\s+)"""
    private val begins = rule("""^(?:send|write|draft|compose|prepare|text|sms|message|tell|inform|let|what['’]?s\s?app)\b""")
    private val draft = rule("""^(?:write|draft|compose|prepare)\s+(?:me\s+)?(?:an?\s+)?($KIND*)(what['’]?s\s?app\s+)?(message|note|reply|text|sms|what['’]?s\s?app)\s+(?=(?:to|in|for)\b)""")
    private val writeTo = rule("""^write\s+to\s+""")
    private val kindOfMessage = rule("""^send\s+(?:an?\s+)?($KIND+)(?=(?:what['’]?s\s?app|text|sms|message)\b)""")

    // Only near the start, where it is about the message and not a part of it.
    private val manner = rule("""^((?:\S+\s+){1,5}?)(?:in\s+an?\s+)?(politely|nicely|formally|polite\s+way|nice\s+way|formal\s+way)\b[\s,]*""")
    private val language = rule("""(?<!\b(?:is|are|was|be|it|speak|talk|written|book|movie|film|song|class|exam)\s)\bin\s+(english|hindi|odia|odiya|oriya)\b[\s,]*""")

    /** The command without those words, and what they ask for. Null if there are none. */
    fun split(words: String): Pair<String, Polish>? {
        if (!begins.containsMatchIn(words)) return null
        var rest = words
        var tone: MessageTone? = null
        draft.find(rest)?.let { found ->
            val (kind, app, what) = found.destructured
            tone = tone(kind)
            // The card offers both ways of sending, so this is only the one it begins with.
            val way = if (app.isEmpty() && what.lowercase() in setOf("text", "sms")) "sms" else "whatsapp message"
            rest = "send a $way " + rest.substring(found.range.last + 1).replace(Regex("^for\\b", RegexOption.IGNORE_CASE), "to")
        } ?: writeTo.find(rest)?.let {
            tone = MessageTone.Polite
            rest = "send a whatsapp message to " + rest.substring(it.range.last + 1)
        } ?: kindOfMessage.find(rest)?.let {
            tone = tone(it.groupValues[1])
            rest = rest.removeRange(it.groups[1]!!.range)
        }
        manner.find(rest)?.let {
            tone = MessageTone.Polite
            rest = it.groupValues[1] + rest.substring(it.range.last + 1)
        }
        val spoken = language.find(rest)?.takeIf { found ->
            rest.substring(0, found.range.first).split(' ').count { it.isNotEmpty() } <= 7 || rest.substring(found.range.last + 1).all { !it.isLetterOrDigit() }
        }
        if (spoken != null) rest = rest.removeRange(spoken.range).trim()
        if (tone == null && spoken == null) return null
        // "Send a message in Hindi to Ravi" has lost its middle, but still reads "send a message to Ravi".
        return rest to Polish(spoken?.let { language(it.groupValues[1]) }, tone ?: MessageTone.Polite)
    }

    private fun tone(words: String) = when {
        "friendly" in words.lowercase() || "warm" in words.lowercase() -> MessageTone.Friendly
        "short" in words.lowercase() || "brief" in words.lowercase() -> MessageTone.Short
        else -> MessageTone.Polite
    }

    private fun language(name: String) = when (name.lowercase()) {
        "english" -> MessageLanguage.English
        "hindi" -> MessageLanguage.Hindi
        else -> MessageLanguage.Odia
    }

    private fun rule(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)
}
