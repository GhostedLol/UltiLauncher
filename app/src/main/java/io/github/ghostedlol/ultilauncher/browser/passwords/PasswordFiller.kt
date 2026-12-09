package io.github.ghostedlol.ultilauncher.browser.passwords

import androidx.fragment.app.FragmentActivity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * API for the browser core (3.3a). On page load (https/http only):
 *
 * ```
 * if (passwordFiller.matches(url)) showFillButton()            // suspend, no prompt
 * // user taps "Fill password":
 * passwordFiller.fill(activity, url, choose = { list -> pickOrNull(list) }) { js -> webView.evaluateJavascript(js, null) }
 * ```
 * [fill] shows the biometric prompt, picks the entry (asks [choose] when several match) and hands the
 * ready-to-run script to [evaluate]. The script only touches the top frame, and secrets exist
 * only inside that string.
 */
@Singleton
class PasswordFiller @Inject constructor(
    private val vault: PasswordVault,
    private val unlock: BiometricUnlock,
) {
    /** True when a saved login could apply to [url]. No prompt. */
    suspend fun matches(url: String): Boolean = vault.hasMatch(url)

    /**
     * @return the entry used, or null if cancelled, locked out, or nothing matched.
     */
    suspend fun fill(
        activity: FragmentActivity,
        url: String,
        choose: suspend (List<VaultEntry>) -> VaultEntry? = { it.firstOrNull() },
        evaluate: (String) -> Unit,
    ): VaultEntry? {
        if (!unlock.unlock(activity, "Fill password", OriginMatcher.host(url))) return null
        val candidates = try {
            vault.entriesFor(url)
        } catch (_: VaultLockedException) {
            return null
        } catch (_: VaultUnavailableException) {
            return null
        }
        val entry = when (candidates.size) {
            0 -> null
            1 -> candidates.first()
            else -> choose(candidates)
        } ?: return null
        evaluate(script(entry))
        return entry
    }

    /** The script for a chosen entry, for callers that do their own unlock and selection. */
    fun script(entry: VaultEntry): String = FillScript.build(entry.username, entry.password)
}
