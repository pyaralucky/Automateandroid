package com.automateandroid

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import com.automateandroid.home.app
import com.automateandroid.phone.InstalledApp
import com.automateandroid.phone.PhoneControl
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.matchContacts
import kotlinx.coroutines.flow.MutableStateFlow

/** Records what it was told to do in [log]. */
class FakePhone(private val contacts: List<PhoneEntry> = emptyList()) : PhoneControl {
    val apps = MutableStateFlow(listOf(app("Camera"), app("Maps")))
    val log = mutableListOf<String>()
    var home = false

    override fun installedApps() = apps
    override fun icon(app: InstalledApp) = ColorDrawable(Color.RED)
    override fun open(app: InstalledApp) = log.add("open ${app.label}")
    override fun openAppInfo(app: InstalledApp) = log.add("info ${app.label}")
    override fun openOwnAppInfo() = log.add("own info")
    override suspend fun findContacts(name: String) = matchContacts(contacts, name)
    override fun call(number: String) = log.add("call $number")
    override fun isDefaultHome() = home
    override fun openHomeAppSettings() = log.add("home settings")
}
