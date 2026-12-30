package com.automateandroid.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.automateandroid.R
import com.automateandroid.look.RingScreen
import com.automateandroid.look.RingWords
import com.automateandroid.look.VoiceSun
import com.automateandroid.look.WideButton
import com.automateandroid.phone.SpeechInput
import com.automateandroid.phone.SpeechProblem

class StoredVoiceSettings(context: Context) : VoiceSettings {
    private val store = context.getSharedPreferences("voice", Context.MODE_PRIVATE)

    /** Up to version 0.6.1 this was only a yes or no, "online_allowed". */
    override var online: OnlineVoice
        get() = OnlineVoice.entries.find { it.name == store.getString("online", null) }
            ?: if (store.getBoolean("online_allowed", false)) OnlineVoice.IfNeeded else OnlineVoice.Never
        set(value) = store.edit { putString("online", value.name) }

    override var language: VoiceLanguage
        get() = VoiceLanguage.entries.find { it.name == store.getString("language", null) } ?: VoiceLanguage.IndianEnglish
        set(value) = store.edit { putString("language", value.name) }

    override var speakReplies: Boolean
        get() = store.getBoolean("speak_replies", true)
        set(value) = store.edit { putBoolean("speak_replies", value) }

    override var namesOnline: Boolean
        get() = store.getBoolean("names_online", false)
        set(value) = store.edit { putBoolean("names_online", value) }
}

/**
 * Shows the cards for speaking and returns the function that starts listening. [onHeard] gets the
 * sentence, with other ways it could have been heard after it. [homePresses] going up closes any card.
 * [correct] adds what the user has taught, and [sentence] is what they are asked to say, if anything.
 */
@Composable
fun rememberListener(
    speech: SpeechInput,
    settings: VoiceSettings,
    homePresses: Int,
    onOpenAppInfo: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    correct: (options: List<String>) -> List<String>,
    sentence: String?,
    onHeard: (options: List<String>) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestOnHeard by rememberUpdatedState(onHeard)
    val flow = remember(speech) {
        VoiceFlow(speech, settings, scope, correct) { latestOnHeard(it) }
    }
    val askMicrophone = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        if (granted) flow.start() else flow.microphoneRefused()
    }

    fun start() {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            flow.start()
        } else {
            askMicrophone.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(homePresses) { if (homePresses > 0) flow.close() }
    LifecycleResumeEffect(flow) { onPauseOrDispose { flow.stopListening() } }

    VoiceCards(
        card = flow.card,
        sentence = sentence,
        loudness = { flow.loudness },
        onRetry = ::start,
        onAllowOnline = flow::allowOnline,
        onDownload = flow::downloadOffline,
        onOpenAppInfo = {
            flow.close()
            onOpenAppInfo()
        },
        onOpenVoiceSettings = {
            flow.close()
            onOpenVoiceSettings()
        },
        onClose = flow::close,
    )
    return ::start
}

@Composable
private fun VoiceCards(
    card: VoiceCard?,
    sentence: String?,
    loudness: () -> Float,
    onRetry: () -> Unit,
    onAllowOnline: () -> Unit,
    onDownload: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onClose: () -> Unit,
) {
    when (card) {
        null -> Unit
        is VoiceCard.Listening -> Listening(card, sentence, loudness, onClose)
        is VoiceCard.AskOnline -> Card(
            title = R.string.offline_voice_missing,
            onClose = onClose,
            text = { if (card.canGoOnline) Text(stringResource(R.string.offline_voice_missing_detail)) },
            action = {
                if (card.canGoOnline) Button(onAllowOnline) { Text(stringResource(R.string.use_online_voice)) }
            },
            otherAction = {
                if (card.canDownload) {
                    TextButton(onDownload) { Text(stringResource(R.string.download_offline_voice)) }
                }
            },
        )
        is VoiceCard.Problem -> Card(
            title = when (card.problem) {
                SpeechProblem.NothingHeard -> R.string.nothing_heard
                SpeechProblem.NoConnection -> R.string.voice_needs_internet
                SpeechProblem.OfflineNotReady, SpeechProblem.Unavailable -> R.string.voice_unavailable
            },
            onClose = onClose,
            text = { Text(stringResource(R.string.voice_problem_detail)) },
            action = { Button(onRetry) { Text(stringResource(R.string.try_again)) } },
            otherAction = { TextButton(onOpenVoiceSettings) { Text(stringResource(R.string.voice_settings)) } },
        )
        VoiceCard.DownloadStarted -> Card(
            title = R.string.voice_download_started,
            onClose = onClose,
            text = { Text(stringResource(R.string.voice_download_started_detail)) },
            closeLabel = R.string.close,
        )
        VoiceCard.MicrophoneNeeded -> Card(
            title = R.string.microphone_needed,
            onClose = onClose,
            text = { Text(stringResource(R.string.microphone_needed_detail)) },
            action = { Button(onOpenAppInfo) { Text(stringResource(R.string.open_settings)) } },
        )
    }
}

@Composable
private fun Listening(card: VoiceCard.Listening, sentence: String?, loudness: () -> Float, onClose: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    // A short buzz says "speak now" without having to look.
    LaunchedEffect(card.ready) { if (card.ready) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    RingScreen(
        title = stringResource(if (card.ready) R.string.listening else R.string.getting_ready),
        titleColor = MaterialTheme.colorScheme.primary,
        onClose = onClose,
        ring = { size ->
            VoiceSun(size) { if (card.ready) loudness() else 0f }
            if (card.heard.isEmpty()) {
                RingWords(sentence?.let { stringResource(R.string.teach_say, it) } ?: stringResource(R.string.say_a_command), size, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                RingWords(card.heard, size)
            }
        },
        details = {
            card.notice?.let {
                Text(
                    stringResource(
                        when (it) {
                            Notice.SayAgain -> R.string.say_again
                            Notice.NoInternet -> R.string.no_internet_listening_offline
                            Notice.OtherLanguage -> R.string.listening_in_phone_language
                        },
                    ),
                )
            }
            if (sentence == null) {
                Text(stringResource(R.string.you_can_say), style = MaterialTheme.typography.titleSmall)
                listOf(R.string.example_remind, R.string.example_text, R.string.example_polite, R.string.example_directions).forEach {
                    Text(stringResource(it), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        buttons = { WideButton(stringResource(R.string.cancel), onClose) },
    )
}

@Composable
internal fun Card(
    title: Int,
    onClose: () -> Unit,
    text: @Composable () -> Unit,
    closeLabel: Int = R.string.cancel,
    otherAction: @Composable () -> Unit = {},
    action: @Composable () -> Unit = {},
) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(title)) },
    text = text,
    confirmButton = action,
    dismissButton = {
        otherAction()
        TextButton(onClose) { Text(stringResource(closeLabel)) }
    },
)
