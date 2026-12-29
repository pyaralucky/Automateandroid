package com.automateandroid.brain

import java.time.LocalTime

/** Understands "alarm at 6:30" and the usual ways of saying it. */
internal object AlarmRules {
    private val hours = listOf(
        "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve",
    )
    private val start =
        Regex("""(?:(?:set|create|add)\s+)?(?:an?\s+|the\s+)?alarm\b|wake\s+me(?:\s+up)?\b""", RegexOption.IGNORE_CASE)
    private val time = Regex(
        """(?:at|for)?\s*(\d{1,2}|${hours.joinToString("|")})(?:\s*[:.]\s*(\d{2})|\s?(\d{2}))?(?:\s*o['’]?clock)?""" +
            """\s*(a\.?\s?m\.?|p\.?\s?m\.?|in the morning|in the afternoon|in the evening|at night|tonight)?""",
        RegexOption.IGNORE_CASE,
    )
    private val tomorrow = Regex("""(?:\s+for|\s+on)?\s+tomorrow\b""", RegexOption.IGNORE_CASE)

    fun understand(words: String): SetAlarm? {
        val alarm = start.matchAt(words, 0) ?: return null
        val rest = words.substring(alarm.range.last + 1)
        val isTomorrow = tomorrow.containsMatchIn(rest)
        // "tomorrow morning" says which half of the day as well.
        val when_ = rest.replace(Regex("""\btomorrow\s+(morning|afternoon|evening)""", RegexOption.IGNORE_CASE)) {
            "tomorrow in the ${it.groupValues[1]}"
        }.replaceFirst(tomorrow, "")
        val moved = Regex("""^(\s*in the \w+)(\s+.+)$""", RegexOption.IGNORE_CASE).replace(when_, "$2$1").trim()
        val (hourText, colonMinute, plainMinute, half) = (time.matchEntire(moved) ?: return null).destructured

        val hour = hourText.toIntOrNull() ?: (hours.indexOf(hourText.lowercase()) + 1)
        val minute = (colonMinute + plainMinute).ifEmpty { "0" }.toInt()
        if (hour > 23 || minute > 59) return null
        if (half.isEmpty()) {
            // 6:30 could be either half of the day. 06:30, 0:30 and 18:30 could not.
            val known = hour == 0 || hour > 12 || hourText.startsWith("0")
            return SetAlarm(LocalTime.of(if (known) hour else hour % 12, minute), known, isTomorrow)
        }
        if (hour !in 1..12) return null
        val morning = half.lowercase().let { it.startsWith("a") && !it.startsWith("at") || it == "in the morning" }
        // "12 at night" is midnight, and so are the small hours after it.
        val smallHours = half.lowercase() in listOf("at night", "tonight") && (hour == 12 || hour < 5)
        return SetAlarm(LocalTime.of(hour % 12 + if (morning || smallHours) 0 else 12, minute), true, isTomorrow)
    }
}
