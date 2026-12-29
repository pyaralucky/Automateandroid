package com.automateandroid.brain

import java.time.DayOfWeek
import java.time.LocalTime

/** Understands "remind me to call Ravi at 5 pm" and "what's on today?". */
internal object ReminderRules {
    private val numbers = listOf(
        "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve",
    )
    private val number = """\d{1,3}|${numbers.joinToString("|")}"""
    private val days = DayOfWeek.entries.joinToString("|") { it.name.lowercase() }

    private val start = rule("""remind\s+me\b|(?:set|create|add|make)\s+(?:an?\s+)?reminder\b|reminder\b""")
    private val link = rule("""\s*[,:]?\s*\b(?:to|about|that|of|for)\b\s*|\s*[,:]\s*|\s+""")
    private val wait = rule("""(?:in|after)\s+(half\s+an|an?|$number)\s*(minute|min|hour|hr|day|week)s?""")
    private val clock = rule(
        """((?:at|by|around|for)\s+)?(\d{1,2}|${numbers.joinToString("|")})(?:\s*[:.]\s*(\d{2})|\s?(\d{2}))?\b""" +
            """(?:\s*o['’]?clock\b)?(?:\s*(a|p)\.?\s?m\b\.?)?""",
    )
    private val day = rule("""(?:(?:on|this|next|coming|for)\s+)?(today|tomorrow|$days)\b""")
    private val part = rule("""(?:in\s+the\s+|this\s+|at\s+)?(morning|afternoon|evening|night|tonight)\b""")

    private val unfinished = rule("""\b(?:about|with|to|from|until|before|after|since|the|my)$""")

    private val agenda = rule(
        """(?:what['’]?s|what\s+is|what\s+do\s+i\s+have|do\s+i\s+have\s+(?:anything|something|any\s+\w+)|show(?:\s+me)?|""" +
            """open|tell\s+me)?\s*(?:(?:on|in|planned|scheduled|happening)\b\s*)?""" +
            """((?:for\s+)?(?:my\s+|the\s+)?(?:calendar|schedule|agenda|plans?|events|meetings|appointments)\b)?\s*""" +
            """(?:(?:on|for)\s+)?(today|tomorrow)?""",
    )

    fun understand(words: String): Command? = remind(words) ?: agenda(words)

    private fun agenda(words: String): Agenda? {
        val found = agenda.matchEntire(words) ?: return null
        val (calendar, day) = found.destructured
        // "Open calendar" is the app, and "today" alone could be a search.
        val asks = words.startsWith("what", ignoreCase = true) || words.startsWith("do ", ignoreCase = true)
        if (day.isEmpty() && !(asks && calendar.isNotEmpty()) || !asks && calendar.isEmpty()) return null
        return Agenda(if (day.equals("tomorrow", ignoreCase = true)) 1 else 0)
    }

    private fun remind(words: String): Remind? {
        val rest = words.substring((start.matchAt(words, 0) ?: return null).range.last + 1)
        val ends = Regex("""\s+|$""").findAll(rest).map { it.range.first }.filter { it > 0 }.toList()
        // The time comes first: "at 5 pm to call Ravi". The longest time that fits is the right one.
        for (end in ends.asReversed()) {
            val time = time(rest.substring(0, end)) ?: continue
            val what = rest.substring(end).trim().trimStart(',', ':').trim()
            return Remind(withoutLink(" $what"), time)
        }
        // Or last: "to call Ravi at 5 pm".
        for (end in ends) {
            val time = time(rest.substring(end)) ?: continue
            val what = withoutLink(rest.substring(0, end))
            // In "ask about Friday at 4 pm" the day belongs to the reminder.
            if (what.isNotEmpty() && !unfinished.containsMatchIn(what)) return Remind(what, time)
        }
        return withoutLink(rest).takeIf { it.isNotEmpty() }?.let { Remind(it, null) }
    }

    private fun withoutLink(text: String): String =
        (link.matchAt(text, 0)?.let { text.substring(it.range.last + 1) } ?: text).trim().trimEnd(',')

