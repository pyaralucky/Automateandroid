package com.automateandroid.phone

import android.Manifest
import android.app.SearchManager
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ClipData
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
import android.provider.AlarmClock
import android.provider.CallLog
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.MediaStore
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import java.text.Collator
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val whatsAppPackages = listOf("com.whatsapp", "com.whatsapp.w4b")

private const val MAX_NAMES = 500

private val mapsLinks =
    listOf("https://maps.app.goo.gl/", "https://goo.gl/maps/", "https://www.google.com/maps/", "https://maps.google.com/")

class AndroidPhoneControl(context: Context) : PhoneControl {
    private val context = context.applicationContext
    private val launcherApps = this.context.getSystemService(LauncherApps::class.java)
    private val reminders = Reminders(this.context)
    private val switches = Switches(this.context)
    private val watch = CarWatch(this.context)
    private val sims = Sims(this.context)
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

    override suspend fun icon(app: InstalledApp): Drawable? = withContext(Dispatchers.IO) { find(app)?.getBadgedIcon(0) }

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

    override suspend fun findSimilarContacts(name: String): List<PhoneEntry> = withContext(Dispatchers.IO) {
        similarContacts(loadNumbers(), name)
    }

    /** Names the user may say, to help offline speech. Empty until contacts access is allowed. */
    suspend fun namesToExpect(): List<String> = withContext(Dispatchers.IO) {
        val allowed = context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val contacts = if (allowed) loadNumbers().map { it.name }.distinct().take(MAX_NAMES) else emptyList()
        contacts + loadApps().map { it.label }.distinct()
    }

