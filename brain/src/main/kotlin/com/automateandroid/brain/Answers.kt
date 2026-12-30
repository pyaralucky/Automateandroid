package com.automateandroid.brain

import java.time.LocalTime
import java.time.MonthDay

/** Understands short answers to a question that Jarvis asked. [options] are ways one answer could have been heard, best first. */
object Answers {
    private val yes = rule(
        """(?:(?:yes|yeah|yep|yup|ya|ok|okay|sure|haan|haa|ha|ji|correct|right|please)[\s,]*)*""" +
            """(?:yes|yeah|yep|yup|ya|ok|okay|sure|haan|haa|ji|correct|right|confirm|go\s+ahead|do\s+it|send(?:\s+it)?|call(?:\s+(?:him|her|them|now))?)""",
    )
    private val no = rule(
        """(?:(?:no|nope|nah|nahi|nahin)[\s,]*)*(?:no|nope|nah|nahi|nahin|cancel(?:\s+it)?|stop|don['’]?t(?:\s+\w+){0,2}|do\s+not(?:\s+\w+){0,2}|""" +
            """never\s?mind|neither|none(?:\s+of\s+(?:them|these|those))?|leave\s+it)""",
    )
    private val places = listOf(
        listOf("first", "1st", "one", "1"),
        listOf("second", "2nd", "two", "2"),
        listOf("third", "3rd", "three", "3"),
        listOf("fourth", "4th", "four", "4"),
        listOf("fifth", "5th", "five", "5"),
    )
    private val place = rule("""(?:the\s+)?(?:number\s+|option\s+)?(\w+)(?:\s+(?:one|number|contact|name))?""")
    private val politeness = rule("""\s*[,.!?]*\s*(?:please|jarvis)?[\s,.!?]*$""")

    /**
     * Null unless the answer is clear. A yes can start a call, so the best way of hearing it has to be
     * a yes, and none of the others may be a no.
     */
    fun yesOrNo(options: List<String>): Boolean? {
        val best = verdict(options.firstOrNull() ?: return null) ?: return null
        return best.takeIf { options.none { verdict(it) == !best } }
    }

    /** "The second one" is 1. Null if it names no place below [count]. */
    fun place(options: List<String>, count: Int): Int? = options.firstNotNullOfOrNull { option ->
        val word = place.matchEntire(option.tidy())?.groupValues?.get(1)?.lowercase()
        if (word == "last") count - 1 else places.indexOfFirst { word in it }.takeIf { it in 0 until count }
    }

    /** "At 5 pm", "in 10 minutes" or "tomorrow morning". */
    fun time(options: List<String>): ReminderTime? =
        options.firstNotNullOfOrNull { ReminderRules.time(it.tidy()) ?: ReminderRules.time("at " + it.tidy()) }

    /** A date as people write it, such as "5 March 1990" or "5/3". The year does not matter. */
    fun date(text: String): MonthDay? = ReminderRules.date(text)

    /** When something is due each month or year, such as "the 10th of every month" or "15 March". Null with a year in it. */
    fun due(text: String): Day? = RoutineRules.due(text)

    /** A time of day that can only mean one thing. "9" could be morning or evening, so it is null. */
    fun clock(text: String): LocalTime? = RoutineRules.clock(text)

    private fun verdict(option: String): Boolean? = option.tidy().let {
        when {
            no.matches(it) -> false
            yes.matches(it) -> true
            else -> null
        }
    }

    private fun String.tidy() = trim().replace(politeness, "")

    private fun rule(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)
}
