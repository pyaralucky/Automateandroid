package com.automateandroid.brain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** Everyday help that stays on the phone. */
sealed interface DailyCommand : Command

enum class ListName { Shopping, ToDo }

data class AddToList(val list: ListName, val items: List<String>) : DailyCommand

data class TakeOffList(val list: ListName, val item: String) : DailyCommand

data class ShowList(val list: ListName) : DailyCommand

/** The user still has to agree before anything is removed. */
data class ClearList(val list: ListName) : DailyCommand

/** [paise] is the amount in hundredths of a rupee. [what] is empty if the user did not say. */
data class Spend(val paise: Long, val what: String, val daysAgo: Int = 0) : DailyCommand

/** [about] is empty for everything. */
data class ShowSpending(val period: Period, val about: String = "") : DailyCommand

/** Water every [hours] hours, from [from] to [to]. */
data class DrinkWater(val hours: Int, val from: LocalTime, val to: LocalTime) : DailyCommand

/** Something to pay or renew each month or each year. Jarvis only reminds, and never pays. */
data class AddBill(val name: String, val day: Day) : DailyCommand

/** Calls the newest missed caller, once the user has agreed. */
data object CallBack : DailyCommand

data object ShowMissedCalls : DailyCommand

enum class Period {
    Today, Yesterday, ThisWeek, LastWeek, ThisMonth, LastMonth, ThisYear, LastYear;

    /** Weeks start on Monday. */
    fun days(today: LocalDate): ClosedRange<LocalDate> {
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val month = today.withDayOfMonth(1)
        val year = today.withDayOfYear(1)
        return when (this) {
            Today -> today..today
            Yesterday -> today.minusDays(1)..today.minusDays(1)
            ThisWeek -> monday..monday.plusDays(6)
            LastWeek -> monday.minusWeeks(1)..monday.minusDays(1)
            ThisMonth -> month..month.plusMonths(1).minusDays(1)
            LastMonth -> month.minusMonths(1)..month.minusDays(1)
            ThisYear -> year..year.plusYears(1).minusDays(1)
            LastYear -> year.minusYears(1)..year.minusDays(1)
        }
    }
}

/** Understands "add milk to my shopping list". */
internal object ListRules {
    private const val KIND = """(shopping|grocery|groceries|(?:to|2)[\s-]?do|tasks?)\s+list"""
    private const val LIST = """(?:my\s+|the\s+|our\s+)?(?:$KIND|list)"""
    private val add = rule("""(?:add|put|write)\s+(.+?)\s+(?:to|on|onto|in|into)\s+$LIST""")
    private val addAfter = rule("""(?:add|put|write)\s+(?:to|on|onto|in|into)\s+$LIST\s*[:,]?\s+(.+)""")
    private val clear = rule("""(?:clear|empty|erase|delete)\s+(?:out\s+)?(?:(?:everything|all)\s+(?:on|in|from|of)\s+)?$LIST""")
    private val takeOff = rule("""(?:remove|delete|take|cross|tick|strike|scratch)\s+(?:off\s+|out\s+)?(.+?)\s+(?:off\s+|out\s+)?(?:from|of|off|on)\s+$LIST""")
    private val show = listOf(
        rule("""(?:what['’]?s|what\s+is|what\s+do\s+i\s+have)\s+(?:on|in)\s+$LIST"""),
        rule("""(?:show|open|read|see)\s+(?:me\s+|out\s+)?$LIST"""),
        rule("""(?:what['’]?s\s+)?(?:my\s+|the\s+)?$KIND"""),
        rule("""what\s+(?:do\s+i\s+(?:need|have)\s+to|should\s+i)\s+buy()"""),
    )
    private val between = rule("""\s*,\s*(?:and\s+)?|\s+and\s+""")

    fun understand(words: String): Command? {
        clear.matchEntire(words)?.let { return ClearList(name(it.groupValues[1])) }
        takeOff.matchEntire(words)?.let { return TakeOffList(name(it.groupValues[2]), it.groupValues[1]) }
        addAfter.matchEntire(words)?.let { return add(name(it.groupValues[1]), it.groupValues[2]) }
        add.matchEntire(words)?.let { return add(name(it.groupValues[2]), it.groupValues[1]) }
        return show.firstNotNullOfOrNull { it.matchEntire(words) }?.let { ShowList(name(it.groupValues[1])) }
    }

    // "Call Ravi and pay the rent" can be one task, but "milk and eggs" are two things to buy.
    private fun add(list: ListName, items: String): AddToList? =
        (if (list == ListName.Shopping) items.split(between) else listOf(items))
            .map { it.trim() }.filter { it.isNotEmpty() }.takeIf { it.isNotEmpty() }?.let { AddToList(list, it) }

    private fun name(kind: String) =
        if (kind.startsWith("t", ignoreCase = true) || kind.startsWith("2")) ListName.ToDo else ListName.Shopping

