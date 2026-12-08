package io.github.ghostedlol.ultilauncher.browser.passwords

import android.app.KeyguardManager
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.UserNotAuthenticatedException
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.data.secrets.SecretKeys
import io.github.ghostedlol.ultilauncher.data.secrets.SecretStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/** The vault needs a fresh biometric / device-credential unlock before it can be read or written. */
class VaultLockedException : Exception("Vault is locked")

/** No secure lock screen, or the Keystore key was invalidated (lock screen removed). */
class VaultUnavailableException(message: String, val keyLost: Boolean = false) : Exception(message)

/**
 * Saved logins, encrypted at rest with an AES-256-GCM Android Keystore key that requires user
 * authentication (biometric strong or device credential) and is usable for [WINDOW_SECONDS] after
 * each unlock. Unlock with [BiometricUnlock]; this class never shows UI and never logs secrets.
 *
 * A second, non-secret index of saved URLs lives in [SecretStore] so the browser can tell whether
 * a page has a saved login without prompting.
 */
@Singleton
class PasswordVault @Inject constructor(
    @ApplicationContext private val context: Context,
    private val secretStore: SecretStore,
) {
    private val file = File(context.noBackupFilesDir, "passwords.bin")
    private val mutex = Mutex()

    @Volatile private var authorizedUntil = 0L

    val isUnlocked: Boolean get() = System.currentTimeMillis() < authorizedUntil

    /** Called by [BiometricUnlock] after a successful prompt. */
    fun markUnlocked() {
        authorizedUntil = System.currentTimeMillis() + (WINDOW_SECONDS - 5) * 1000L
    }

    /** Forget the unlock now (leaving the Passwords screen); the next read prompts again. */
    fun lock() {
        authorizedUntil = 0L
    }

    fun isDeviceSecure(): Boolean =
        (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceSecure

    val hasVaultFile: Boolean get() = file.exists()

    suspend fun load(): List<VaultEntry> = mutex.withLock { loadLocked() }

    suspend fun save(entries: List<VaultEntry>) = mutex.withLock { saveLocked(entries) }

    /** Read-modify-write under one lock. */
    suspend fun <T> update(transform: (List<VaultEntry>) -> Pair<List<VaultEntry>, T>): T = mutex.withLock {
        val (next, result) = transform(loadLocked())
        saveLocked(next)
        result
    }

    /** Entries for [pageUrl] (best match first). Requires an unlocked vault. */
    suspend fun entriesFor(pageUrl: String): List<VaultEntry> = OriginMatcher.rank(load(), pageUrl)

    /** True if any saved login could apply to [pageUrl]. Needs no unlock. */
    suspend fun hasMatch(pageUrl: String): Boolean {
        val json = secretStore.get(SecretKeys.PASSWORDS_ORIGIN_INDEX) ?: return false
        return runCatching { VaultCodec.decodeOrigins(json).any { OriginMatcher.matches(it, pageUrl) } }.getOrDefault(false)
    }

    /** Deletes the vault and its key (used when the key was lost). */
    suspend fun reset() = mutex.withLock {
        withContext(Dispatchers.IO) {
            file.delete()
            runCatching { KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.deleteEntry(ALIAS) }
        }
        secretStore.remove(SecretKeys.PASSWORDS_ORIGIN_INDEX)
        authorizedUntil = 0L
    }

    private suspend fun loadLocked(): List<VaultEntry> {
        if (!isUnlocked) throw VaultLockedException()
        return withContext(Dispatchers.IO) {
            if (!file.exists()) return@withContext emptyList()
            try {
                VaultCodec.decode(String(decrypt(file.readBytes()), Charsets.UTF_8))
            } catch (e: UserNotAuthenticatedException) {
                authorizedUntil = 0L
                throw VaultLockedException()
            } catch (e: KeyPermanentlyInvalidatedException) {
                throw VaultUnavailableException("The vault key was invalidated", keyLost = true)
            }
        }
    }

    private suspend fun saveLocked(entries: List<VaultEntry>) {
        if (!isUnlocked) throw VaultLockedException()
        withContext(Dispatchers.IO) {
            try {
                val tmp = File(file.parentFile, "passwords.bin.tmp")
                tmp.writeBytes(encrypt(VaultCodec.encode(entries).toByteArray(Charsets.UTF_8)))
                if (!tmp.renameTo(file)) throw java.io.IOException("Could not replace vault file")
            } catch (e: UserNotAuthenticatedException) {
                authorizedUntil = 0L
                throw VaultLockedException()
            } catch (e: KeyPermanentlyInvalidatedException) {
                throw VaultUnavailableException("The vault key was invalidated", keyLost = true)
            }
        }
        secretStore.put(SecretKeys.PASSWORDS_ORIGIN_INDEX, if (entries.isEmpty()) null else VaultCodec.encodeOrigins(entries))
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!isDeviceSecure()) throw VaultUnavailableException("Set a screen lock first: the vault key needs one")
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(true)
                .setUserAuthenticationParameters(
                    WINDOW_SECONDS,
                    KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
                )
                // Adding a fingerprint must not destroy the vault; removing the lock screen still does.
                .setInvalidatedByBiometricEnrollment(false)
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

    companion object {
        /** How long the Keystore key stays usable after an unlock. */
        const val WINDOW_SECONDS = 120
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val ALIAS = "ultilauncher_passwords_v1"
        private const val TRANSFORM = "AES/GCM/NoPadding"
    }
}
