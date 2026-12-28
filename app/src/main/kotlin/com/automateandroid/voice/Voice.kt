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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.automateandroid.R
import com.automateandroid.phone.SpeechInput
import com.automateandroid.phone.SpeechProblem

class StoredVoiceSettings(context: Context) : VoiceSettings {
    private val store = context.getSharedPreferences("voice", Context.MODE_PRIVATE)

    override var onlineAllowed: Boolean
        get() = store.getBoolean("online_allowed", false)
        set(value) = store.edit { putBoolean("online_allowed", value) }
}

/**
 * Shows the cards for speaking and returns the function that starts listening. [onHeard] gets the
 * sentence, with other ways it could have been heard after it. [homePresses] going up closes any card.
 */
@Composable
fun rememberListener(
    speech: SpeechInput,
    homePresses: Int,
    onOpenSettings: () -> Unit,
    onHeard: (options: List<String>) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestOnHeard by rememberUpdatedState(onHeard)
    val flow = remember(speech) {
        VoiceFlow(speech, StoredVoiceSettings(context), scope) { latestOnHeard(it) }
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
        onRetry = ::start,
        onAllowOnline = flow::allowOnline,
        onDownload = flow::downloadOffline,
        onOpenSettings = {
            flow.close()
            onOpenSettings()
        },
        onClose = flow::close,
    )
    return ::start
}

@Composable
private fun VoiceCards(
    card: VoiceCard?,
    onRetry: () -> Unit,
    onAllowOnline: () -> Unit,
    onDownload: () -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
) {
    when (card) {
        null -> Unit
        is VoiceCard.Listening -> Card(
            title = R.string.listening,
            onClose = onClose,
            text = {
                Text(
                    card.heard.ifEmpty { stringResource(R.string.listening_hint) },
                    style = MaterialTheme.typography.titleMedium,
                )
            },
        )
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
            action = { Button(onOpenSettings) { Text(stringResource(R.string.open_settings)) } },
        )
    }
}

@Composable
private fun Card(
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
