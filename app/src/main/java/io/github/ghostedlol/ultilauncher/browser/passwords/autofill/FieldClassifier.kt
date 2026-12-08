package io.github.ghostedlol.ultilauncher.browser.passwords.autofill

import android.text.InputType

enum class FieldRole { Password, Username, UsernameWeak, Other }

/** What an autofill view node tells us about itself, independent of the framework classes. */
data class FieldSignals(
    val autofillHints: List<String> = emptyList(),
    val inputType: Int = 0,
    val htmlType: String? = null,
    val htmlAutocomplete: String? = null,
    val htmlName: String? = null,
    val idEntry: String? = null,
    val hint: String? = null,
)

/** Decides whether a field is a username or password field. Pure, so it is unit-tested. */
object FieldClassifier {
    private val USER_WORDS = listOf("user", "login", "email", "e-mail", "account", "phone", "identifier", "signin", "sign-in")
    private val PASS_WORDS = listOf("pass", "pwd", "passwd")

    fun classify(s: FieldSignals): FieldRole {
        val hints = s.autofillHints.map { it.lowercase() }
        if (hints.any { it == "password" || it == "newpassword" || it == "current-password" || it == "new-password" }) return FieldRole.Password
        if (hints.any { it == "username" || it == "emailaddress" || it == "email" || it == "newusername" }) return FieldRole.Username

        val ac = s.htmlAutocomplete?.lowercase()?.split(' ').orEmpty()
        if (ac.any { it == "current-password" || it == "new-password" }) return FieldRole.Password
        if (ac.any { it == "username" || it == "email" }) return FieldRole.Username

        val htmlType = s.htmlType?.lowercase()
        if (htmlType == "password") return FieldRole.Password

        val cls = s.inputType and InputType.TYPE_MASK_CLASS
        val variation = s.inputType and InputType.TYPE_MASK_VARIATION
        if (cls == InputType.TYPE_CLASS_TEXT &&
            (
                variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                )
        ) {
            return FieldRole.Password
        }
        if (cls == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD) return FieldRole.Password
        if (htmlType == "email") return FieldRole.Username
        if (cls == InputType.TYPE_CLASS_TEXT &&
            (variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS || variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)
        ) {
            return FieldRole.Username
        }

        // Name / id / hint text: weak evidence, only used when a password field sits next to it.
        val text = listOfNotNull(s.idEntry, s.htmlName, s.hint).joinToString(" ").lowercase()
        if (text.isNotBlank()) {
            if (PASS_WORDS.any { it in text } && "username" !in text) return FieldRole.Password
            if (USER_WORDS.any { it in text } && (htmlType == null || htmlType == "text" || htmlType == "tel")) return FieldRole.UsernameWeak
        }
        return FieldRole.Other
    }

    data class Pick(val username: Int?, val password: Int?)

    /**
     * Chooses the login fields from [roles] (document order). The password is the first password
     * field; the username is the nearest strong (else weak) username field before it. A strong
     * username with no password field at all (first step of a two-step login) is returned alone.
     */
    fun pick(roles: List<FieldRole>): Pick {
        val pw = roles.indexOf(FieldRole.Password).takeIf { it >= 0 }
        if (pw == null) {
            val u = roles.indexOf(FieldRole.Username).takeIf { it >= 0 }
            return Pick(u, null)
        }
        val before = roles.subList(0, pw)
        val user = before.indexOfLast { it == FieldRole.Username }.takeIf { it >= 0 }
            ?: before.indexOfLast { it == FieldRole.UsernameWeak }.takeIf { it >= 0 }
        return Pick(user, pw)
    }
}
