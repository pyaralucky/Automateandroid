package com.automateandroid.backup

import android.util.Base64
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONException
import org.json.JSONObject

private const val FORMAT = 1
private const val CIPHER = "AES/GCM/NoPadding"

/** Makes each guess at the password slow. */
private const val ROUNDS = 600_000
private const val MOST_ROUNDS = 5_000_000

sealed interface Opened {
    data class Text(val text: String) : Opened
    data object WrongPassword : Opened
    data object NotABackup : Opened
}

/** Locks a backup with a password. Nobody can open it without that password, and it cannot be recovered. Slow on purpose. */
object BackupFile {
    fun lock(text: String, password: String): ByteArray {
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.ENCRYPT_MODE, key(password, salt, ROUNDS)) }
        val data = cipher.doFinal(text.toByteArray())
        return JSONObject()
            .put("jarvis_backup", FORMAT).put("rounds", ROUNDS)
            .put("salt", salt.encoded()).put("iv", cipher.iv.encoded()).put("data", data.encoded())
            .toString().toByteArray()
    }

    fun open(file: ByteArray, password: String): Opened {
        val salt: ByteArray
        val iv: ByteArray
        val data: ByteArray
        val rounds: Int
        try {
            val json = JSONObject(String(file))
            rounds = json.getInt("rounds")
            if (json.getInt("jarvis_backup") != FORMAT || rounds !in 1..MOST_ROUNDS) return Opened.NotABackup
            salt = json.decoded("salt")
            iv = json.decoded("iv")
            data = json.decoded("data")
        } catch (_: JSONException) {
            return Opened.NotABackup
        } catch (_: IllegalArgumentException) {
            return Opened.NotABackup
        }
        if (salt.isEmpty() || iv.isEmpty()) return Opened.NotABackup
        return try {
            val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.DECRYPT_MODE, key(password, salt, rounds), GCMParameterSpec(128, iv)) }
            Opened.Text(String(cipher.doFinal(data)))
        } catch (_: GeneralSecurityException) {
            Opened.WrongPassword
        }
    }

    private fun key(password: String, salt: ByteArray, rounds: Int) = SecretKeySpec(
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(password.toCharArray(), salt, rounds, 256)).encoded,
        "AES",
    )

    private fun ByteArray.encoded() = Base64.encodeToString(this, Base64.NO_WRAP)
    private fun JSONObject.decoded(name: String) = Base64.decode(getString(name), Base64.NO_WRAP)
}
