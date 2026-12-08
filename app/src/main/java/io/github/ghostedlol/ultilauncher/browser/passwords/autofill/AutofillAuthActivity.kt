package io.github.ghostedlol.ultilauncher.browser.passwords.autofill

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.service.autofill.Dataset
import android.service.autofill.FillResponse
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import android.widget.Toast
import androidx.core.content.IntentCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import io.github.ghostedlol.ultilauncher.browser.passwords.BiometricUnlock
import io.github.ghostedlol.ultilauncher.browser.passwords.OriginMatcher
import io.github.ghostedlol.ultilauncher.browser.passwords.PasswordVault
import io.github.ghostedlol.ultilauncher.browser.passwords.VaultEntry
import io.github.ghostedlol.ultilauncher.browser.passwords.VaultLockedException
import io.github.ghostedlol.ultilauncher.browser.passwords.VaultMerge
import io.github.ghostedlol.ultilauncher.browser.passwords.VaultUnavailableException
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Shown by the system when the user taps the "Unlock" suggestion (action FILL) or confirms saving a
 * new login (action SAVE). It has no content of its own: it just asks for biometrics and finishes.
 */
@AndroidEntryPoint
@Suppress("DEPRECATION")
class AutofillAuthActivity : FragmentActivity() {

    @Inject lateinit var vault: PasswordVault

    @Inject lateinit var unlock: BiometricUnlock

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val origin = intent.getStringExtra(EXTRA_ORIGIN)
        if (origin == null) {
            cancel()
            return
        }
        lifecycleScope.launch {
            val label = OriginMatcher.host(origin) ?: origin.removePrefix("androidapp://")
            when (intent.action) {
                ACTION_FILL -> fill(origin, label)
                ACTION_SAVE -> save(origin, label)
                else -> cancel()
            }
        }
    }

    private suspend fun fill(origin: String, label: String) {
        if (!unlock.unlock(this, "Fill password", label)) return cancel()
        val entries = try {
            vault.entriesFor(origin)
        } catch (_: VaultLockedException) {
            return cancel()
        } catch (_: VaultUnavailableException) {
            return cancel()
        }
        if (entries.isEmpty()) {
            Toast.makeText(this, "No saved login for $label", Toast.LENGTH_SHORT).show()
            return cancel()
        }
        val userId: AutofillId? = IntentCompat.getParcelableExtra(intent, EXTRA_USERNAME_ID, AutofillId::class.java)
        val passId: AutofillId? = IntentCompat.getParcelableExtra(intent, EXTRA_PASSWORD_ID, AutofillId::class.java)
        val response = FillResponse.Builder()
        entries.take(MAX_DATASETS).forEach { e ->
            val text = if (e.username.isBlank()) e.title else "${e.username} · ${e.title}"
            val views = RemoteViews(packageName, android.R.layout.simple_list_item_1).apply {
                setTextViewText(android.R.id.text1, text)
            }
            val ds = Dataset.Builder(views)
            if (userId != null) ds.setValue(userId, AutofillValue.forText(e.username))
            if (passId != null) ds.setValue(passId, AutofillValue.forText(e.password))
            response.addDataset(ds.build())
        }
        setResult(Activity.RESULT_OK, Intent().putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, response.build()))
        finish()
    }

    private suspend fun save(origin: String, label: String) {
        val username = intent.getStringExtra(EXTRA_USERNAME).orEmpty()
        val password = intent.getStringExtra(EXTRA_PASSWORD).orEmpty()
        if (password.isEmpty() || !unlock.unlock(this, "Save password for $label", username.ifBlank { null })) return cancel()
        try {
            val now = System.currentTimeMillis()
            val result = vault.update { existing ->
                val m = VaultMerge.merge(existing, listOf(VaultEntry(url = origin, username = username, password = password, createdAt = now, updatedAt = now)), now)
                m.entries to m
            }
            val msg = if (result.updated > 0) "Password updated" else if (result.added > 0) "Password saved" else "Already saved"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            setResult(Activity.RESULT_OK)
            finish()
        } catch (_: VaultLockedException) {
            cancel()
        } catch (_: VaultUnavailableException) {
            Toast.makeText(this, "Passwords are unavailable. Open Passwords in launcher options.", Toast.LENGTH_LONG).show()
            cancel()
        }
    }

    private fun cancel() {
        setResult(Activity.RESULT_CANCELED)
        finish()
    }

    companion object {
        const val ACTION_FILL = "io.github.ghostedlol.ultilauncher.autofill.FILL"
        const val ACTION_SAVE = "io.github.ghostedlol.ultilauncher.autofill.SAVE"
        const val EXTRA_ORIGIN = "origin"
        const val EXTRA_USERNAME_ID = "username_id"
        const val EXTRA_PASSWORD_ID = "password_id"
        const val EXTRA_USERNAME = "username"
        const val EXTRA_PASSWORD = "password"
        private const val MAX_DATASETS = 5
    }
}