    /** Null unless all of [text] says when. */
    private fun time(text: String): ReminderTime? {
        val whole = text.trim().trimEnd(',')
        wait.matchEntire(whole)?.let { found ->
            val (amount, unit) = found.destructured
            val minutes = when (unit.lowercase()) {
                "minute", "min" -> 1L
                "hour", "hr" -> 60L
                "day" -> 24 * 60L
                else -> 7 * 24 * 60L
            }
            val count = when {
                amount.startsWith("half", ignoreCase = true) -> return ReminderTime.After(minutes / 2).takeIf { minutes == 60L }
                amount.startsWith("a", ignoreCase = true) -> 1
                else -> amount.toIntOrNull() ?: (numbers.indexOf(amount.lowercase()) + 1)
            }
            return ReminderTime.After(count * minutes).takeIf { count > 0 }
        }

        var clockFound: MatchResult? = null
        var dayFound: String? = null
        var partFound: String? = null
        var at = 0
        while (at < whole.length) {
            if (whole[at] == ' ' || whole[at] == ',') {
                at++
                continue
            }
            val found = if (clockFound == null) clock.matchAt(whole, at)?.takeIf(::isClock) else null
            if (found != null) {
                clockFound = found
                at = found.range.last + 1
                continue
            }
            val dayHere = if (dayFound == null) day.matchAt(whole, at) else null
            val partHere = if (partFound == null) part.matchAt(whole, at) else null
            val next = dayHere ?: partHere ?: return null
            if (dayHere != null) dayFound = next.groupValues[1].lowercase() else partFound = next.groupValues[1].lowercase()
            at = next.range.last + 1
        }
        val day = when (dayFound) {
            null -> if (partFound == "tonight") Day.Ahead(0) else null
            "today" -> Day.Ahead(0)
            "tomorrow" -> Day.Ahead(1)
            else -> Day.Named(DayOfWeek.valueOf(dayFound.uppercase()))
        }
        return if (clockFound != null) clockTime(clockFound, partFound, day) else dayTime(partFound, dayFound, day)
    }

    /** A bare number is more likely part of the reminder, as in "buy 5 tomorrow". */
    private fun isClock(found: MatchResult): Boolean {
        val (at, _, minutes, _, half) = found.destructured
        return at.isNotEmpty() || minutes.isNotEmpty() || half.isNotEmpty()
    }

    private fun clockTime(found: MatchResult, part: String?, day: Day?): ReminderTime? {
        val (_, hourText, colonMinute, plainMinute, half) = found.destructured
        val hour = hourText.toIntOrNull() ?: (numbers.indexOf(hourText.lowercase()) + 1)
        val minute = (colonMinute + plainMinute).ifEmpty { "0" }.toInt()
        if (hour > 23 || minute > 59) return null
        if (hour == 0 || hour > 12) return if (half.isEmpty()) ReminderTime.Clock(LocalTime.of(hour, minute), true, day) else null
        val night = part == "night" || part == "tonight"
        val smallHours = night && (hour == 12 || hour < 5)
        val morning = when {
            half.isNotEmpty() -> half.equals("a", ignoreCase = true)
            part != null -> part == "morning" || smallHours
            hourText.startsWith("0") -> true
            else -> return ReminderTime.Clock(LocalTime.of(hour % 12, minute), false, day)
        }
        // "12 tonight" is the midnight that comes next, which is already tomorrow's date.
        val realDay = if (half.isEmpty() && smallHours && day == Day.Ahead(0)) null else day
        return ReminderTime.Clock(LocalTime.of(hour % 12 + if (morning) 0 else 12, minute), true, realDay)
    }

    /** "Tomorrow" or "this evening", with no time of day given. */
    private fun dayTime(part: String?, dayText: String?, day: Day?): ReminderTime? {
        val hour = when (part) {
            "morning" -> 9
            "afternoon" -> 14
            "evening" -> 18
            "night", "tonight" -> 20
            else -> if (dayText == null || dayText == "today") return null else 9
        }
        return ReminderTime.Clock(LocalTime.of(hour, 0), true, day)
    }

    private fun rule(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)
}