    private fun rule(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)
}

/** Understands "I spent 250 on petrol" and "how much did I spend this month?". */
internal object SpendingRules {
    private val small = listOf(
        "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen",
        "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
    )
    private val tens = listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")
    private val big = mapOf("hundred" to 100L, "thousand" to 1_000L, "k" to 1_000L, "lakh" to 100_000L, "lakhs" to 100_000L)

    private val word = "(?:a(?=\\s+(?:hundred|thousand|lakh))|" + (small + tens + listOf("hundred", "thousand", "lakhs?")).joinToString("|") + ")\\b"
    private val amount = """(?:(?:rs\b\.?|inr\b|₹|rupees\b)\s*)?(?<amount>\d[\d,]*(?:\.\d{1,2})?(?:\s*(?:k|hundred|thousand|lakhs?)\b)?|$word(?:[\s-]+(?:and\s+)?$word)*)""" +
        """(?:\s*(?:/-|rs\b\.?|inr\b|rupees?\b|bucks\b))?"""
    private const val I = """(?:(?:i|we|i['’]?ve|i\s+have)\s+)?(?:just\s+)?"""
    private const val WHAT = """(?<what>.+)"""
    private val spend = listOf(
        rule("""$I(?:spent|paid|gave)\s+$amount(?:\s+(?:on|for|at|to|in)\s+$WHAT)?"""),
        rule("""${I}bought\s+(?<what>.+?)\s+(?:for|at)\s+$amount"""),
        rule("""(?:add|log|record|note)\s+(?:an?\s+)?expenses?(?:\s+of)?\s*[:,]?\s+$amount(?:\s+(?:(?:on|for|at)\s+)?$WHAT)?"""),
        rule("""(?:add|log|record|note)\s+(?:an?\s+)?expenses?(?:\s+(?:of|for))?\s*[:,]?\s+(?<what>.+?)\s+$amount"""),
        rule("""(?:add|log|record)\s+$amount\s+(?:to|in)\s+(?:my\s+)?expenses(?:\s+(?:on|for|at)\s+$WHAT)?"""),
        rule("""(?:add|log|record)\s+$amount\s+(?:on|for|at)\s+(?<what>.+?)(?:\s+(?:to|in)\s+(?:my\s+)?expenses)?"""),
    )
    private val dayFirst = rule("""^(today|yesterday)\b[\s,]*""")
    private val dayLast = rule("""[\s,]+(today|yesterday)$""")

    private const val PERIOD = """(today|yesterday|(?:this|last)\s+(?:week|month|year))"""
    private val ask = rule(
        """(?:how\s+much\s+(?:money\s+)?(?:(?:did|have)\s+i|i)\s+spen[dt]|what\s+(?:did|have)\s+i\s+spen[dt]|""" +
            """(?:(?:show|open|read|list|see|what\s+are|what['’]?s|what\s+is)\s+(?:me\s+)?)?(?:(?:my|the|all|total)\s+)*(?:expenses?|spending))""" +
            """(?:\s+(?:on|for|at)\s+(?!$PERIOD$)(.+?))?(?:\s+(?:for\s+|in\s+|of\s+)?$PERIOD)?""",
    )

    fun understand(words: String): Command? {
        ask.matchEntire(words)?.let { found ->
            return ShowSpending(period(found.groupValues[3]), found.groupValues[2])
        }
        val day = dayFirst.find(words) ?: dayLast.find(words)
        val order = if (day == null) words else words.removeRange(day.range)
        val found = spend.firstNotNullOfOrNull { it.matchEntire(order) } ?: return null
        val paise = paise(found.groups["amount"]!!.value) ?: return null
        return Spend(paise, found.groups["what"]?.value.orEmpty().trim(), if (day != null && "yesterday" in day.value.lowercase()) 1 else 0)
    }

    private fun period(text: String): Period {
        val name = text.lowercase().filterNot(Char::isWhitespace)
        return Period.entries.firstOrNull { it.name.lowercase() == name } ?: Period.ThisMonth
    }

    /** "1,250.50", "2 thousand" or "two hundred and fifty", in paise. Null for nothing or far too much. */
    private fun paise(text: String): Long? {
        val parts = text.lowercase().replace(",", "").replace(Regex("""(?<=\d)(?=k)"""), " ").split(Regex("""[\s-]+""")).filter { it != "and" }
        val first = parts.first().toBigDecimalOrNull()
        val rupees = if (first != null) {
            (parts.getOrNull(1)?.let { big.getValue(it) } ?: 1L).toBigDecimal() * first
        } else {
            var total = 0L
            var part = 0L
            for (word in parts) {
                val size = big[word]
                when {
                    word == "a" -> part = 1
                    size == 100L -> part = maxOf(part, 1) * size
                    size != null -> {
                        total += maxOf(part, 1) * size
                        part = 0
                    }
                    word in small -> part += small.indexOf(word)
                    else -> part += (tens.indexOf(word) + 2) * 10
                }
            }
            (total + part).toBigDecimal()
        }
        return rupees.movePointRight(2).toBigInteger().takeIf { it.signum() > 0 && it.bitLength() < 40 }?.toLong()
    }

