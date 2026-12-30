package com.automateandroid.backup

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.content.edit
import com.automateandroid.R
import com.automateandroid.claude.LockedText
import com.automateandroid.phone.PhoneControl
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.GeneralSecurityException
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SHORTEST_PASSWORD = 8
private const val LARGEST_FILE = 20 * 1024 * 1024

/** The password, so that later backups need only a tap, and when the last one was saved. Neither goes into a backup. */
private class BackupMemory(context: Context) {
    private val stored = context.getSharedPreferences("backup", Context.MODE_PRIVATE)
    private val locked = LockedText(stored, "password", alias = "backup_password")

    var password: String? = locked.load()
        set(value) {
            field = value
            try {
                if (value != null) locked.save(value)
            } catch (_: GeneralSecurityException) {
                // Without the phone's lock it is asked for again next time.
            }
        }

    var last: Long
        get() = stored.getLong("last", 0)
        set(value) = stored.edit { putLong("last", value) }
}

private enum class Step { Start, NewPassword, Password, Confirm, Working }

/** Saves a backup where the user chooses, and brings one back. [onRestored] has to show the app anew. */
@Composable
fun BackupCard(phone: PhoneControl, onRestored: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val memory = remember { BackupMemory(context) }
    var step by remember { mutableStateOf(Step.Start) }
    var message by remember { mutableStateOf<Int?>(null) }
    var typed by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var file by remember { mutableStateOf<ByteArray?>(null) }
    var found by remember { mutableStateOf<ReadyBackup?>(null) }

    fun show(next: Step, problem: Int? = null) {
        step = next
        message = problem
        typed = ""
        again = ""
    }

    val saveTo = rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { place ->
        val password = memory.password
        if (place == null || password == null) return@rememberLauncherForActivityResult
        show(Step.Working)
        scope.launch {
            val now = System.currentTimeMillis()
            val text = collectBackup(context, phone, now)
            val saved = withContext(Dispatchers.IO) { context.write(place, BackupFile.lock(text, password)) }
            if (saved) memory.last = now
            show(Step.Start, if (saved) R.string.backup_saved else R.string.backup_not_saved)
        }
    }

    /** [asked] is false for the remembered password, which may simply belong to another backup. */
    fun open(password: String, asked: Boolean) {
        val bytes = file ?: return
        show(Step.Working)
        scope.launch {
            when (val opened = withContext(Dispatchers.Default) { BackupFile.open(bytes, password) }) {
                Opened.NotABackup -> show(Step.Start, R.string.backup_not_one)
                Opened.WrongPassword -> show(Step.Password, if (asked) R.string.backup_wrong_password else null)
                is Opened.Text -> {
                    found = readBackup(opened.text)
                    if (found == null) {
                        show(Step.Start, R.string.backup_not_one)
                    } else {
                        if (asked) memory.password = password
                        show(Step.Confirm)
                    }
                }
            }
        }
    }

    val openFrom = rememberLauncherForActivityResult(OpenDocument()) { place ->
        if (place == null) return@rememberLauncherForActivityResult
        show(Step.Working)
        scope.launch {
            file = withContext(Dispatchers.IO) { context.read(place) }
            when {
                file == null -> show(Step.Start, R.string.backup_not_one)
                else -> memory.password?.let { open(it, asked = false) } ?: show(Step.Password)
            }
        }
    }

    fun save() = saveTo.launch("jarvis-${LocalDate.now()}.backup")

    fun setPassword() = when {
        typed.length < SHORTEST_PASSWORD -> message = R.string.backup_password_short
        typed != again -> message = R.string.backup_password_differs
        else -> {
            memory.password = typed
            show(Step.Start)
            save()
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.imePadding(),
        // The password must not end up in a screenshot.
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn, decorFitsSystemWindows = false),
        title = { Text(stringResource(R.string.backup)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                when (step) {
                    Step.Start -> {
                        Text(stringResource(R.string.backup_detail))
                        if (memory.last > 0) Text(stringResource(R.string.backup_last, time(memory.last)), style = MaterialTheme.typography.bodySmall)
                        TextButton({ openFrom.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.backup_restore)) }
                        if (memory.password != null) {
                            TextButton({ show(Step.NewPassword) }) { Text(stringResource(R.string.backup_change_password)) }
                        }
                    }
                    Step.NewPassword -> {
                        Text(stringResource(R.string.backup_password_detail))
                        PasswordField(typed, R.string.backup_password) { typed = it }
                        PasswordField(again, R.string.backup_password_again) { again = it }
                    }
                    Step.Password -> {
                        Text(stringResource(R.string.backup_ask_password))
                        PasswordField(typed, R.string.backup_password) { typed = it }
                    }
                    Step.Confirm -> Text(stringResource(R.string.backup_confirm, time(found?.saved ?: 0)))
                    Step.Working -> LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                message?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.primary) }
            }
        },
        confirmButton = {
            when (step) {
                Step.Start -> Button({ if (memory.password == null) show(Step.NewPassword) else save() }) { Text(stringResource(R.string.backup_save)) }
                Step.NewPassword -> Button(::setPassword) { Text(stringResource(R.string.backup_use_password)) }
                Step.Password -> Button({ open(typed, asked = true) }, enabled = typed.isNotEmpty()) { Text(stringResource(R.string.backup_open)) }
                Step.Confirm -> Button({
                    found?.restore(context, phone)
                    Toast.makeText(context, R.string.backup_restored, Toast.LENGTH_LONG).show()
                    onClose()
                    onRestored()
                }) { Text(stringResource(R.string.backup_replace)) }
                Step.Working -> Unit
            }
        },
        dismissButton = { TextButton(onClose) { Text(stringResource(if (step == Step.Start) R.string.close else R.string.cancel)) } },
    )
}

@Composable
private fun PasswordField(value: String, label: Int, onChange: (String) -> Unit) = OutlinedTextField(
    value = value,
    onValueChange = onChange,
    modifier = Modifier.fillMaxWidth(),
    label = { Text(stringResource(label)) },
    singleLine = true,
    visualTransformation = PasswordVisualTransformation(),
    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
)

private fun time(millis: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))

/** Reads the file back, so that a backup is only called saved when it is really there. */
private fun Context.write(place: Uri, bytes: ByteArray): Boolean = try {
    val written = contentResolver.openOutputStream(place, "wt")?.use { it.write(bytes) } != null
    written && read(place)?.contentEquals(bytes) == true
} catch (_: IOException) {
    false
} catch (_: SecurityException) {
    false
}

private fun Context.read(place: Uri): ByteArray? = try {
    contentResolver.openInputStream(place)?.use { input ->
        val read = ByteArrayOutputStream()
        val part = ByteArray(64 * 1024)
        // A file that is too large is not read to its end.
        generateSequence { input.read(part).takeIf { it >= 0 && read.size() <= LARGEST_FILE } }.forEach { read.write(part, 0, it) }
        read.toByteArray().takeIf { it.size <= LARGEST_FILE }
    }
} catch (_: IOException) {
    null
} catch (_: SecurityException) {
    null
}
