package io.github.ghostedlol.ultilauncher.data.secrets

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Small encrypted key/value store for user secrets (API keys, OAuth tokens, pairing tokens).
 *
 * Values live in one file in app-private storage, encrypted with AES-256-GCM under a
 * non-exportable Android Keystore key. Nothing here is ever logged or backed up
 * (allowBackup is off). Use [SecretKeys] for key names.
 *
 * Secrets that must sit behind a biometric prompt (Authenticator) use their own
 * auth-bound key instead; see the Authenticator feature.
 */
@Singleton
class SecretStore @Inject constructor(@ApplicationContext context: Context) {

    private val file = File(context.noBackupFilesDir, "secrets.bin")
    private val mutex = Mutex()
    private var cache: MutableMap<String, String>? = null

    private val _keys = MutableStateFlow<Set<String>>(emptySet())

    /** Names of keys that currently hold a value. Emits after every change. */
    val keys: StateFlow<Set<String>> = _keys.asStateFlow()

    suspend fun get(key: String): String? = mutex.withLock { load()[key] }

    suspend fun has(key: String): Boolean = get(key) != null

    suspend fun put(key: String, value: String?) = mutex.withLock {
        val map = load()
        if (value.isNullOrEmpty()) map.remove(key) else map[key] = value
        save(map)
    }

    suspend fun remove(key: String) = put(key, null)

    private suspend fun load(): MutableMap<String, String> {
        cache?.let { return it }
        val map = withContext(Dispatchers.IO) {
            runCatching { if (file.exists()) decode(decrypt(file.readBytes())) else mutableMapOf() }
                .getOrDefault(mutableMapOf()) // Key lost (e.g. restore to a new device): start empty.
        }
        cache = map
        _keys.value = map.keys.toSet()
        return map
    }

    private suspend fun save(map: MutableMap<String, String>) {
        withContext(Dispatchers.IO) {
            val tmp = File(file.parentFile, "secrets.bin.tmp")
            tmp.writeBytes(encrypt(JSONObject(map as Map<*, *>).toString().toByteArray()))
            tmp.renameTo(file)
        }
        cache = map
        _keys.value = map.keys.toSet()
    }

    private fun decode(bytes: ByteArray): MutableMap<String, String> {
        val obj = JSONObject(String(bytes))
        return obj.keys().asSequence().associateWith { obj.getString(it) }.toMutableMap()
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val iv = cipher.iv
        return byteArrayOf(iv.size.toByte()) + iv + cipher.doFinal(plain)
    }

    private fun decrypt(data: ByteArray): ByteArray {
        val ivLen = data[0].toInt()
        val iv = data.copyOfRange(1, 1 + ivLen)
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
        return cipher.doFinal(data, 1 + ivLen, data.size - 1 - ivLen)
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "ultilauncher_secrets_v1"
        const val TRANSFORM = "AES/GCM/NoPadding"
    }
}

/** Key names, one block per feature, so parallel features don't collide. */
object SecretKeys {
    // Phase 4: Google (email + display name only; access tokens are never stored)
    const val GOOGLE_ACCOUNT = "google.account"

    // Phase 5: Claude
    const val ANTHROPIC_API_KEY = "anthropic.api_key"

    // Phase 6: PC companion (one paired PC)
    const val PC_PAIRING = "pc.pairing" // JSON: host, port, token, cert fingerprint, name, mac

    // Phase 8: Microsoft (MSAL keeps its own token cache; this is only for non-MSAL fallbacks)
    const val MS_ACCOUNT = "ms.account"

    // Phase 3.3b: browser password manager. JSON list of saved origins (no usernames or passwords),
    // readable without biometrics so the browser can show a fill button only where something matches.
    const val PASSWORDS_ORIGIN_INDEX = "passwords.origin_index"
}
