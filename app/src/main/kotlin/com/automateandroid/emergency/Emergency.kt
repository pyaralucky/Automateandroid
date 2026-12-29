package com.automateandroid.emergency

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.automateandroid.R
import com.automateandroid.look.FullScreen
import com.automateandroid.look.WideButton
import com.automateandroid.phone.PhoneControl
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.Whereabouts
import java.util.Locale
import kotlinx.coroutines.launch

/** Works all over India, and in many other countries. */
private const val HELP_NUMBER = "112"

/** How many of the family list are shown here and get the text. */
private const val MOST_PEOPLE = 4
private const val OLD_MINUTES = 5

/**
 * Buttons for calling for help. Nothing happens until one is tapped: 112 is only filled in, in the
 * phone app, and the text is only written, in the messages app. It works without the internet.
 */
@Composable
fun EmergencyScreen(phone: PhoneControl, family: List<PhoneEntry>, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val people = family.take(MOST_PEOPLE)
    var finding by remember { mutableStateOf(false) }

    fun check(done: Boolean, problem: Int) {
        if (!done) Toast.makeText(context, problem, Toast.LENGTH_LONG).show()
    }

    fun writeText(locationAllowed: Boolean) {
        if (finding) return
        scope.launch {
            finding = true
            val place = try {
                if (locationAllowed) phone.whereabouts() else null
            } finally {
                finding = false
            }
            if (place == null) Toast.makeText(context, R.string.no_location, Toast.LENGTH_LONG).show()
            val numbers = people.joinToString(";") { person -> person.number.filter { it.isDigit() || it == '+' } }
            check(phone.openSms(numbers, helpText(context, place, System.currentTimeMillis())), R.string.cannot_open_messages)
        }
    }

    val exact = Manifest.permission.ACCESS_FINE_LOCATION
    val rough = Manifest.permission.ACCESS_COARSE_LOCATION
    val askLocation = rememberLauncherForActivityResult(RequestMultiplePermissions()) { answers -> writeText(answers.values.any { it }) }

    FullScreen(onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 16.dp), Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.emergency), style = MaterialTheme.typography.headlineSmall)
            WideButton(
                stringResource(R.string.call_help, HELP_NUMBER),
                { check(phone.dial(HELP_NUMBER), R.string.cannot_call) },
                MaterialTheme.colorScheme.error,
                MaterialTheme.colorScheme.onError,
            )
            Text(stringResource(R.string.call_help_detail), color = MaterialTheme.colorScheme.onSurfaceVariant)
            people.forEach { person ->
                WideButton(stringResource(R.string.call_person, person.name), { check(phone.call(person.number), R.string.cannot_call) })
            }
            WideButton(stringResource(R.string.text_location), {
                if (listOf(exact, rough).any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) {
                    writeText(locationAllowed = true)
                } else {
                    askLocation.launch(arrayOf(exact, rough))
                }
            })
            if (finding) {
                Text(stringResource(R.string.finding_location))
                LinearProgressIndicator()
            }
            Text(
                stringResource(if (people.isEmpty()) R.string.text_location_nobody else R.string.text_location_detail),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            WideButton(stringResource(R.string.close), onClose)
        }
    }
}

internal fun helpText(context: Context, place: Whereabouts?, now: Long): String {
    if (place == null) return context.getString(R.string.help_text)
    val link = String.format(Locale.ROOT, "https://maps.google.com/?q=%.5f,%.5f", place.latitude, place.longitude)
    val minutes = (now - place.time) / 60_000
    val where = if (minutes < OLD_MINUTES) context.getString(R.string.help_here, link) else context.getString(R.string.help_was_here, minutes, link)
    return context.getString(R.string.help_text) + " " + where
}
