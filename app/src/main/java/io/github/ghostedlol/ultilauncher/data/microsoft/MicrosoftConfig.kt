package io.github.ghostedlol.ultilauncher.data.microsoft

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Base64

/** Pure helpers that build MSAL's configuration. */
object MicrosoftConfig {

    const val SCOPE_USER = "User.Read"
    const val SCOPE_MAIL = "Mail.Read"
    const val SCOPE_CALENDAR = "Calendars.Read"
    val SCOPES = listOf(SCOPE_USER, SCOPE_MAIL, SCOPE_CALENDAR)

    /** The signature hash Azure and MSAL use: Base64 of the SHA-1 of the signing certificate. */
    fun signatureHash(certificate: ByteArray): String =
        Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest(certificate))

    /** `msauth://<package>/<url-encoded hash>`, exactly as the Azure portal shows it. */
    fun redirectUri(packageName: String, signatureHash: String): String =
        "msauth://$packageName/${URLEncoder.encode(signatureHash, "UTF-8")}"

    /**
     * MSAL's single-account JSON config. Authority "common" accepts work/school and personal
     * accounts. The system browser (Custom Tabs) is used; no broker app is required.
     */
    fun json(clientId: String, redirectUri: String): String = JSONObject()
        .put("client_id", clientId)
        .put("redirect_uri", redirectUri)
        .put("account_mode", "SINGLE")
        .put("broker_redirect_uri_registered", false)
        .put("authorization_user_agent", "BROWSER")
        .put(
            "authorities",
            JSONArray().put(
                JSONObject()
                    .put("type", "AAD")
                    .put("audience", JSONObject().put("type", "AzureADandPersonalMicrosoftAccount")),
            ),
        )
        .toString()
}
