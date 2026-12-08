package io.github.ghostedlol.ultilauncher.browser.passwords.autofill

import android.app.assist.AssistStructure
import android.view.View
import android.view.autofill.AutofillId

/** Login fields found in an [AssistStructure], plus where they live. */
class ParsedLogin(
    val usernameId: AutofillId?,
    val passwordId: AutofillId?,
    /** Typed values, only set on save requests. */
    val username: String?,
    val password: String?,
    /** `https://domain` for web content, `androidapp://package` for native apps. */
    val originUrl: String,
    val isWeb: Boolean,
) {
    val ids: List<AutofillId> get() = listOfNotNull(usernameId, passwordId)
}

object StructureParser {
    private class Field(val id: AutofillId, val role: FieldRole, val text: String?)

    fun parse(structure: AssistStructure, ownPackage: String): ParsedLogin? {
        val fields = ArrayList<Field>()
        var webDomain: String? = null
        var webScheme: String? = null

        for (w in 0 until structure.windowNodeCount) {
            val window = structure.getWindowNodeAt(w)
            walk(window.rootViewNode, fields) { d, s ->
                if (webDomain == null && !d.isNullOrBlank()) {
                    webDomain = d
                    webScheme = s
                }
            }
        }
        val component = structure.activityComponent?.packageName ?: return null
        if (webDomain == null && component == ownPackage) return null // never fill our own screens

        val pick = FieldClassifier.pick(fields.map { it.role })
        if (pick.username == null && pick.password == null) return null
        val domain = webDomain
        val origin = if (domain != null) "${webScheme ?: "https"}://$domain" else "androidapp://$component"
        return ParsedLogin(
            usernameId = pick.username?.let { fields[it].id },
            passwordId = pick.password?.let { fields[it].id },
            username = pick.username?.let { fields[it].text },
            password = pick.password?.let { fields[it].text },
            originUrl = origin,
            isWeb = domain != null,
        )
    }

    private fun walk(node: AssistStructure.ViewNode, out: MutableList<Field>, onWeb: (String?, String?) -> Unit) {
        onWeb(node.webDomain, node.webScheme)
        val id = node.autofillId
        if (id != null && node.autofillType == View.AUTOFILL_TYPE_TEXT && node.visibility == View.VISIBLE) {
            val html = node.htmlInfo
            val attrs = html?.attributes?.associate { it.first.lowercase() to it.second }.orEmpty()
            val role = FieldClassifier.classify(
                FieldSignals(
                    autofillHints = node.autofillHints?.toList().orEmpty(),
                    inputType = node.inputType,
                    htmlType = attrs["type"],
                    htmlAutocomplete = attrs["autocomplete"],
                    htmlName = attrs["name"] ?: attrs["id"],
                    idEntry = node.idEntry,
                    hint = node.hint,
                ),
            )
            if (role != FieldRole.Other) {
                out.add(Field(id, role, node.autofillValue?.takeIf { it.isText }?.textValue?.toString()))
            }
        }
        for (i in 0 until node.childCount) walk(node.getChildAt(i), out, onWeb)
    }
}
