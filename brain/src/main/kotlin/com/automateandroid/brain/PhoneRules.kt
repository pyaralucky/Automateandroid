package com.automateandroid.brain

/** Understands simple commands on the phone itself, with no internet. */
object PhoneRules {
    private val politeStart = Regex("""^(?:(?:hey\s+)?jarvis\b[\s,]*)?(?:please\s+)?""", RegexOption.IGNORE_CASE)
    private val politeEnd = Regex("""(?:[\s,]+please)?[\s.!?]*$""", RegexOption.IGNORE_CASE)
    private val call = Regex("""(?:call|phone|ring|dial)\s+(.+)""", RegexOption.IGNORE_CASE)

    /** Null when the text is not a command these rules know. */
    fun understand(text: String): Command? {
        val words = text.trim().replace(politeStart, "").replace(politeEnd, "")
        return call.matchEntire(words)?.let { Command.Call(it.groupValues[1].trim()) }
    }
}
