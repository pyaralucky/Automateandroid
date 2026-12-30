package com.automateandroid.home

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.automateandroid.R
import com.automateandroid.phone.InstalledApp
import com.automateandroid.phone.simplified

/** Which app the user meant by a name that fits two of them, such as "cloud" for Claude. Kept only on the phone. */
class HeardApps(context: Context) {
    private val store = context.getSharedPreferences("heard_apps", Context.MODE_PRIVATE)

    fun find(name: String, apps: List<InstalledApp>): InstalledApp? =
        store.getString(name.simplified().trim(), null)?.let { key -> apps.find { it.key == key } }

    fun remember(name: String, app: InstalledApp) = store.edit { putString(name.simplified().trim(), app.key) }
}

class AppChoice(val heard: String, val apps: List<InstalledApp>)

@Composable
fun AppChoiceCard(choice: AppChoice, onChoose: (InstalledApp) -> Unit, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.which_app)) },
    text = {
        Column {
            Text(stringResource(R.string.which_app_detail, choice.heard), Modifier.padding(bottom = 8.dp))
            choice.apps.forEach {
                Text(
                    it.label,
                    Modifier.fillMaxWidth().clickable { onChoose(it) }.padding(vertical = 14.dp),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    },
    confirmButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
)
