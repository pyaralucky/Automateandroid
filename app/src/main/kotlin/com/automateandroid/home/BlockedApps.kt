package com.automateandroid.home

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.automateandroid.phone.InstalledApp
import com.automateandroid.phone.simplified

private val moneyOrSecrets = Regex(
    """bank|\bpay|paytm|phonepe|\bupi\b|\bbhim|wallet|\bcred\b|mobikwik|paisa|\byono|imobile|""" +
        """authenticator|password|bitwarden|lastpass|keepass""",
)

/**
 * Apps that a command must not open. Bank, payment and password apps are blocked until the user
 * says otherwise. Tapping an icon always works.
 */
class BlockedApps(context: Context) {
    private val choices = context.getSharedPreferences("blocked_apps", Context.MODE_PRIVATE)
    private var chosen by mutableStateOf(load())

    operator fun contains(app: InstalledApp): Boolean =
        chosen[app.packageName] ?: moneyOrSecrets.containsMatchIn("${app.label.simplified()} ${app.packageName}")

    fun set(app: InstalledApp, blocked: Boolean) {
        choices.edit { putBoolean(app.packageName, blocked) }
        chosen = load()
    }

    private fun load(): Map<String, Boolean> =
        choices.all.mapNotNull { (name, blocked) -> (blocked as? Boolean)?.let { name to it } }.toMap()
}
