package com.automateandroid.claude

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val STORE = "AndroidKeyStore"
private const val CIPHER = "AES/GCM/NoPadding"

/**
 * One secret, kept encrypted. The key that unlocks it is made inside Android's Keystore and cannot
 * leave this phone, so the stored text is useless anywhere else.
 */
class LockedText(private val stored: SharedPreferences, private val name: String, private val alias: String) {
    val exists get() = stored.contains(name)

    fun save(text: String) {
        val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.ENCRYPT_MODE, lock() ?: newLock()) }
        val secret = cipher.doFinal(text.toByteArray())
        stored.edit {
            putString(name, Base64.encodeToString(secret, Base64.NO_WRAP))
            putString("${name}_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
        }
    }

    /** Null if there is none, or if Android has discarded the lock. */
    fun load(): String? {
        val secret = stored.getString(name, null) ?: return null
        val iv = stored.getString("${name}_iv", null) ?: return null
        return try {
            val spec = GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP))
            val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.DECRYPT_MODE, lock() ?: return null, spec) }
            String(cipher.doFinal(Base64.decode(secret, Base64.NO_WRAP)))
        } catch (_: GeneralSecurityException) {
            null
        }
    }

    fun remove() {
        stored.edit {
            remove(name)
            remove("${name}_iv")
        }
        KeyStore.getInstance(STORE).apply { load(null) }.deleteEntry(alias)
    }

    private fun lock() = KeyStore.getInstance(STORE).apply { load(null) }.getKey(alias, null) as SecretKey?

    private fun newLock(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).run {
        init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        generateKey()
    }
}
