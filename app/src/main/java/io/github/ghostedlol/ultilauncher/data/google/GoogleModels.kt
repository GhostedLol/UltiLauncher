package io.github.ghostedlol.ultilauncher.data.google

import androidx.compose.runtime.Immutable

data class GoogleAccount(val email: String, val name: String?)

enum class GoogleStatus {
    /** No Web client ID was built in (see docs/setup.md). */
    NotConfigured,
    SignedOut,

    /** Signed in, but the Gmail/Drive permission hasn't been granted yet. */
    NeedsAuthorization,
    Loading,
    Ready,

    /** Signed in and authorised, but the last refresh failed (offline, API not enabled...). */
    Error,
}

/** What the Google tile, full view and options read. The default is an honest "not configured". */
@Immutable
data class GoogleState(
    val status: GoogleStatus = GoogleStatus.NotConfigured,
    val account: GoogleAccount? = null,
    val mail: MailSummary? = null,
    val files: List<DriveFile> = emptyList(),
    val error: String? = null,
)

val GOOGLE_SCOPES = listOf(
    // Narrowest Gmail scope that gives the unread count (labels.get) and the newest sender
    // (messages.list by label + messages.get format=metadata). It cannot read message bodies.
    "https://www.googleapis.com/auth/gmail.metadata",
    "https://www.googleapis.com/auth/drive.metadata.readonly",
)
