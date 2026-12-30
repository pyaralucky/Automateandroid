package com.automateandroid.brain

/** Understands simple commands on the phone itself, with no internet. */
object PhoneRules {
    private val politeStart = rule("""^(?:(?:hey\s+)?jarvis\b[\s,]*)?(?:please\s+)?""")
    private val politeEnd = rule("""(?:[\s,]+please)?[\s.!?]*$""")

    // The message starts after the first of these, and is kept exactly as written.
    private val messageStart = rule("""\s*:\s*|\s+(?:saying|that)\b[\s,:]*""")

    private const val WHATSAPP = """what['’]?s\s?app"""
    private const val SMS = """(?:text|sms|message)"""
    private val call = rule("""(?:(?:make|place|give)\s+(?:a\s+)?(?:phone\s+)?call\s+to|(?:call|phone|ring|dial)(?:\s+(?:up|to|back))?)\s+(.+)""")

    // Tried in order, so that "message Ravi on WhatsApp" is not taken for an SMS.
    private val whatsApp = listOf(
        rule("""$WHATSAPP(?:\s+message)?\s+(?:to\s+)?(.+)"""),
        rule("""send\s+(?:an?\s+)?$WHATSAPP(?:\s+message)?\s+to\s+(.+)"""),
        rule("""(?:send\s+(?:an?\s+)?)?$SMS\s+(?:to\s+)?(.+?)\s+(?:on|in|by|via)\s+$WHATSAPP"""),
    )
    private val sms = listOf(
        rule("""$SMS\s+(?:to\s+)?(.+)"""),
        rule("""send\s+(?:an?\s+)?$SMS\s+to\s+(.+)"""),
    )

    // Where the name ends is worked out later, from the contacts. "Tell me" and "tell him" are left to Claude.
    private const val NOBODY = """(?!(?:me|us|him|her|them|it|the|an?|about|everyone|everybody|your|jarvis)\b)"""
    private val tell = rule("""(?:tell|inform)\s+$NOBODY(.+?)""")
    private val letKnow = rule("""let\s+$NOBODY(.+?)\s+know\s+(?:that\s+)?(.+)""")
    private val bySms = rule("""\s+(?:by|via|on|in)\s+(?:an?\s+)?$SMS$""")
    private val byWhatsApp = rule("""\s+(?:by|via|on|in)\s+$WHATSAPP$""")

    private val navigate = rule(
        """(?:(?:navigate|(?:start\s+|get\s+|show\s+)?(?:navigation|directions)|take\s+me)\s+to|navigate|(?:(?:get\s+|show\s+)?directions|take\s+me)(?=\s+home\b))\s+(.+)""",
    )
    private val open = rule("""(?:open|launch|start)\s+(?:up\s+)?(?:the\s+)?(.+?)(?:\s+app)?""")

    private val emergency = rule(
        """(?:(?:it['’]?s|this\s+is)\s+)?(?:an?\s+)?emergency(?:\s+(?:call|help|mode|screen|contacts?|numbers?))?|s\.?\s?o\.?\s?s|help(?:\s+me)?(?:[\s,!]+help(?:\s+me)?)*|i\s+need\s+help|""" +
            """(?:call|phone|ring|dial|get)\s+(?:up\s+)?(?:for\s+)?(?:me\s+)?(?:the\s+|an?\s+)?(?:police|ambulance|fire\s?(?:brigade|service|department)|emergency(?:\s+(?:services?|number))?|help)""",
    )

    private val carMode = rule("""(?:(?:start|open|show|turn\s+on|switch\s+on|switch\s+to|go\s+to|enter)\s+)?(?:the\s+|my\s+)?(?:car|driving|drive)\s+mode(?:\s+on)?|i['’]?\s?a?m\s+driving(?:\s+now)?""")

    /** Null when the text is not a command these rules know. */
    fun understand(text: String): Command? {
        val words = text.trim().replace(politeStart, "")
        PolishRules.split(words)?.let { (plain, polish) ->
            when (val message = understandPlain(plain)) {
                is Sms -> return message.copy(polish = polish)
                is WhatsApp -> return message.copy(polish = polish)
                else -> Unit
            }
        }
        return understandPlain(words)
    }

    private fun understandPlain(words: String): Command? {
        if (emergency.matches(words.replace(politeEnd, ""))) return Emergency
        if (carMode.matches(words.replace(politeEnd, ""))) return CarMode
        RoutineRules.understand(words.replace(politeEnd, ""))?.let { return it }
        ReminderRules.understand(words.replace(politeEnd, ""))?.let { return it }
        val asked = words.replace(politeEnd, "")
        (ListRules.understand(asked) ?: SpendingRules.understand(asked) ?: MissedCallRules.understand(asked))?.let { return it }
        (NoteRules.understand(words.replace(politeEnd, "")) as? Remember)?.let { return it }
        tellSomeone(words.trim())?.let { return it }
        val start = messageStart.find(words)
        val order = (if (start == null) words else words.substring(0, start.range.first)).replace(politeEnd, "")
        val message = if (start == null) "" else words.substring(start.range.last + 1).trim()

        whatsApp.who(order)?.let { return WhatsApp(it, message) }
        sms.who(order)?.let { return Sms(it, message) }
        val whole = words.replace(politeEnd, "")
        AlarmRules.understand(whole)?.let { return it }
        ControlRules.understand(whole)?.let { return it }
        if (NoteRules.understand(whole) == ShowNotes) return ShowNotes
        navigate.matchEntire(whole)?.let { return Navigate(it.groupValues[1].trim()) }
        open.matchEntire(whole)?.let { return OpenApp(it.groupValues[1].trim()) }
        if (start == null) call.matchEntire(order)?.let { return Call(it.groupValues[1].trim()) }
        // Last, so that "what's my battery level" is not taken for a note.
        return NoteRules.understand(whole)
    }

    /** "Tell Ravi I'm late" goes by WhatsApp, unless the user says "by SMS". */
    private fun tellSomeone(words: String): Command? {
        // Left to the check before Claude, which stops it and says why.
        if (SensitiveCheck.isSensitive(words)) return null
        val sms = bySms.containsMatchIn(words)
        val order = words.replace(bySms, "").replace(byWhatsApp, "")
        val (who, text) = tell.matchEntire(order)?.let { it.groupValues[1] to "" }
            ?: letKnow.matchEntire(order)?.let { it.groupValues[1] to it.groupValues[2] }
            ?: return null
        return if (sms) Sms(who, text) else WhatsApp(who, text)
    }

    private fun List<Regex>.who(order: String) = firstNotNullOfOrNull { it.matchEntire(order) }?.groupValues?.get(1)?.trim()

    private fun rule(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)
}
