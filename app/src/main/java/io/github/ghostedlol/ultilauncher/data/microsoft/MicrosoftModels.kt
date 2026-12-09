package io.github.ghostedlol.ultilauncher.data.microsoft

import androidx.compose.runtime.Immutable
import java.time.Instant

/** An online (Teams) meeting from the user's calendar. */
@Immutable
data class Meeting(
    val subject: String,
    val start: Instant,
    val end: Instant,
    /** Opening this in Android hands the meeting to the Teams app (or the browser). */
    val joinUrl: String,
)

/** What the Microsoft tile shows. Never contains made-up values: unknown is null. */
sealed interface MicrosoftState {
    /** No Azure client ID was built in. See docs/setup.md. */
    data object NotConfigured : MicrosoftState

    data object SignedOut : MicrosoftState

    /** Signed in, first load in flight. */
    data class Loading(val account: String) : MicrosoftState

    /** Signed in. [unread] or [meeting] is null when that part couldn't be loaded or there is none. */
    data class Ready(
        val account: String,
        val unread: Int?,
        val meeting: Meeting?,
        val failed: Boolean = false,
    ) : MicrosoftState
}

/** Values the user needs to register this build in the Azure portal. */
data class MicrosoftSetupInfo(
    val packageName: String,
    val signatureHash: String?,
    val redirectUri: String?,
    val clientIdPresent: Boolean,
)
