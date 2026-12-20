package services.liberation.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class PendingPkce(
    val codeVerifier: String,
    val state: String,
    val createdAtMs: Long,
)

/**
 * Stores the API bearer token (and short-lived PKCE browser sign-in state)
 * encrypted with an AES-256-GCM key held inside AndroidKeyStore.
 * Never writes raw secrets to plaintext preferences.
 */
class TokenStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    private fun encryptString(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val packed = ByteArray(1 + iv.size + ciphertext.size)
        packed[0] = iv.size.toByte()
        System.arraycopy(iv, 0, packed, 1, iv.size)
        System.arraycopy(ciphertext, 0, packed, 1 + iv.size, ciphertext.size)
        return Base64.encodeToString(packed, Base64.NO_WRAP)
    }

    private fun decryptString(b64: String): String? {
        return try {
            val packed = Base64.decode(b64, Base64.NO_WRAP)
            if (packed.size < 16) return null
            val ivLen = packed[0].toInt() and 0xFF
            if (ivLen < 12 || 1 + ivLen >= packed.size) return null
            val iv = packed.copyOfRange(1, 1 + ivLen)
            val ct = packed.copyOfRange(1 + ivLen, packed.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun saveToken(rawToken: String) {
        prefs.edit().putString(KEY_TOKEN, encryptString(rawToken)).apply()
    }

    fun readToken(): String? {
        val b64 = prefs.getString(KEY_TOKEN, null) ?: return null
        val plain = decryptString(b64)
        if (plain == null) clear()
        return plain
    }

    fun savePendingPkce(codeVerifier: String, state: String) {
        val json = JSONObject()
            .put("code_verifier", codeVerifier)
            .put("state", state)
            .put("created_at_ms", System.currentTimeMillis())
            .toString()
        prefs.edit().putString(KEY_PKCE, encryptString(json)).apply()
    }

    fun consumePendingPkce(): PendingPkce? {
        val b64 = prefs.getString(KEY_PKCE, null) ?: return null
        prefs.edit().remove(KEY_PKCE).apply()
        val plain = decryptString(b64) ?: return null
        return try {
            val obj = JSONObject(plain)
            val createdAt = obj.optLong("created_at_ms", 0L)
            if (System.currentTimeMillis() - createdAt > PKCE_MAX_AGE_MS) return null
            val verifier = obj.optString("code_verifier", "")
            val state = obj.optString("state", "")
            if (verifier.isBlank() || state.isBlank()) null else PendingPkce(verifier, state, createdAt)
        } catch (_: Exception) {
            null
        }
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "liberation_services_api_token_v1"
        private const val PREFS_NAME = "liberation_services_secure_prefs"
        private const val KEY_TOKEN = "enc_bearer_token"
        private const val KEY_PKCE = "enc_pending_pkce"
        private const val PKCE_MAX_AGE_MS = 10 * 60 * 1000L
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
