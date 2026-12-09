package io.github.ghostedlol.ultilauncher.system

/** Package names of the apps the tiles hand off to. */
object Packages {
    const val CLAUDE = "com.anthropic.claude"
    const val GOOGLE = "com.google.android.googlequicksearchbox"
    const val GMAIL = "com.google.android.gm"
    const val CALENDAR = "com.google.android.calendar"
    const val DRIVE = "com.google.android.apps.docs"
    const val AUTHENTICATOR = "com.google.android.apps.authenticator2"
    const val PLAY_STORE = "com.android.vending"
    const val OUTLOOK = "com.microsoft.office.outlook"
    const val TEAMS = "com.microsoft.teams"
    const val WORD = "com.microsoft.office.word"
    const val EXCEL = "com.microsoft.office.excel"
    const val ONEDRIVE = "com.microsoft.skydrive"
    const val YOUTUBE = "com.google.android.youtube"

    /** YouTube patched with ReVanced Manager (non-root installs are renamed to this package). Preferred over [YOUTUBE]. */
    const val YOUTUBE_REVANCED = "app.revanced.android.youtube"
    const val NETFLIX = "com.netflix.mediaclient"
    const val PRIME_VIDEO = "com.amazon.avod.thirdpartyclient"
    const val CRUNCHYROLL = "com.crunchyroll.crunchyroid"
}
