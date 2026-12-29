package com.automateandroid.home

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.automateandroid.brain.SensitiveCheck
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private const val KEPT = 20

/** [others] are other ways a spoken command could have been heard. [result] is what Jarvis made of it. */
data class RecentCommand(val words: String, val spoken: Boolean, val others: List<String>, val result: String)

/** The last few commands, so the user can show what went wrong. They never leave the phone by themselves. */
class RecentCommands(context: Context) {
    private val store = context.getSharedPreferences("recent_commands", Context.MODE_PRIVATE)

    /** Newest first. */
    var all by mutableStateOf(load())
        private set

    // False while the newest command was left out, so a late answer is not added to an older one.
    private var newestKept = false

    fun add(command: RecentCommand) {
        newestKept = (command.others + command.words).none(SensitiveCheck::isSensitive)
        if (newestKept) save((listOf(command) + all).take(KEPT))
    }

    /** Claude's answer comes later than the command. */
    fun changeNewestResult(result: String) {
        if (newestKept && all.isNotEmpty()) save(listOf(all.first().copy(result = result)) + all.drop(1))
    }

    fun clear() {
        newestKept = false
        save(emptyList())
    }

    private fun save(commands: List<RecentCommand>) {
        all = commands
        val json = JSONArray(
            commands.map {
                JSONObject().put("words", it.words).put("spoken", it.spoken).put("others", JSONArray(it.others)).put("result", it.result)
            },
        )
        store.edit { putString("commands", json.toString()) }
    }

    private fun load(): List<RecentCommand> = try {
        val json = JSONArray(store.getString("commands", null) ?: "[]")
        List(json.length()) { index ->
            val item = json.getJSONObject(index)
            val others = item.getJSONArray("others")
            RecentCommand(
                item.getString("words"),
                item.getBoolean("spoken"),
                List(others.length(), others::getString),
                item.getString("result"),
            )
        }
    } catch (_: JSONException) {
        emptyList()
    }
}
