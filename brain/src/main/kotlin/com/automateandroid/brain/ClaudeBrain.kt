package com.automateandroid.brain

import com.anthropic.client.AnthropicClientAsync
import com.anthropic.client.okhttp.AnthropicOkHttpClientAsync
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicException
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaJsonOutputFormat
import com.anthropic.models.beta.messages.BetaMessage
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.future.await
import kotlinx.coroutines.withContext

private const val INSTRUCTIONS = """You turn one spoken or typed command into one action for an Android phone. The user's phone carries the action out and asks the user before anything is called or sent.

Actions, and the fields each one uses:
- call: who
- sms, whatsapp: who, and message if the user gave one
- open_app: app
- alarm: date and time of the moment it should ring
- remind: what, and date and time of the moment to remind the user; for a reminder that repeats, the first moment, and repeat as daily, weekdays, weekly, monthly or yearly
- agenda: date of the day whose plans the user wants to see, from today to six days ahead
- navigate: place
- control: what
- none: reason

Leave every other field empty.

who is the contact's name exactly as the user said it, without words like "my friend". You cannot see the contacts. Never put a phone number in who.
message is written from the user to that person, in the user's own language and close to their words. Add no facts, greetings or sign-off of your own.
what is the reminder itself, close to the user's words, such as "call Ravi".
For control, what is one of these English phrases, with your own values: "timer for 1 hour 30 minutes", "show timers", "torch on", "torch off", "volume to 40 percent", "volume up", "volume down", "mute", "unmute", "brightness to 40 percent", "brightness up", "brightness down", "pause the music", "resume the music", "next song", "previous song", "play" and then a song, artist or film as the user said it, with "on Spotify" or "on YouTube" only if the user named the app, "battery level", "take a screenshot", "wifi settings", "bluetooth settings", "do not disturb settings".
app is the app's usual name. When the user names an app only as the way to send a message, use sms or whatsapp instead. A message with no app named is sms, or whatsapp if the user said "tell".
date is YYYY-MM-DD and time is HH:MM on a 24-hour clock, worked out from the current time you are given.

Use none when the command asks for something else, needs more than one action, or does not say who, what, when or where. Do not guess those. reason is then one short, plain sentence for the user, in their language. Speech recognition may have misheard a word, so allow for small mistakes."""

/** Sends one command to Claude and gets back one action. Nothing is kept between commands. */
class ClaudeBrain(apiKey: String, private val model: ClaudeModel, baseUrl: String? = null) : LooseBrain, AutoCloseable {
    private val client: AnthropicClientAsync by lazy {
        AnthropicOkHttpClientAsync.builder()
            .apiKey(apiKey)
            .timeout(Duration.ofSeconds(30))
            .maxRetries(1)
            .apply { if (baseUrl != null) baseUrl(baseUrl) }
            .build()
    }

    override suspend fun understand(words: String, now: LocalDateTime, timeZone: String): Answer =
        // The first use loads a lot of code, so it stays off the main thread.
        withContext(Dispatchers.IO) {
            try {
                read(client.beta().messages().create(request(words, now, timeZone)).await(), now)
            } catch (e: AnthropicException) {
                Answer.Failed(problem(e))
            }
        }

    override suspend fun problemWithKey(): BrainProblem? = withContext(Dispatchers.IO) {
        try {
            client.models().retrieve(model.id).await()
            null
        } catch (e: AnthropicException) {
            problem(e)
        }
    }

    override fun close() = client.close()

    private fun request(words: String, now: LocalDateTime, timeZone: String): MessageCreateParams {
        val time = now.format(DateTimeFormatter.ofPattern("EEEE yyyy-MM-dd HH:mm", Locale.ENGLISH))
        val output = BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW).format(answerFormat).build()
        val request = MessageCreateParams.builder()
            .model(model.id)
            .maxTokens(16_000)
            .system(INSTRUCTIONS)
            .outputConfig(output)
            .addUserMessage("Current time: $time, $timeZone\nCommand: $words")
        // Another Claude model answers if this one wrongly declines. Haiku does not offer this.
        if (model != ClaudeModel.Haiku) request.addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01).fallbacksDefault()
        return request.build()
    }

    private fun read(message: BetaMessage, now: LocalDateTime): Answer = when (message.stopReason().orElse(null)) {
        BetaStopReason.END_TURN ->
            message.content().lastOrNull { it.isText() }?.let { ClaudeAnswer.read(it.asText().text(), now) }
                ?: Answer.Failed(BrainProblem.Other)
        BetaStopReason.REFUSAL -> Answer.Failed(BrainProblem.Declined)
        else -> Answer.Failed(BrainProblem.Other)
    }

    private fun problem(e: AnthropicException): BrainProblem = when (e) {
        is AnthropicIoException -> BrainProblem.NoInternet
        is AnthropicServiceException -> when (e.statusCode()) {
            401, 403 -> BrainProblem.KeyRefused
            402 -> BrainProblem.NoCredit
            400 -> if ("credit balance" in e.message.orEmpty()) BrainProblem.NoCredit else BrainProblem.Other
            429, 503, 529 -> BrainProblem.Busy
            else -> BrainProblem.Other
        }
        else -> BrainProblem.Other
    }

    private val answerFormat: BetaJsonOutputFormat by lazy {
        val fields = ClaudeAnswer.fields.associateWith { mapOf<String, Any>("type" to "string") } +
            ("action" to mapOf("type" to "string", "enum" to ClaudeAnswer.actions))
        BetaJsonOutputFormat.builder().schema(
            BetaJsonOutputFormat.Schema.builder()
                .putAdditionalProperty("type", JsonValue.from("object"))
                .putAdditionalProperty("properties", JsonValue.from(fields))
                .putAdditionalProperty("required", JsonValue.from(fields.keys.toList()))
                .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                .build(),
        ).build()
    }
}
