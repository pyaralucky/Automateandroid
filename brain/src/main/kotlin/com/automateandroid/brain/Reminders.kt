package com.automateandroid.brain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** [at] is null when the user did not say when, or said it in a way the phone does not know. */
data class Remind(val what: String, val at: ReminderTime?) : Command

/** What is planned for today, or [daysAhead] days from now. The answer comes from the phone alone. */
data class Agenda(val daysAhead: Int) : Command

sealed interface ReminderTime {
    /** The moment meant when it is said at [now]. Null if that has already passed. */
    fun next(now: LocalDateTime): LocalDateTime?

    data class After(val minutes: Long) : ReminderTime {
        override fun next(now: LocalDateTime): LocalDateTime = now.plusMinutes(minutes)
    }

    data class Exactly(val moment: LocalDateTime) : ReminderTime {
        override fun next(now: LocalDateTime) = moment.takeIf { it > now }
    }

    /**
     * When the user did not say morning or evening, [halfKnown] is false and [time] is in the morning
     * half. Without a [day] it is the next time that fits.
     */
    data class Clock(val time: LocalTime, val halfKnown: Boolean, val day: Day? = null) : ReminderTime {
        override fun next(now: LocalDateTime): LocalDateTime? {
            val today = now.toLocalDate()
            val dates = when (day) {
                null -> listOf(today, today.plusDays(1))
                is Day.Ahead -> listOf(today.plusDays(day.days))
                is Day.Named -> today.with(TemporalAdjusters.nextOrSame(day.name)).let { listOf(it, it.plusWeeks(1)) }
            }
            return dates.flatMap { date -> times(date, today).map(date::atTime) }.filter { it > now }.minOrNull()
        }

        /** On a later day both halves are still to come, so 7 to 11 is taken as morning, the rest as afternoon. */
        private fun times(date: LocalDate, today: LocalDate): List<LocalTime> = when {
            halfKnown -> listOf(time)
            day == null || date == today -> listOf(time, time.plusHours(12))
            time.hour in 7..11 -> listOf(time)
            else -> listOf(time.plusHours(12))
        }
    }
}

sealed interface Day {
    data class Ahead(val days: Long) : Day
    data class Named(val name: DayOfWeek) : Day
}
