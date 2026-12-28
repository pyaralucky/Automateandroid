package com.automateandroid.phone

import android.graphics.drawable.Drawable
import kotlinx.coroutines.flow.Flow

/** One icon in the app list. [profile] separates a normal app from its work or cloned copy. */
data class InstalledApp(
    val label: String,
    val packageName: String,
    val activityName: String,
    val profile: Long,
)

/**
 * Everything the assistant can do to the phone. The interface and the brain only use this type,
 * so another version, such as one for LineageOS, can replace [AndroidPhoneControl].
 */
interface PhoneControl {
    /** The apps that can be opened, sorted by name. Emits again when apps are added or removed. */
    fun installedApps(): Flow<List<InstalledApp>>

    /** Null if the app has just been removed. Slow, so call it off the main thread. */
    fun icon(app: InstalledApp): Drawable?

    /** False if the app could not be opened, for example because it was just removed. */
    fun open(app: InstalledApp): Boolean

    /** Opens the phone's settings page for this app, where it can be uninstalled. */
    fun openAppInfo(app: InstalledApp): Boolean

    /** Opens the settings page of this assistant, where its permissions can be changed. */
    fun openOwnAppInfo(): Boolean

    /** The numbers of every contact that matches [name]. Needs the contacts permission. */
    suspend fun findContacts(name: String): List<PhoneEntry>

    /**
     * Calls [number] at once, so confirm with the user first. Without the phone permission it opens
     * the phone app with the number filled in instead.
     */
    fun call(number: String): Boolean

    fun isDefaultHome(): Boolean

    /** Opens the phone's own screen for choosing the home app. */
    fun openHomeAppSettings(): Boolean
}
