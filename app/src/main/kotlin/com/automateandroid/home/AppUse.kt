package com.automateandroid.home

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.automateandroid.phone.InstalledApp

private const val DOCK_SIZE = 4

/** What to show before there is anything to count. */
private val FirstNames = listOf("Phone", "Messages", "Messaging", "WhatsApp", "Camera", "Maps")

/** Counts how often each app is opened from Jarvis. Kept only on the phone. */
class AppUse(context: Context) {
    private val store = context.getSharedPreferences("app_use", Context.MODE_PRIVATE)
    private var counts by mutableStateOf(store.all.mapValues { it.value as? Int ?: 0 })

    fun opened(app: InstalledApp) {
        val count = (counts[app.key] ?: 0) + 1
        store.edit { putInt(app.key, count) }
        counts = counts + (app.key to count)
    }

    /** The apps opened most, by name, so that they do not swap places each time. */
    fun dock(apps: List<InstalledApp>): List<InstalledApp> = apps
        .sortedWith(
            compareByDescending<InstalledApp> { counts[it.key] ?: 0 }
                .thenBy { FirstNames.indexOf(it.label).let { place -> if (place < 0) FirstNames.size else place } },
        )
        .take(DOCK_SIZE)
        .sortedBy { it.label.lowercase() }
}

internal val InstalledApp.key get() = "$packageName/$activityName/$profile"
