package com.automateandroid.car

import android.Manifest
import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.automateandroid.R
import com.automateandroid.phone.Car
import com.automateandroid.phone.PhoneControl
import com.automateandroid.phone.SystemPage

private val needed = listOfNotNull(
    Manifest.permission.BLUETOOTH_CONNECT,
    // For the notification that offers car mode.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.POST_NOTIFICATIONS else null,
).toTypedArray()

/** Lets the user pick the car, and shows whether the phone tells Jarvis when it connects. */
@Composable
fun CarCard(phone: PhoneControl, onOpenCarMode: () -> Unit, onClose: () -> Unit) {
    // Goes up when the phone's answers may have changed.
    var looks by remember { mutableIntStateOf(0) }
    val allowed = remember(looks) { phone.canSeePairedDevices() }
    val devices = remember(looks) { phone.pairedDevices() }
    val car = remember(looks) { phone.car() }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        refused = !phone.canSeePairedDevices()
        looks++
    }
    LifecycleResumeEffect(phone) {
        looks++
        onPauseOrDispose {}
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.car_mode)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.car_detail))
                if (!allowed) {
                    OutlinedButton({ ask.launch(needed) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.car_allow)) }
                    if (refused) {
                        Text(stringResource(R.string.car_refused))
                        OutlinedButton({ phone.openOwnAppInfo() }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.open_settings)) }
                    }
                } else {
                    Text(stringResource(R.string.car_which), style = MaterialTheme.typography.titleSmall)
                    Column {
                        // The chosen car also shows while Bluetooth is off.
                        (devices + listOfNotNull(car?.device)).distinctBy { it.address }.forEach { device ->
                            Choice(device.name, device.address == car?.device?.address) {
                                phone.chooseCar(device)
                                looks++
                            }
                        }
                        Choice(stringResource(R.string.car_none), car == null) {
                            phone.chooseCar(null)
                            looks++
                        }
                    }
                    if (devices.isEmpty()) {
                        Text(stringResource(R.string.car_no_devices))
                        OutlinedButton({ phone.openSystemPage(SystemPage.Bluetooth) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.car_bluetooth)) }
                    }
                    if (car != null) Noticed(car, phone)
                }
                OutlinedButton(onOpenCarMode, Modifier.fillMaxWidth()) { Text(stringResource(R.string.car_open)) }
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
private fun Noticed(car: Car, phone: PhoneControl) {
    val time = if (car.noticed == 0L) {
        stringResource(R.string.car_never_noticed)
    } else {
        val moment = DateUtils.formatDateTime(LocalContext.current, car.noticed, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME)
        stringResource(R.string.car_noticed, moment)
    }
    Text(time, style = MaterialTheme.typography.titleSmall)
    Text(stringResource(R.string.car_autostart))
    OutlinedButton({ phone.openOwnAppInfo() }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.car_app_settings)) }
}

@Composable
private fun Choice(label: String, chosen: Boolean, onChoose: () -> Unit) = Row(
    Modifier.fillMaxWidth().selectable(chosen, role = Role.RadioButton, onClick = onChoose),
    verticalAlignment = Alignment.CenterVertically,
) {
    RadioButton(chosen, onClick = null, Modifier.padding(12.dp))
    Text(label)
}
