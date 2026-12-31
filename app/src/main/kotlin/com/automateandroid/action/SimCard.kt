package com.automateandroid.action

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.automateandroid.R
import com.automateandroid.look.Choice
import com.automateandroid.phone.PHONE_DECIDES
import com.automateandroid.phone.PhoneControl

/** Lets the user pick the SIM that Jarvis calls with. */
@Composable
fun SimCard(phone: PhoneControl, onClose: () -> Unit) {
    var chosen by remember { mutableIntStateOf(phone.callSim) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.call_sim)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.call_sim_detail))
                listOf(1 to R.string.sim_1, 2 to R.string.sim_2, PHONE_DECIDES to R.string.sim_phone).forEach { (sim, label) ->
                    Choice(stringResource(label), sim == chosen) {
                        phone.callSim = sim
                        chosen = sim
                    }
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } },
    )
}
