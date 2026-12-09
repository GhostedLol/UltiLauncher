package io.github.ghostedlol.ultilauncher.claude.summary

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeClient
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeEffort
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeEvent
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeException
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeRequest
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeSettings
import io.github.ghostedlol.ultilauncher.data.claude.WireBlock
import io.github.ghostedlol.ultilauncher.data.claude.WireMessage
import io.github.ghostedlol.ultilauncher.data.secrets.SecretKeys
import io.github.ghostedlol.ultilauncher.data.secrets.SecretStore
import io.github.ghostedlol.ultilauncher.di.ApplicationScope
import io.github.ghostedlol.ultilauncher.notifications.NotificationRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** What the summary card shows. */
sealed interface SummaryState {
    /** Ready; [count] notifications would be summarised (0 means nothing to do). */
    data class Idle(val count: Int) : SummaryState
    data object NeedsKey : SummaryState
    data object NeedsAccess : SummaryState

    /** First use: the user must agree that notification text goes to Anthropic. */
    data object NeedsConsent : SummaryState
    data object Loading : SummaryState
    data class Streaming(val text: String) : SummaryState
    data class Done(val text: String) : SummaryState
    data class Error(val message: String) : SummaryState
}

/**
 * Summarises current notifications with the Claude API, only when [summarise] is called.
 * Notification text leaves the phone only after the one-time opt-in ([acceptConsent]).
 */
@Singleton
class NotificationSummarizer @Inject constructor(
    private val client: ClaudeClient,
    private val repository: NotificationRepository,
    secrets: SecretStore,
    private val settings: ClaudeSettings,
    private val dataStore: DataStore<Preferences>,
    @ApplicationContext private val context: Context,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val run = MutableStateFlow<SummaryState?>(null)
    private var job: Job? = null

    private val hasKey = secrets.keys.map { SecretKeys.ANTHROPIC_API_KEY in it }

    val state: StateFlow<SummaryState> =
        combine(run, hasKey, repository.connected, repository.notifications) { r, key, access, items ->
            when {
                r is SummaryState.Loading || r is SummaryState.Streaming -> r
                !access -> SummaryState.NeedsAccess
                !key -> SummaryState.NeedsKey
                r != null -> r
                else -> SummaryState.Idle(items.size)
            }
        }.stateIn(scope, SharingStarted.Eagerly, SummaryState.Idle(0))

    /** Asks for consent first if it was never given, then summarises. */
    fun summarise() {
        if (job?.isActive == true) return
        job = scope.launch {
            if (dataStore.data.first()[CONSENT] != true) {
                run.value = SummaryState.NeedsConsent
                return@launch
            }
            execute()
        }
    }

    fun acceptConsent() {
        job = scope.launch {
            dataStore.edit { it[CONSENT] = true }
            execute()
        }
    }

    /** Clears a finished summary or error and returns to idle. */
    fun reset() {
        job?.cancel()
        run.value = null
    }

    private suspend fun execute() {
        val items = repository.notifications.value
        if (items.isEmpty()) {
            run.value = null
            return
        }
        run.value = SummaryState.Loading
        val prompt = SummaryPromptBuilder.build(items, System.currentTimeMillis(), ::appLabel)
        val request = ClaudeRequest(
            model = settings.model.first(),
            effort = ClaudeEffort.Low,
            system = prompt.system,
            messages = listOf(WireMessage("user", listOf(WireBlock.Text(prompt.user)))),
            maxTokens = 1024,
        )
        val text = StringBuilder()
        try {
            client.stream(request).collect { event ->
                if (event is ClaudeEvent.TextDelta) {
                    text.append(event.text)
                    run.value = SummaryState.Streaming(text.toString())
                }
            }
            run.value = if (text.isBlank()) SummaryState.Error("Claude returned no summary.") else SummaryState.Done(text.toString().trim())
        } catch (e: CancellationException) {
            throw e
        } catch (e: ClaudeException) {
            run.value = SummaryState.Error(e.userMessage)
        }
    }

    private fun appLabel(pkg: String): String = runCatching {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    private companion object {
        val CONSENT = booleanPreferencesKey("claude_notification_summary_consent")
    }
}
