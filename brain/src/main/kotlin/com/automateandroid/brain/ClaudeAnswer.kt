package com.automateandroid.brain

import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Checks what Claude sent back. Only a complete action from the fixed list gets through. */
internal object ClaudeAnswer {
    val actions = listOf("call", "sms", "whatsapp", "open_app", "alarm", "navigate", "none")
    val fields = listOf("action", "who", "message", "app", "date", "time", "place", "reason")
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
            else -> null
        }
        return if (command != null) Answer.Understood(command) else Answer.NotUnderstood(answer.field("reason").take(200))
    }

    private fun JsonNode.field(name: String) = path(name).asText("").trim()

    /** A number never comes from Claude: it was not sent one, so it could only be made up. */
    private fun JsonNode.who() = field("who").takeIf { who -> who.isNotEmpty() && who.count(Char::isDigit) < 3 }

    private fun JsonNode.alarm(now: LocalDateTime): SetAlarm? {
        val time: LocalTime
        val date: LocalDate
        try {
            time = LocalTime.parse(field("time"))
            date = LocalDate.parse(field("date"))
        } catch (_: DateTimeException) {
            return null
        }
        val rings = date.atTime(time)
        // A clock app takes only a time of day, so anything outside the next day would ring wrongly.
        if (!rings.isAfter(now)) return null
        return SetAlarm(time, halfKnown = true, tooFar = rings.isAfter(now.plusDays(1)))
    }
}
