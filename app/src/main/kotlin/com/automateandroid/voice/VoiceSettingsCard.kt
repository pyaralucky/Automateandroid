package com.automateandroid.voice

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.automateandroid.R
import com.automateandroid.phone.OfflineStatus
import com.automateandroid.phone.SpeechInput
import java.util.Locale
import kotlinx.coroutines.delay

private const val CHECK_AGAIN_MILLIS = 5_000L

/** Each choice is saved as soon as it is tapped. */
@Composable
fun VoiceSettingsCard(settings: VoiceSettings, speech: SpeechInput, onClose: () -> Unit) {
    var language by remember { mutableStateOf(settings.language) }
    var online by remember { mutableStateOf(settings.online) }
    // The language that was asked for, so that picking another one offers the download again.
    var requested by remember { mutableStateOf<VoiceLanguage?>(null) }
    var speakReplies by remember { mutableStateOf(settings.speakReplies) }
    var namesOnline by remember { mutableStateOf(settings.namesOnline) }
    val status by produceState<OfflineStatus?>(null, language) {
        value = null
        // Keeps looking while the card is open, so a finished download shows by itself.
        while (speech.canDownloadOffline) {
            value = speech.offlineStatus(language.tag())
            if (value == OfflineStatus.Ready) break
            delay(CHECK_AGAIN_MILLIS)
        }
    }
    Card(
        title = R.string.voice_settings,
        onClose = onClose,
        closeLabel = R.string.close,
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SwitchRow(R.string.speak_replies, R.string.speak_replies_detail, speakReplies) {
                    settings.speakReplies = it
                    speakReplies = it
                }
                Text(stringResource(R.string.voice_language), style = MaterialTheme.typography.titleSmall)
                VoiceLanguage.entries.forEach {
                    Choice(
                        when (it) {
                            VoiceLanguage.IndianEnglish -> stringResource(R.string.indian_english)
                            VoiceLanguage.AmericanEnglish -> stringResource(R.string.american_english)
                            VoiceLanguage.Phone -> stringResource(R.string.phone_language, Locale.getDefault().displayName)
                        },
                        selected = it == language,
                    ) {
                        settings.language = it
                        language = it
                    }
                }
                if (speech.canDownloadOffline) {
                    Text(
                        stringResource(
                            when (status) {
                                null -> R.string.offline_checking
                                OfflineStatus.Ready -> R.string.offline_ready
                                OfflineStatus.Downloading -> R.string.offline_downloading
                                OfflineStatus.NotDownloaded -> R.string.offline_not_downloaded
                                OfflineStatus.NotOffered -> R.string.offline_not_offered
                                OfflineStatus.Unknown -> R.string.offline_unknown
                            },
                        ),
                        Modifier.padding(top = 8.dp),
                    )
                    if (status == OfflineStatus.NotDownloaded || status == OfflineStatus.Unknown) {
                        TextButton(
                            onClick = {
                                speech.downloadOffline(language.tag())
                                requested = language
                            },
                            enabled = requested != language,
                        ) {
                            Text(stringResource(if (requested == language) R.string.voice_download_started else R.string.download_offline_voice))
                        }
                    }
                }
                if (speech.onlineAvailable) {
                    Text(
                        stringResource(R.string.online_voice),
                        Modifier.padding(top = 16.dp),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    OnlineVoice.entries.forEach {
                        Choice(
                            stringResource(
                                when (it) {
                                    OnlineVoice.Never -> R.string.online_never
                                    OnlineVoice.IfNeeded -> R.string.online_if_needed
                                    OnlineVoice.First -> R.string.online_first
                                },
                            ),
                            selected = it == online,
                        ) {
                            settings.online = it
                            online = it
                        }
                    }
                    Text(stringResource(R.string.online_voice_detail), style = MaterialTheme.typography.bodySmall)
                    if (online != OnlineVoice.Never && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        SwitchRow(R.string.names_online, R.string.names_online_detail, namesOnline) {
                            settings.namesOnline = it
                            namesOnline = it
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun SwitchRow(title: Int, detail: Int, on: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().padding(vertical = 8.dp).toggleable(on, role = Role.Switch, onValueChange = onChange),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) {
        Text(stringResource(title))
        Text(stringResource(detail), style = MaterialTheme.typography.bodySmall)
    }
    Switch(on, onCheckedChange = null)
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).padding(vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    RadioButton(selected, onClick = null)
    Text(label, Modifier.padding(start = 12.dp))
}