    override fun call(number: String): Boolean {
        val allowed = context.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val action = if (allowed) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val call = Intent(action, Uri.fromParts("tel", number, null))
        if (allowed) sims.account()?.let { call.putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it) }
        return start(call)
    }

    override var callSim: Int by sims::chosen

    override val canSendSms: Boolean by lazy {
        context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().contains(Manifest.permission.SEND_SMS)
    }

    override suspend fun sendSms(number: String, text: String): SmsResult = SmsSender(context).send(number, text)

    override fun openSms(number: String, text: String): Boolean =
        start(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).putExtra("sms_body", text))

    override fun openWhatsApp(number: String, text: String): WhatsAppResult {
        val international = internationalNumber(number) ?: return WhatsAppResult.NumberNotComplete
        val link = Uri.Builder().scheme("https").authority("wa.me").path(international.removePrefix("+"))
        if (text.isNotEmpty()) link.appendQueryParameter("text", text)
        val opened = whatsAppPackages.any { start(Intent(Intent.ACTION_VIEW, link.build()).setPackage(it)) }
        return if (opened) WhatsAppResult.Opened else WhatsAppResult.NotInstalled
    }

    /** [number] with its country code. One saved without a code is taken to be in the SIM's country. */
    private fun internationalNumber(number: String): String? {
        val telephony = context.getSystemService(TelephonyManager::class.java)
        val country = listOf(telephony.simCountryIso, telephony.networkCountryIso, Locale.getDefault().country)
            .firstOrNull { !it.isNullOrEmpty() }
        return PhoneNumberUtils.formatNumberToE164(number, country?.uppercase(Locale.ROOT))
    }

    override fun setAlarm(hour: Int, minute: Int): Boolean = start(
        Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true),
    )

    override fun startTimer(seconds: Int): Boolean = start(
        Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, seconds).putExtra(AlarmClock.EXTRA_SKIP_UI, true),
    )

    override fun showTimers(): Boolean = start(Intent(AlarmClock.ACTION_SHOW_TIMERS))

    override fun setTorch(on: Boolean): Boolean = switches.setTorch(on)

    override var volume: Int by switches::volume

    override fun mute(on: Boolean) = switches.mute(on)

    override var brightness: Int by switches::brightness

    override fun canSetBrightness(): Boolean = Settings.System.canWrite(context)

    override fun openBrightnessPermission(): Boolean =
        start(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.fromParts("package", context.packageName, null)))

    override fun pressMediaKey(key: MediaKey) = switches.press(key)

    override fun play(what: String, packageName: String?): Boolean {
        val play = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            .putExtra(SearchManager.QUERY, what)
            .setPackage(packageName)
        if (start(play)) return true
        // Some apps can only search. The user then taps the song.
        return packageName != null && start(Intent(Intent.ACTION_SEARCH).putExtra(SearchManager.QUERY, what).setPackage(packageName))
    }

    override fun openMusicLink(link: String): Boolean {
        if (!isMusicLink(link)) return false
        val open = Intent(Intent.ACTION_VIEW, Uri.parse(link))
        val inSpotify = "spotify" in link.substringAfter("://").substringBefore('/')
        return inSpotify && start(Intent(open).setPackage("com.spotify.music")) || start(open)
    }

    override fun dial(number: String): Boolean = start(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))

    override suspend fun whereabouts(): Whereabouts? = findWhereabouts(context)

    override fun battery(): BatteryState? = switches.battery()

    override suspend fun saveScreenshot(): Screenshot {
        val picture = HeldScreen.take()
        return when {
            picture != null -> withContext(Dispatchers.IO) { saveScreenshot(context, picture) }?.let { Screenshot.Saved(it, picture) } ?: Screenshot.Failed
            AssistantService.isOn(context) -> Screenshot.NoScreen
            else -> Screenshot.NotAssistant
        }
    }

    override fun dropScreenshot() = HeldScreen.drop()

    override fun sharePicture(place: Uri): Boolean {
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, place)
        // The clip is what lets the other app read this one picture.
        send.clipData = ClipData.newRawUri(null, place)
        return start(Intent.createChooser(send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
    }

    override fun openSystemPage(page: SystemPage): Boolean = when (page) {
        SystemPage.Wifi -> start(Intent(Settings.Panel.ACTION_WIFI)) || start(Intent(Settings.ACTION_WIFI_SETTINGS))
        SystemPage.Bluetooth -> start(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        // Android has this page on every version, but documents only the one for sound.
        SystemPage.DoNotDisturb -> start(Intent("android.settings.ZEN_MODE_SETTINGS")) || start(Intent(Settings.ACTION_SOUND_SETTINGS))
    }

    override fun navigate(place: String): Boolean {
        // A link the user saved from the maps app. It opens the place, with a button for directions.
        if (mapsLinks.any { place.startsWith(it) }) {
            val link = Intent(Intent.ACTION_VIEW, Uri.parse(place))
            return start(Intent(link).setPackage("com.google.android.apps.maps")) || start(link)
        }
        val directions = Uri.parse("https://www.google.com/maps/dir/?api=1").buildUpon()
            .appendQueryParameter("destination", place).build()
        return start(Intent(Intent.ACTION_VIEW, directions).setPackage("com.google.android.apps.maps")) ||
            // Any other maps app shows the place, with its own button for directions.
            start(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(place))))
    }

    override fun canSeePairedDevices(): Boolean = watch.canSeeDevices()

    override fun pairedDevices(): List<PairedDevice> = watch.paired()

    override fun car(): Car? = watch.car()

    override fun chooseCar(device: PairedDevice?) = watch.choose(device)

    override fun reminders(): List<Reminder> = reminders.all()

    override fun addReminder(text: String, time: Long, repeat: Repeat?, buttons: List<ReminderButton>, group: String, style: ReminderStyle) =
        reminders.add(text, time, repeat, buttons, group, style)

    override fun deleteReminder(id: Long) = reminders.delete(id)

    override fun exportReminders(): String = reminders.export()

    override fun restoreReminders(saved: String) = reminders.restore(saved)

    override fun closeReminder(id: Long) = reminders.stop(id)

    override var remindersRing: Boolean by reminders::ringAloud

    override fun silenceReminder() = RingService.silence()

    override fun canShowReminders(): Boolean = reminders.canShow()

    override suspend fun calendarEvents(day: LocalDate): List<CalendarEvent> = withContext(Dispatchers.IO) {
        loadEvents(context, day)
    }

    override suspend fun missedCalls(): List<MissedCall> = withContext(Dispatchers.IO) { loadMissedCalls(context) }

    override fun openCallHistory(): Boolean = start(Intent(Intent.ACTION_VIEW).setType(CallLog.Calls.CONTENT_TYPE))

    override fun isAssistant(): Boolean =
        context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_ASSISTANT)

    override fun openAssistantSettings(): Boolean =
        start(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) || start(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))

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
