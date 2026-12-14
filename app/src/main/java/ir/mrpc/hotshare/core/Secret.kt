package ir.mrpc.hotshare.core

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Keeps secrets (connection code, hotspot password, last link) encrypted at rest with a non-exportable Android Keystore key
 * (AES-256-GCM). Values written by older versions (plain text) are read as-is and re-written encrypted on the next save.
 * If the key is ever lost, the value reads as empty and the caller creates a new one - it never crashes.
 */
object Secret {
    private const val ALIAS = "hotshare_secret_v1"
    private const val TAG = "enc1:"

    private fun key(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).build()
            )
        }.generateKey()
    }.getOrNull()

    fun enc(plain: String): String {
        if (plain.isEmpty()) return plain
        val k = key() ?: return plain
        return runCatching {
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, k) }
            TAG + Wire.b64Encode(c.iv + c.doFinal(plain.toByteArray(Charsets.UTF_8)))
        }.getOrDefault(plain)
    }

    fun dec(stored: String): String {
        if (!stored.startsWith(TAG)) return stored
        val k = key() ?: return ""
        return runCatching {
            val raw = Wire.b64Decode(stored.substring(TAG.length))!!
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, raw, 0, 12)) }
            String(c.doFinal(raw, 12, raw.size - 12), Charsets.UTF_8)
        }.getOrDefault("")
    }
}
