package com.automateandroid.backup

import android.content.Context
import androidx.core.content.edit
import com.automateandroid.brain.ListName
import com.automateandroid.phone.PhoneControl
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** What goes into a backup. The Claude key and the recent commands are left out on purpose. */
private val stores = listOf(
    "people", "places", "ready_messages", "birthdays", "routines", "bills", "playlists", "notes", "expenses",
    "voice_lessons", "heard_apps", "blocked_apps", "app_use", "voice", "calls",
) + ListName.entries.map { "list_${it.name.lowercase()}" }

/** Everything the user has told Jarvis, as one text. */
fun collectBackup(context: Context, phone: PhoneControl, now: Long): String {
    val saved = JSONObject()
    stores.forEach { store ->
        val values = JSONObject()
        context.getSharedPreferences(store, Context.MODE_PRIVATE).all.forEach { (name, value) ->
            val kind = when (value) {
                is String -> "text"
                is Boolean -> "yes_no"
                is Int -> "int"
                is Long -> "long"
                else -> return@forEach
            }
            values.put(name, JSONArray().put(kind).put(value))
        }
        saved.put(store, values)
    }
    return JSONObject().put("saved", now).put("stores", saved).put("reminders", phone.exportReminders()).toString()
}

/** A backup that has been opened. [saved] is when it was made. */
class ReadyBackup(val saved: Long, private val stored: JSONObject, private val reminders: String) {
    /** Puts what is in the backup in place of what is on the phone. */
    fun restore(context: Context, phone: PhoneControl) {
        stores.forEach { store ->
            val values = stored.optJSONObject(store) ?: return@forEach
            context.getSharedPreferences(store, Context.MODE_PRIVATE).edit(commit = true) {
                clear()
                values.keys().forEach { name ->
                    val value = values.getJSONArray(name)
                    when (value.getString(0)) {
                        "text" -> putString(name, value.getString(1))
                        "yes_no" -> putBoolean(name, value.getBoolean(1))
                        "int" -> putInt(name, value.getInt(1))
                        "long" -> putLong(name, value.getLong(1))
                    }
                }
            }
        }
        phone.restoreReminders(reminders)
    }
}

/** Null if [text] is not what [collectBackup] makes. Everything is checked here, so that a restore cannot stop halfway. */
fun readBackup(text: String): ReadyBackup? = try {
    val json = JSONObject(text)
    val stored = json.getJSONObject("stores")
    stored.keys().forEach { store ->
        val values = stored.getJSONObject(store)
        values.keys().forEach { name ->
            val value = values.getJSONArray(name)
            when (value.getString(0)) {
                "yes_no" -> value.getBoolean(1)
                "int" -> value.getInt(1)
                "long" -> value.getLong(1)
                else -> value.getString(1)
            }
        }
    }
    ReadyBackup(json.getLong("saved"), stored, json.getString("reminders"))
} catch (_: JSONException) {
    null
}
