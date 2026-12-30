package com.automateandroid.brain

/** Something to keep on the phone, in the user's own words. */
data class Remember(val text: String) : Command

/** A question that a note may answer. [about] is the thing asked about, such as "car". */
data class Recall(val about: String) : Command

data class Forget(val about: String) : Command

data object ShowNotes : Command

/** Opens the screen for calling for help. It calls nobody by itself. */
data object Emergency : Command

/** Opens the screen with a few large buttons for the car. */
data object CarMode : Command

/** Understands "remember my car is in B2" and "where is my car?". */
internal object NoteRules {
    private val remember = rule("""(?:remember|note\s+down|(?:make|take|save|add)\s+a\s+note)(?:\s+that\b\s*|\s*[:,]\s*|\s+)(?!(?:to|me|it|when|where|what)\b)(.+)""")
    private val note = rule("""note(?:\s+that\s+|\s*:\s*)(.+)""")
    private val show = rule("""(?:show|open|read|list|what\s+are)\s+(?:me\s+)?(?:all\s+)?(?:my|the)\s+notes""")
    private val recall = listOf(
        rule("""where(?:['’]?s|\s+is|\s+are|\s+did\s+i\s+(?:put|park|keep|leave))\s+(?:my\s+|the\s+)?(.+)"""),
        rule("""(?:what|when|who|which)(?:['’]?s|\s+is|\s+are|\s+was)\s+my\s+(.+)"""),
        rule("""what\s+(?:did\s+i\s+(?:say|note|tell\s+you)|do\s+you\s+(?:know|remember)|do\s+my\s+notes\s+say)\s+about\s+(?:my\s+|the\s+)?(.+)"""),
        rule("""do\s+you\s+remember\s+(?:where\s+|what\s+|when\s+)?(?:my\s+|the\s+)?(.+?)(?:\s+(?:is|are|was))?"""),
    )
    private val forget = rule("""forget\s+(?:about\s+|that\s+|where\s+)?(?:my|the)\s+(.+?)(?:\s+(?:is|are))?""")

    fun understand(words: String): Command? = when {
        show.matches(words) -> ShowNotes
        else -> (remember.matchEntire(words) ?: note.matchEntire(words))?.let { Remember(it.groupValues[1]) }
            ?: forget.matchEntire(words)?.let { Forget(it.groupValues[1]) }
            ?: recall.firstNotNullOfOrNull { it.matchEntire(words) }?.let { Recall(it.groupValues[1]) }
    }

    private fun rule(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)
}
