package com.automateandroid.claude

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.automateandroid.brain.BrainProblem
import com.automateandroid.brain.ClaudeBrain
import com.automateandroid.brain.ClaudeModel
import com.automateandroid.brain.LooseBrain

/** The user's API key and choice of model. */
interface ClaudeSettings {
    val hasKey: Boolean
    var model: ClaudeModel

    /** Null when [key] works. */
    suspend fun check(key: String): BrainProblem?
    fun save(key: String)
    fun removeKey()

    /** Null when there is no key. */
    fun brain(): LooseBrain?
}

/** Keeps the API key encrypted, see [LockedText]. */
class StoredClaudeSettings(context: Context) : ClaudeSettings {
    private val stored = context.getSharedPreferences("claude", Context.MODE_PRIVATE)
    private val lockedKey = LockedText(stored, "key", alias = "claude_api_key")
    private var current: ClaudeBrain? = null

    override var hasKey by mutableStateOf(lockedKey.exists)
        private set

    private var chosenModel by mutableStateOf(
        ClaudeModel.entries.find { it.id == stored.getString("model", null) } ?: ClaudeModel.Opus,
    )
    override var model: ClaudeModel
        get() = chosenModel
        set(value) {
            stored.edit { putString("model", value.id) }
            chosenModel = value
            forgetBrain()
        }

    override suspend fun check(key: String): BrainProblem? = ClaudeBrain(key, model).use { it.problemWithKey() }

    override fun save(key: String) {
        lockedKey.save(key)
        hasKey = true
        forgetBrain()
    }

    override fun removeKey() {
        lockedKey.remove()
        hasKey = false
        forgetBrain()
    }

    override fun brain(): LooseBrain? {
        current?.let { return it }
        val key = lockedKey.load()
        // Happens if Android has discarded the lock. The key then has to be entered again.
        if (key == null) hasKey = false
        return key?.let { ClaudeBrain(it, model) }.also { current = it }
    }

    private fun forgetBrain() {
        current?.close()
        current = null
    }
}
