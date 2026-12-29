package com.automateandroid.claude

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.automateandroid.brain.BrainProblem
import com.automateandroid.brain.ClaudeBrain
import com.automateandroid.brain.ClaudeModel
import com.automateandroid.brain.LooseBrain
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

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

private const val STORE = "AndroidKeyStore"
private const val ALIAS = "claude_api_key"
private const val CIPHER = "AES/GCM/NoPadding"

/**
 * Keeps the API key encrypted. The key that unlocks it is made inside Android's Keystore and cannot
 * leave this phone, so the stored text is useless anywhere else.
 */
class StoredClaudeSettings(context: Context) : ClaudeSettings {
    private val stored = context.getSharedPreferences("claude", Context.MODE_PRIVATE)
    private var current: ClaudeBrain? = null

    override var hasKey by mutableStateOf(stored.contains("key"))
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
        val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.ENCRYPT_MODE, lock() ?: newLock()) }
        val secret = cipher.doFinal(key.toByteArray())
        stored.edit {
            putString("key", Base64.encodeToString(secret, Base64.NO_WRAP))
            putString("key_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
        }
        hasKey = true
        forgetBrain()
    }

    override fun removeKey() {
        stored.edit {
            remove("key")
            remove("key_iv")
        }
        KeyStore.getInstance(STORE).apply { load(null) }.deleteEntry(ALIAS)
        hasKey = false
        forgetBrain()
    }

    override fun brain(): LooseBrain? {
        current?.let { return it }
        val key = load()
        // Happens if Android has discarded the lock. The key then has to be entered again.
        if (key == null) hasKey = false
        return key?.let { ClaudeBrain(it, model) }.also { current = it }
    }

    private fun load(): String? {
        val secret = stored.getString("key", null) ?: return null
        val iv = stored.getString("key_iv", null) ?: return null
        return try {
            val spec = GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP))
            val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.DECRYPT_MODE, lock() ?: return null, spec) }
            String(cipher.doFinal(Base64.decode(secret, Base64.NO_WRAP)))
        } catch (_: GeneralSecurityException) {
            null
        }
    }

    private fun lock() = KeyStore.getInstance(STORE).apply { load(null) }.getKey(ALIAS, null) as SecretKey?

    private fun newLock(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).run {
        init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        generateKey()
    }

    private fun forgetBrain() {
        current?.close()
        current = null
    }
}
