package com.automateandroid.control

import android.content.Context
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.automateandroid.R
import com.automateandroid.brain.Battery
import com.automateandroid.brain.Brightness
import com.automateandroid.brain.Control
import com.automateandroid.brain.Level
import com.automateandroid.brain.Music
import com.automateandroid.brain.MusicKey
import com.automateandroid.brain.Mute
import com.automateandroid.brain.Play
import com.automateandroid.brain.SettingsPage
import com.automateandroid.brain.ShowSetting
import com.automateandroid.brain.ShowTimers
import com.automateandroid.brain.StartTimer
import com.automateandroid.brain.Torch
import com.automateandroid.brain.Volume
import com.automateandroid.phone.MediaKey
import com.automateandroid.phone.PhoneControl
import com.automateandroid.phone.SystemPage
import com.automateandroid.voice.SpokenCard
import com.automateandroid.voice.Talk
import java.util.Locale

private const val VOLUME_STEP = 15
private const val BRIGHTNESS_STEP = 20

/** At zero some screens can no longer be read, so it takes the user's own hand to go that low. */
private const val LOWEST_BRIGHTNESS = 5

/**
 * Returns the function that carries out a control. [onNoTimers] sets a reminder instead when the
 * phone's clock app has no timers. [onPlay] finds the app that the user named.
 */
@Composable
fun rememberControls(
    phone: PhoneControl,
    talk: Talk,
    homePresses: Int,
    onNoTimers: (seconds: Int) -> Unit,
    onPlay: (Play) -> Unit,
): (Control) -> Unit {
    val context = LocalContext.current
    var askBrightness by remember { mutableStateOf<Level?>(null) }

    fun show(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    fun tell(message: String) {
        show(message)
        talk.say(message)
    }

    fun tell(done: Boolean, success: Int, failure: Int) = tell(context.getString(if (done) success else failure))

    fun setBrightness(level: Level) {
        phone.brightness = level.from(phone.brightness, BRIGHTNESS_STEP).coerceAtLeast(LOWEST_BRIGHTNESS)
        tell(context.getString(R.string.brightness_now, phone.brightness))
    }

    LaunchedEffect(homePresses) { askBrightness = null }
    SpokenCard(talk, askBrightness) { talk.say(context.getString(R.string.brightness_permission)) }
    askBrightness?.let {
        AlertDialog(
            onDismissRequest = { askBrightness = null },
            title = { Text(stringResource(R.string.brightness_permission)) },
            text = { Text(stringResource(R.string.brightness_permission_detail)) },
            confirmButton = {
                Button({
                    askBrightness = null
                    if (!phone.openBrightnessPermission()) show(context.getString(R.string.cannot_open_settings))
                }) { Text(stringResource(R.string.open_settings)) }
            },
            dismissButton = { TextButton({ askBrightness = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    return { control ->
        when (control) {
            is StartTimer ->
                if (phone.startTimer(control.seconds)) tell(context.getString(R.string.timer_set, context.length(control.seconds))) else onNoTimers(control.seconds)
            ShowTimers -> if (!phone.showTimers()) tell(context.getString(R.string.cannot_show_timers))
            is Torch -> tell(phone.setTorch(control.on), if (control.on) R.string.torch_on else R.string.torch_off, R.string.no_torch)
            is Volume -> {
                phone.volume = control.level.from(phone.volume, VOLUME_STEP)
                tell(context.getString(R.string.volume_now, phone.volume))
            }
            is Mute -> {
                phone.mute(control.on)
                show(context.getString(if (control.on) R.string.muted else R.string.unmuted))
            }
            is Brightness -> if (phone.canSetBrightness()) setBrightness(control.level) else askBrightness = control.level
            // Said aloud, this would only talk over the music.
            is Music -> {
                phone.pressMediaKey(control.key.onPhone())
                show(control.label(context))
            }
            is Play -> onPlay(control)
            Battery -> {
                val battery = phone.battery()
                tell(
                    when {
                        battery == null -> context.getString(R.string.battery_unknown)
                        battery.charging -> context.getString(R.string.battery_charging, battery.percent)
                        else -> context.getString(R.string.battery_now, battery.percent)
                    },
                )
            }
            is ShowSetting ->
                tell(phone.openSystemPage(control.page.onPhone()), R.string.switch_it_yourself, R.string.cannot_open_settings)
        }
    }
}

private fun Level.from(now: Int, step: Int) = when (this) {
    is Level.To -> percent
    Level.Up -> now + step
    Level.Down -> now - step
}.coerceIn(0, 100)

private fun MusicKey.onPhone() = when (this) {
    MusicKey.Play -> MediaKey.Play
    MusicKey.Pause -> MediaKey.Pause
    MusicKey.Next -> MediaKey.Next
    MusicKey.Previous -> MediaKey.Previous
}

private fun SettingsPage.onPhone() = when (this) {
    SettingsPage.Wifi -> SystemPage.Wifi
    SettingsPage.Bluetooth -> SystemPage.Bluetooth
    SettingsPage.DoNotDisturb -> SystemPage.DoNotDisturb
}

/** What the button and the list of recent commands call it. */
fun Control.label(context: Context): String = when (this) {
    is StartTimer -> context.getString(R.string.suggest_timer, context.length(seconds))
    ShowTimers -> context.getString(R.string.suggest_timers)
    is Torch -> context.getString(if (on) R.string.torch_on else R.string.torch_off)
    is Volume -> level.label(context, R.string.volume_now, R.string.volume_up, R.string.volume_down)
    is Mute -> context.getString(if (on) R.string.mute else R.string.unmute)
    is Brightness -> level.label(context, R.string.brightness_now, R.string.brightness_up, R.string.brightness_down)
    is Music -> context.getString(
        when (key) {
            MusicKey.Play -> R.string.music_play
            MusicKey.Pause -> R.string.music_pause
            MusicKey.Next -> R.string.music_next
            MusicKey.Previous -> R.string.music_previous
        },
    )
    is Play -> if (app.isEmpty()) context.getString(R.string.suggest_play, what) else context.getString(R.string.suggest_play_in, what, app)
    Battery -> context.getString(R.string.battery)
    is ShowSetting -> context.getString(
        when (page) {
            SettingsPage.Wifi -> R.string.wifi_settings
            SettingsPage.Bluetooth -> R.string.bluetooth_settings
            SettingsPage.DoNotDisturb -> R.string.dnd_settings
        },
    )
}

private fun Level.label(context: Context, to: Int, up: Int, down: Int) = when (this) {
    is Level.To -> context.getString(to, percent)
    Level.Up -> context.getString(up)
    Level.Down -> context.getString(down)
}

/** "1 hour, 30 minutes". */
private fun Context.length(seconds: Int): String {
    val parts = listOf(seconds / 3600 to MeasureUnit.HOUR, seconds / 60 % 60 to MeasureUnit.MINUTE, seconds % 60 to MeasureUnit.SECOND)
        .filter { it.first > 0 }.map { (count, unit) -> Measure(count, unit) }
    return MeasureFormat.getInstance(Locale.getDefault(), MeasureFormat.FormatWidth.WIDE).formatMeasures(*parts.toTypedArray())
}