    private fun rule(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)
}

/** Understands "call back my last missed call". */
internal object MissedCallRules {
    private val back = rule("""(?:call|phone|ring|dial)\s+back(?:\s+(?:(?:my|the)\s+)?(?:last\s+|latest\s+|recent\s+)?(?:missed\s+(?:call|caller|number)))?|""" +
        """(?:return|call)\s+(?:back\s+)?(?:(?:my|the)\s+)?(?:last\s+|latest\s+|recent\s+)?missed\s+(?:call|caller|number)(?:\s+back)?""")
    private val show = rule("""(?:show|open|read|list|see|check)?\s*(?:me\s+)?(?:(?:my|the|any|all|recent)\s+)*missed\s+calls|(?:do\s+i\s+have|are\s+there|what\s+are)\s+(?:any\s+|my\s+|the\s+)?missed\s+calls|""" +
        """did\s+i\s+miss\s+(?:any|a)\s+calls?|who\s+(?:called(?:\s+me)?|did\s+i\s+miss)""")

    fun understand(words: String): Command? = when {
        back.matches(words) -> CallBack
        show.matches(words) -> ShowMissedCalls
        else -> null
    }

    private fun rule(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)
}

/** Understands "remind me to drink water every 2 hours" and "my electricity bill is due on the 10th of every month". */
internal object RoutineRules {
    private val water = rule(
        """(?:remind\s+me\s+(?:to\s+)?)?(?:drink|have)\s+(?:some\s+|a\s+glass\s+of\s+)?water\s+(?:every|each)\s+(?:(\d{1,2}|one|two|three|four)\s+)?hours?""" +
            """(?:[\s,]+(?:from|between)\s+(.+?)\s+(?:to|till|until|and)\s+(.+))?""",
    )
    private val numbers = listOf("one", "two", "three", "four")
    private val bill = rule(
        """(?:my\s+|the\s+|our\s+)?(.*\b(?:bill|rent|emi|insurance|licen[cs]e|renewal|subscription|fees?|premium|recharge|policy|tax|warranty|passport|maintenance|plan))\s+""" +
            """(?:(?:is|are)\s+due|expires?|renews?|(?:is|are)\s+(?:up\s+)?for\s+renewal)\s+(.+)""",
    )
    private val year = Regex("""\b(?:19|20)\d\d\b""")
    private val again = rule("""[\s,]*(?:(?:of\s+)?(?:every|each)\s+(?:month|year)|monthly|yearly)[\s,]*""")
    private val before = rule("""^(?:on|by)\s+""")
    private val dayOfMonth = rule("""(?:the\s+)?(\d{1,2})(?:st|nd|rd|th)?""")

    fun understand(words: String): Command? {
        water.matchEntire(words)?.let { found ->
            val (count, from, to) = found.destructured
            val hours = if (count.isEmpty()) 1 else count.toIntOrNull() ?: (numbers.indexOf(count.lowercase()) + 1)
            val first = if (from.isEmpty()) LocalTime.of(8, 0) else clock(from) ?: return null
            val last = if (to.isEmpty()) LocalTime.of(20, 0) else clock(to) ?: return null
            return DrinkWater(hours, first, last).takeIf { hours in 1..12 && first < last }
        }
        val (name, day) = bill.matchEntire(words)?.destructured ?: return null
        return due(day)?.let { AddBill(name, it) }
    }

    /** "The 10th of every month", "10" or "15 March". One with a year does not come back, so it is not known here. */
    fun due(text: String): Day? {
        if (year.containsMatchIn(text)) return null
        val day = text.replace(again, " ").trim().replace(before, "")
        dayOfMonth.matchEntire(day)?.let { found -> return found.groupValues[1].toInt().takeIf { it in 1..31 }?.let(Day::OfMonth) }
        return ReminderRules.date(day)?.let(Day::Date)
    }

    /** A time of day that can only mean one thing, such as "8 am", "20:00" or "morning". */
    fun clock(text: String): LocalTime? {
        val time = Answers.time(listOf(text)) ?: return null
        val clock = time as? ReminderTime.Clock ?: (time as? ReminderTime.Every)?.takeIf { it.repeat == Repeat.Daily }?.first
        // An hour from 1 to 12 without am or pm is not clear. Repeating ones have already lost that, so they need it as well.
        val clear = time is ReminderTime.Clock || Regex("""\b[ap]\.?\s?m\b|morning|evening|night|afternoon""", RegexOption.IGNORE_CASE).containsMatchIn(text)
        return clock?.takeIf { it.halfKnown && it.day == null && clear }?.time
    }

    private fun rule(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)
}
