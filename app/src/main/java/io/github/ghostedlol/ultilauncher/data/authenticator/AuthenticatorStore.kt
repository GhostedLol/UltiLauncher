package io.github.ghostedlol.ultilauncher.data.authenticator

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.UserNotAuthenticatedException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/** The Authenticator data can't be decrypted any more (lock screen removed or biometrics changed). */
class AuthenticatorUnreadable : Exception("Authenticator data can't be decrypted on this phone any more")

/**
 * Encrypted storage for authenticator secrets.
 *
 * Uses its OWN Android Keystore AES-256-GCM key (separate from `SecretStore`) that requires
 * user authentication (biometric or screen lock) within the last [AUTH_VALIDITY_SECONDS]. Without a
 * fresh authentication, [load] and [save] throw [UserNotAuthenticatedException]; the caller runs a
 * BiometricPrompt and retries. Secrets are never logged, and never leave the encrypted file except
 * in memory while the viewer is open.
 */
@Singleton
class AuthenticatorStore @Inject constructor(@ApplicationContext context: Context) {

    private val file = File(context.noBackupFilesDir, "authenticator.bin")

    /** True once something has been saved (the file exists); readable without authenticating. */
    fun hasData(): Boolean = file.exists()

    @Throws(UserNotAuthenticatedException::class, AuthenticatorUnreadable::class)
    suspend fun load(): List<OtpAccount> = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext emptyList()
        try {
            decode(decrypt(file.readBytes()))
        } catch (e: UserNotAuthenticatedException) {
            throw e
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw AuthenticatorUnreadable()
        } catch (e: java.security.GeneralSecurityException) {
            throw AuthenticatorUnreadable()
        }
    }

    @Throws(UserNotAuthenticatedException::class, AuthenticatorUnreadable::class)
    suspend fun save(accounts: List<OtpAccount>) = withContext(Dispatchers.IO) {
        try {
            val tmp = File(file.parentFile, "authenticator.bin.tmp")
            tmp.writeBytes(encrypt(encode(accounts)))
            if (!tmp.renameTo(file)) throw java.io.IOException("Couldn't save")
        } catch (e: UserNotAuthenticatedException) {
            throw e
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw AuthenticatorUnreadable()
        }
    }

    /** Deletes the encrypted file and the key (used when the data is unreadable, or on request). */
    fun reset() {
        file.delete()
        runCatching { KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.deleteEntry(ALIAS) }
    }

    private fun encode(accounts: List<OtpAccount>): ByteArray {
        val arr = JSONArray()
        accounts.forEach { a ->
            arr.put(
                JSONObject()
                    .put("issuer", a.issuer)
                    .put("name", a.name)
                    .put("secret", Base64.getEncoder().encodeToString(a.secret))
                    .put("algorithm", a.algorithm.name)
                    .put("digits", a.digits)
                    .put("type", a.type.name)
                    .put("counter", a.counter)
                    .put("period", a.period),
            )
        }
        return arr.toString().toByteArray()
    }

    private fun decode(bytes: ByteArray): List<OtpAccount> {
        val arr = JSONArray(String(bytes))
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            OtpAccount(
                issuer = o.optString("issuer"),
                name = o.optString("name"),
                secret = Base64.getDecoder().decode(o.getString("secret")),
                algorithm = runCatching { OtpAlgorithm.valueOf(o.optString("algorithm")) }.getOrDefault(OtpAlgorithm.SHA1),
                digits = o.optInt("digits", 6),
                type = runCatching { OtpType.valueOf(o.optString("type")) }.getOrDefault(OtpType.Totp),
                counter = o.optLong("counter", 0),
                period = o.optInt("period", 30),
            )
        }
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
                .setUserAuthenticationRequired(true)
                .setUserAuthenticationParameters(
                    AUTH_VALIDITY_SECONDS,
                    KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
                )
                // Adding a fingerprint later must not destroy the user's codes.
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
        const val AUTH_VALIDITY_SECONDS = 30
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val ALIAS = "ultilauncher_authenticator_v1"
        private const val TRANSFORM = "AES/GCM/NoPadding"
    }
}
