package com.repmacro.app.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The user's Gemini key, encrypted with a key that never leaves the phone's secure hardware. Not part of backups. */
class KeyVault(context: Context, private val lock: () -> SecretKey = ::phoneKey) {
    private val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private var known: String? = null

    /** Cheap enough to ask while drawing. */
    val present get() = sp.contains("gemini")

    /** Null when there is none, or when it can't be read anymore. */
    fun read(): String? = known ?: sp.getString("gemini", null)?.let { saved ->
        runCatching {
            val b = Base64.decode(saved, Base64.NO_WRAP)
            val c = Cipher.getInstance(AES)
            c.init(Cipher.DECRYPT_MODE, lock(), GCMParameterSpec(128, b, 0, 12))
            c.doFinal(b, 12, b.size - 12).decodeToString()
        }.getOrNull()
    }.also { known = it }

    fun save(key: String) {
        val c = Cipher.getInstance(AES)
        c.init(Cipher.ENCRYPT_MODE, lock())
        sp.edit { putString("gemini", Base64.encodeToString(c.iv + c.doFinal(key.encodeToByteArray()), Base64.NO_WRAP)) }
        known = key
    }

    fun remove() { sp.edit { clear() }; known = null }

    companion object {
        /** Named in res/xml/backup_rules.xml and data_rules.xml, which leave it out of backups. */
        const val FILE = "vault"
        private const val AES = "AES/GCM/NoPadding"
        private const val ALIAS = "assistant"

        private fun phoneKey(): SecretKey {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
                init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
                generateKey()
            }
        }
    }
}
