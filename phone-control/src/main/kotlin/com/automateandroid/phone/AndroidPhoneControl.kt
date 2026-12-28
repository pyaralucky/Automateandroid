package com.automateandroid.phone

import android.Manifest
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.Settings
import java.text.Collator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class AndroidPhoneControl(context: Context) : PhoneControl {
    private val context = context.applicationContext
    private val launcherApps = this.context.getSystemService(LauncherApps::class.java)
    private val userManager = this.context.getSystemService(UserManager::class.java)

    override fun installedApps(): Flow<List<InstalledApp>> = callbackFlow {
        val callback = object : LauncherApps.Callback() {
            override fun onPackageAdded(packageName: String, user: UserHandle) = changed()
            override fun onPackageRemoved(packageName: String, user: UserHandle) = changed()
            override fun onPackageChanged(packageName: String, user: UserHandle) = changed()
            override fun onPackagesAvailable(names: Array<String>, user: UserHandle, replacing: Boolean) = changed()
            override fun onPackagesUnavailable(names: Array<String>, user: UserHandle, replacing: Boolean) = changed()

            private fun changed() {
                trySend(Unit)
            }
        }
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        send(Unit)
        awaitClose { launcherApps.unregisterCallback(callback) }
    }.conflate().map { loadApps() }.flowOn(Dispatchers.IO)

    override fun icon(app: InstalledApp): Drawable? = find(app)?.getBadgedIcon(0)

    override fun open(app: InstalledApp): Boolean = withProfile(app) { user ->
        launcherApps.startMainActivity(app.component, user, null, null)
    }

    override fun openAppInfo(app: InstalledApp): Boolean = withProfile(app) { user ->
        launcherApps.startAppDetailsActivity(app.component, user, null, null)
    }

    override fun openOwnAppInfo(): Boolean = start(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
    )

    override suspend fun findContacts(name: String): List<PhoneEntry> = withContext(Dispatchers.IO) {
        matchContacts(loadNumbers(), name)
    }

    override fun call(number: String): Boolean {
        val allowed = context.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val action = if (allowed) Intent.ACTION_CALL else Intent.ACTION_DIAL
        return start(Intent(action, Uri.fromParts("tel", number, null)))
    }

    override fun isDefaultHome(): Boolean =
        context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)

    override fun openHomeAppSettings(): Boolean = start(Intent(Settings.ACTION_HOME_SETTINGS))

    private fun loadNumbers(): List<PhoneEntry> {
        val columns = arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.TYPE, Phone.LABEL)
        return context.contentResolver.query(Phone.CONTENT_URI, columns, null, null, null)?.use { rows ->
            buildList {
                while (rows.moveToNext()) {
                    val name = rows.getString(0) ?: continue
                    val number = rows.getString(1) ?: continue
                    val label = Phone.getTypeLabel(context.resources, rows.getInt(2), rows.getString(3))
                    add(PhoneEntry(name, number, label.toString()))
                }
            }
        }.orEmpty()
    }

    private fun loadApps(): List<InstalledApp> {
        val byName = Collator.getInstance()
        return launcherApps.profiles
            .flatMap { user -> launcherApps.getActivityList(null, user) }
            .filter { it.componentName.packageName != context.packageName }
            .map { it.toInstalledApp() }
            .sortedWith { a, b -> byName.compare(a.label, b.label) }
    }

    private fun LauncherActivityInfo.toInstalledApp() = InstalledApp(
        label = label.toString(),
        packageName = componentName.packageName,
        activityName = componentName.className,
        profile = userManager.getSerialNumberForUser(user),
    )

    private fun find(app: InstalledApp): LauncherActivityInfo? {
        val user = userManager.getUserForSerialNumber(app.profile) ?: return null
        return launcherApps.getActivityList(app.packageName, user).find { it.componentName == app.component }
    }

    private fun withProfile(app: InstalledApp, action: (UserHandle) -> Unit): Boolean {
        val user = userManager.getUserForSerialNumber(app.profile) ?: return false
        return attempt { action(user) }
    }

    private fun start(intent: Intent): Boolean = attempt {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun attempt(action: () -> Unit): Boolean = try {
        action()
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        // Some phones refuse to open certain system or locked-profile apps.
        false
    }

    private val InstalledApp.component get() = ComponentName(packageName, activityName)
}
