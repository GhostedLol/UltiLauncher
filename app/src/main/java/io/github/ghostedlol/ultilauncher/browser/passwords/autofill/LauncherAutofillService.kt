package io.github.ghostedlol.ultilauncher.browser.passwords.autofill

import android.app.PendingIntent
import android.content.Intent
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveInfo
import android.service.autofill.SaveRequest
import android.widget.RemoteViews
import dagger.hilt.android.AndroidEntryPoint
import io.github.ghostedlol.ultilauncher.browser.passwords.PasswordVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject

/**
 * Fills saved logins in other apps and in the launcher's browser. The service itself never sees a
 * password: it only checks the non-secret origin index, then offers a single "Unlock" suggestion
 * whose authentication activity ([AutofillAuthActivity]) asks for biometrics and returns the datasets.
 */
@AndroidEntryPoint
@Suppress("DEPRECATION") // RemoteViews presentations are the only option below API 33 and still work above.
class LauncherAutofillService : AutofillService() {

    @Inject lateinit var vault: PasswordVault

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onFillRequest(request: FillRequest, cancellationSignal: CancellationSignal, callback: FillCallback) {
        val structure = request.fillContexts.lastOrNull()?.structure
        val login = structure?.let { StructureParser.parse(it, packageName) }
        if (login == null || login.ids.isEmpty()) {
            callback.onSuccess(null)
            return
        }
        val job: Job = scope.launch {
            val response = FillResponse.Builder()
            var useful = false
            if (vault.hasMatch(login.originUrl)) {
                val sender = PendingIntent.getActivity(
                    this@LauncherAutofillService,
                    nextCode(),
                    Intent(this@LauncherAutofillService, AutofillAuthActivity::class.java)
                        .setAction(AutofillAuthActivity.ACTION_FILL)
                        .putExtra(AutofillAuthActivity.EXTRA_ORIGIN, login.originUrl)
                        .putExtra(AutofillAuthActivity.EXTRA_USERNAME_ID, login.usernameId)
                        .putExtra(AutofillAuthActivity.EXTRA_PASSWORD_ID, login.passwordId),
                    PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_MUTABLE,
                ).intentSender
                response.setAuthentication(login.ids.toTypedArray(), sender, presentation("Unlock UltiLauncher passwords"))
                useful = true
            }
            if (login.passwordId != null) {
                val required = arrayOf(login.passwordId)
                val optional = login.usernameId?.let { arrayOf(it) }
                val info = SaveInfo.Builder(
                    SaveInfo.SAVE_DATA_TYPE_PASSWORD or SaveInfo.SAVE_DATA_TYPE_USERNAME,
                    required,
                ).setFlags(SaveInfo.FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE)
                if (optional != null) info.setOptionalIds(optional)
                response.setSaveInfo(info.build())
                useful = true
            }
            callback.onSuccess(if (useful) response.build() else null)
        }
        cancellationSignal.setOnCancelListener { job.cancel() }
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        val structure = request.fillContexts.lastOrNull()?.structure
        val login = structure?.let { StructureParser.parse(it, packageName) }
        val password = login?.password
        if (login == null || password.isNullOrEmpty()) {
            callback.onSuccess()
            return
        }
        val sender = PendingIntent.getActivity(
            this,
            nextCode(),
            Intent(this, AutofillAuthActivity::class.java)
                .setAction(AutofillAuthActivity.ACTION_SAVE)
                .putExtra(AutofillAuthActivity.EXTRA_ORIGIN, login.originUrl)
                .putExtra(AutofillAuthActivity.EXTRA_USERNAME, login.username.orEmpty())
                .putExtra(AutofillAuthActivity.EXTRA_PASSWORD, password),
            PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ).intentSender
        callback.onSuccess(sender)
    }

    private fun presentation(text: String) =
        RemoteViews(packageName, android.R.layout.simple_list_item_1).apply { setTextViewText(android.R.id.text1, text) }

    private companion object {
        val codes = AtomicInteger(1)
        fun nextCode() = codes.getAndIncrement()
    }
}
