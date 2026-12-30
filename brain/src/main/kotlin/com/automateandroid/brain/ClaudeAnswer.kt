package com.automateandroid.brain

import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.MonthDay
import java.time.temporal.ChronoUnit

/** Checks what Claude sent back. Only a complete action from the fixed list gets through. */
internal object ClaudeAnswer {
    val actions = listOf("call", "sms", "whatsapp", "open_app", "alarm", "remind", "agenda", "navigate", "control", "none")
    val fields = listOf("action", "who", "message", "what", "app", "date", "time", "place", "repeat", "reason")
    private val json = ObjectMapper()

    fun read(text: String, now: LocalDateTime): Answer {
        val answer = try {
            json.readTree(text)
        } catch (_: JsonProcessingException) {
            return Answer.Failed(BrainProblem.Other)
        }
        val command = when (answer.field("action")) {
            "call" -> answer.who()?.let(::Call)
            "sms" -> answer.who()?.let { Sms(it, answer.field("message")) }
            "whatsapp" -> answer.who()?.let { WhatsApp(it, answer.field("message")) }
            "open_app" -> answer.field("app").ifEmpty { null }?.let(::OpenApp)
            "navigate" -> answer.field("place").ifEmpty { null }?.let(::Navigate)
            "alarm" -> answer.alarm(now)
            // Claude only words it. The phone's own rules decide what it means.
            "control" -> ControlRules.understand(answer.field("what"))
            "remind" -> answer.remind(now)
            "agenda" -> answer.agenda(now)
            else -> null
        }
        return if (command != null) Answer.Understood(command) else Answer.NotUnderstood(answer.field("reason").take(200))
    }

    /** The reworded message, or null if there is none. */
    fun message(text: String): String? = try {
        json.readTree(text).field("message").ifEmpty { null }
    } catch (_: JsonProcessingException) {
        null
    }

    private fun JsonNode.field(name: String) = path(name).asText("").trim()

    /** A number never comes from Claude: it was not sent one, so it could only be made up. */
    private fun JsonNode.who() = field("who").takeIf { who -> who.isNotEmpty() && who.count(Char::isDigit) < 3 }

    private fun JsonNode.date(): LocalDate? = try {
        LocalDate.parse(field("date"))
    } catch (_: DateTimeException) {
        null
    }

    private fun JsonNode.moment(): LocalDateTime? = try {
        date()?.atTime(LocalTime.parse(field("time")))
    } catch (_: DateTimeException) {
        null
    }

    private fun JsonNode.remind(now: LocalDateTime): Remind? {
        val moment = moment() ?: return null
        val what = field("what")
        return if (what.isEmpty() || moment <= now) null else Remind(what, repeating(moment) ?: ReminderTime.Exactly(moment))
    }

    private fun JsonNode.repeating(first: LocalDateTime): ReminderTime.Every? {
        val repeat = Repeat.entries.find { it.name.equals(field("repeat"), ignoreCase = true) } ?: return null
        val day = Day.Date(MonthDay.from(first)).takeIf { repeat != Repeat.Daily && repeat != Repeat.Weekdays }
        return ReminderTime.Every(repeat, ReminderTime.Clock(first.toLocalTime(), true, day))
    }

    private fun JsonNode.agenda(now: LocalDateTime): Agenda? {
        val days = ChronoUnit.DAYS.between(now.toLocalDate(), date() ?: return null)
        return if (days in 0..6) Agenda(days.toInt()) else null
    }

    private fun JsonNode.alarm(now: LocalDateTime): SetAlarm? {
        val rings = moment() ?: return null
        // A clock app takes only a time of day, so anything outside the next day would ring wrongly.
        if (!rings.isAfter(now)) return null
        return SetAlarm(rings.toLocalTime(), halfKnown = true, tooFar = rings.isAfter(now.plusDays(1)))
    }
}
