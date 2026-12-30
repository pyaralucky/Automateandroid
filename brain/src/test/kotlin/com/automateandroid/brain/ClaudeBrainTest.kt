package com.automateandroid.brain

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs the real client library against a local stand-in for Claude. */
class ClaudeBrainTest {
    private val json = ObjectMapper()
    private val now = LocalDateTime.parse("2026-12-29T08:30:00")
    private val requests = mutableListOf<JsonNode>()
    private val headers = mutableListOf<Map<String, List<String>>>()
    private var status = 200
    private var reply = ""

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            val body = exchange.requestBody.readBytes()
            if (body.isNotEmpty()) requests.add(json.readTree(body))
            headers.add(exchange.requestHeaders.toMap())
            val bytes = reply.toByteArray()
            exchange.responseHeaders.add("content-type", "application/json")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        start()
    }

    @After fun stop() = server.stop(0)

    private fun brain(model: ClaudeModel = ClaudeModel.Opus) = ClaudeBrain("sk-ant-api03-test", model, "http://127.0.0.1:${server.address.port}")

    private fun ask(stop: String = "end_turn", vararg fields: Pair<String, String>, model: ClaudeModel = ClaudeModel.Opus): Answer {
        val answer = ClaudeAnswer.fields.associateWith { "" } + fields
        reply = json.writeValueAsString(
            mapOf(
                "id" to "msg_1", "type" to "message", "role" to "assistant", "model" to model.id, "stop_reason" to stop, "stop_sequence" to null,
                "content" to listOf(
                    mapOf("type" to "thinking", "thinking" to "", "signature" to "x"),
                    mapOf("type" to "text", "text" to json.writeValueAsString(answer), "citations" to null),
                ),
                "usage" to mapOf("input_tokens" to 1, "output_tokens" to 1),
            ),
        )
        return runBlocking { brain(model).use { it.understand("let Ravi know I'm late", now, "Asia/Kolkata") } }
    }

    private fun understood(vararg fields: Pair<String, String>) = (ask("end_turn", *fields) as? Answer.Understood)?.command

    private fun fails(code: Int, message: String = "no"): BrainProblem {
        status = code
        reply = """{"type":"error","error":{"type":"api_error","message":"$message"}}"""
        return (runBlocking { brain().use { it.understand("hi", now, "Asia/Kolkata") } } as Answer.Failed).problem
    }

    @Test fun `only the command and the time are sent`() {
        ask("end_turn", "action" to "none")
        val request = requests.single()
        assertEquals("claude-opus-5-6", request["model"].asText())
        assertEquals("low", request["output_config"]["effort"].asText())
        assertEquals("json_schema", request["output_config"]["format"]["type"].asText())
        assertEquals("default", request["fallbacks"].asText())
        assertEquals(1, request["messages"].size())
        assertTrue(request["messages"][0].toString(), "Current time: Tuesday 2026-12-29 08:30, Asia/Kolkata\\nCommand: let Ravi know I'm late" in request["messages"][0].toString())
        assertFalse(request.has("metadata"))
        assertEquals(listOf("Bearer sk-ant-api03-test"), headers.single().entries.firstOrNull { it.key.equals("Authorization", true) }?.value)
    }

    private fun reword(answer: String, polish: Polish = Polish(MessageLanguage.Odia), stop: String = "end_turn"): Reworded {
        reply = json.writeValueAsString(
            mapOf(
                "id" to "msg_1", "type" to "message", "role" to "assistant", "model" to "claude-opus-5-6", "stop_reason" to stop, "stop_sequence" to null,
                "content" to listOf(mapOf("type" to "text", "text" to answer, "citations" to null)),
                "usage" to mapOf("input_tokens" to 1, "output_tokens" to 1),
            ),
        )
        return runBlocking { brain().use { it.reword("I'm late", polish) } }
    }

    @Test fun `a message is worded better from the rough words alone`() {
        assertEquals(Reworded.Done("ମୋର ଡେରି ହେବ"), reword("""{"message":"ମୋର ଡେରି ହେବ"}"""))
        val request = requests.single()
        val asked = request["messages"][0].toString()
        assertTrue(asked, "Language: Odia\\nTone: polite and respectful\\nRough message: I'm late" in asked)
        assertEquals(listOf("message"), request["output_config"]["format"]["schema"]["required"].map { it.asText() })
        assertEquals(Reworded.Failed(BrainProblem.Other), reword("""{"message":" "}"""))
        assertEquals(Reworded.Failed(BrainProblem.Other), reword("oops"))
        assertEquals(Reworded.Failed(BrainProblem.Declined), reword("""{"message":"x"}""", stop = "refusal"))
    }

    @Test fun `Haiku is asked without a fallback`() {
        ask("end_turn", "action" to "none", model = ClaudeModel.Haiku)
        assertFalse(requests.single().has("fallbacks"))
    }

    @Test fun `each action becomes a command`() {
        assertEquals(Call("Ravi"), understood("action" to "call", "who" to "Ravi"))
        assertEquals(Sms("Ravi", "I'm late"), understood("action" to "sms", "who" to "Ravi", "message" to "I'm late"))
        assertEquals(WhatsApp("Ravi", "I'm late"), understood("action" to "whatsapp", "who" to "Ravi", "message" to "I'm late"))
        assertEquals(OpenApp("Camera"), understood("action" to "open_app", "app" to "Camera"))
        assertEquals(Navigate("Pune Station"), understood("action" to "navigate", "place" to "Pune Station"))
    }

    @Test fun `a control must be one the phone knows`() {
        assertEquals(StartTimer(600), understood("action" to "control", "what" to "timer for 10 minutes"))
        assertEquals(Brightness(Level.To(20)), understood("action" to "control", "what" to "brightness to 20 percent"))
        assertNull(understood("action" to "control", "what" to "factory reset"))
        assertNull(understood("action" to "control", "what" to "call Ravi"))
    }

    @Test fun `an alarm must be within a day`() {
        fun next(date: String, time: String) = (understood("action" to "alarm", "date" to date, "time" to time) as SetAlarm?)?.next(now.toLocalTime())
        assertEquals(LocalTime.of(8, 50), next("2026-12-29", "08:50"))
        assertEquals(LocalTime.of(6, 0), next("2026-12-30", "06:00"))
        assertNull(next("2026-12-30", "09:00"))
        assertNull(understood("action" to "alarm", "date" to "2026-12-29", "time" to "07:00"))
        assertNull(understood("action" to "alarm", "date" to "soon", "time" to "7"))
    }

    @Test fun `reminders and plans`() {
        val remind = arrayOf("action" to "remind", "what" to "pay rent", "time" to "09:00")
        assertEquals(
            Remind("pay rent", ReminderTime.Exactly(LocalDateTime.parse("2027-01-05T09:00"))),
            understood(*remind, "date" to "2027-01-05"),
        )
        assertNull(understood(*remind, "date" to "2026-12-28"))
        val weekly = (understood(*remind, "date" to "2027-01-05", "repeat" to "weekly") as Remind).at as ReminderTime.Every
        assertEquals(Repeat.Weekly to LocalDateTime.parse("2027-01-05T09:00"), weekly.repeat to weekly.next(LocalDateTime.parse("2026-12-29T10:00")))
        assertNull(understood(*remind))
        assertEquals(Agenda(1), understood("action" to "agenda", "date" to "2026-12-30"))
        assertNull(understood("action" to "agenda", "date" to "2026-12-28"))
    }

    @Test fun `incomplete or invented answers do nothing`() {
        assertNull(understood("action" to "call"))
        assertNull(understood("action" to "call", "who" to "9876543210"))
        assertNull(understood("action" to "delete_everything", "who" to "Ravi"))
        assertEquals(Answer.NotUnderstood("Who should I call?"), ask("end_turn", "action" to "none", "reason" to "Who should I call?"))
    }

    @Test fun `an answer that was cut off or declined is not used`() {
        val call = arrayOf("action" to "call", "who" to "Ravi")
        assertEquals(Answer.Failed(BrainProblem.Declined), ask("refusal", *call))
        assertEquals(Answer.Failed(BrainProblem.Other), ask("max_tokens", *call))
        assertEquals(Answer.Failed(BrainProblem.Other), ask("schema_enforcement_failed", *call))
    }

    @Test fun `problems are told apart`() {
        assertEquals(BrainProblem.KeyRefused, fails(401))
        assertEquals(BrainProblem.NoCredit, fails(400, "Your credit balance is too low"))
        assertEquals(BrainProblem.Other, fails(400))
        assertEquals(BrainProblem.Busy, fails(529))
        server.stop(0)
        assertEquals(BrainProblem.NoInternet, fails(200))
    }

    @Test fun `a key is checked without asking Claude anything`() {
        reply = """{"id":"claude-opus-5-6","type":"model","display_name":"Claude Opus 5.6","created_at":"2026-12-01T00:00:00Z"}"""
        assertNull(runBlocking { brain().use { it.problemWithKey() } })
        assertTrue(requests.isEmpty())
        status = 401
        assertEquals(BrainProblem.KeyRefused, runBlocking { brain().use { it.problemWithKey() } })
    }
}
