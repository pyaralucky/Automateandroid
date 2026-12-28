package com.automateandroid.call

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.automateandroid.phone.PhoneControl
import com.automateandroid.phone.PhoneEntry
import kotlinx.coroutines.launch

/**
 * Shows the cards for a call and returns the function that starts one, given the ways the name could
 * have been heard. Permissions are asked for here, the first time each is needed. [homePresses] going up closes any open card.
 */
@Composable
fun rememberCaller(phone: PhoneControl, homePresses: Int): (options: List<String>) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val flow = remember(phone) { CallFlow(phone) }
    var waitingNames by remember { mutableStateOf<List<String>?>(null) }
    var agreedNumber by remember { mutableStateOf<String?>(null) }

    fun allowed(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    fun call(number: String) {
        if (!phone.call(number)) Toast.makeText(context, R.string.cannot_call, Toast.LENGTH_SHORT).show()
    }

    val askContacts = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        val options = waitingNames
        waitingNames = null
        if (!granted) flow.contactsRefused() else if (options != null) scope.launch { flow.start(options) }
    }
    val askPhone = rememberLauncherForActivityResult(RequestPermission()) {
        // Also when refused: the phone app then opens with the number filled in.
        agreedNumber?.let(::call)
        agreedNumber = null
    }

    LaunchedEffect(homePresses) { flow.close() }

    CallCards(
        card = flow.card,
        onChoose = flow::choose,
        onConfirm = { entry ->
            flow.close()
            if (allowed(Manifest.permission.CALL_PHONE)) {
                call(entry.number)
            } else {
                agreedNumber = entry.number
                askPhone.launch(Manifest.permission.CALL_PHONE)
            }
        },
        onOpenSettings = {
            flow.close()
            phone.openOwnAppInfo()
        },
        onClose = flow::close,
    )

    return { options ->
        if (!flow.needsContacts(options) || allowed(Manifest.permission.READ_CONTACTS)) {
            scope.launch { flow.start(options) }
        } else {
            waitingNames = options
            askContacts.launch(Manifest.permission.READ_CONTACTS)
        }
    }
}

@Composable
private fun CallCards(
    card: CallCard?,
    onChoose: (PhoneEntry) -> Unit,
    onConfirm: (PhoneEntry) -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
) {
    when (card) {
        null -> Unit
        is CallCard.Choose -> AlertDialog(
            onDismissRequest = onClose,
            title = { Text(stringResource(R.string.which_one, card.who)) },
            text = {
                LazyColumn {
                    items(card.entries) { entry ->
                        Column(Modifier.fillMaxWidth().clickable { onChoose(entry) }.padding(vertical = 12.dp)) {
                            Text(entry.name, style = MaterialTheme.typography.titleMedium)
                            Text(entry.numberAndLabel())
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
        )
        is CallCard.Confirm -> AlertDialog(
            onDismissRequest = onClose,
            title = {
                Text(
                    if (card.entry.name.isEmpty()) {
                        stringResource(R.string.confirm_call_number)
                    } else {
                        stringResource(R.string.confirm_call, card.entry.name)
                    },
                )
            },
            text = { Text(card.entry.numberAndLabel(), style = MaterialTheme.typography.titleMedium) },
            confirmButton = { Button({ onConfirm(card.entry) }) { Text(stringResource(R.string.call_now)) } },
            dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
        )
        is CallCard.NobodyFound -> AlertDialog(
            onDismissRequest = onClose,
            title = { Text(stringResource(R.string.nobody_found, card.who)) },
            text = { Text(stringResource(R.string.nobody_found_detail)) },
            confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } },
        )
        CallCard.ContactsNeeded -> AlertDialog(
            onDismissRequest = onClose,
            title = { Text(stringResource(R.string.contacts_needed)) },
            text = { Text(stringResource(R.string.contacts_needed_detail)) },
            confirmButton = { Button(onOpenSettings) { Text(stringResource(R.string.open_settings)) } },
            dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private fun PhoneEntry.numberAndLabel() = if (label.isEmpty()) number else "$number · $label"
