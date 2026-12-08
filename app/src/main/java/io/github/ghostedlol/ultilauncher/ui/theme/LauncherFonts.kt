package io.github.ghostedlol.ultilauncher.ui.theme

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Inter (UI) and Source Serif 4 (display) as downloadable Google Fonts.
 *
 * The provider's certificate is read from the installed, system-preinstalled Google Play
 * services package instead of being hard-coded. If the provider is missing or isn't a
 * system app, the system sans/serif fonts are used.
 */
@Singleton
class LauncherFonts @Inject constructor(@ApplicationContext context: Context) {

    private val provider: GoogleFont.Provider? = runCatching { verifiedProvider(context) }.getOrNull()

    val sans: FontFamily = provider?.let { p ->
        val inter = GoogleFont("Inter")
        FontFamily(
            Font(inter, p, FontWeight.Normal),
            Font(inter, p, FontWeight.Medium),
            Font(inter, p, FontWeight.SemiBold),
        )
    } ?: FontFamily.SansSerif

    val serif: FontFamily = provider?.let { p ->
        val sourceSerif = GoogleFont("Source Serif 4")
        FontFamily(
            Font(sourceSerif, p, FontWeight.Normal),
            Font(sourceSerif, p, FontWeight.Medium),
        )
    } ?: FontFamily.Serif

    private companion object {
        const val AUTHORITY = "com.google.android.gms.fonts"
        const val PACKAGE = "com.google.android.gms"

        // The Int-flag overloads are deprecated on API 33+ but are the only ones on 31-32.
        @Suppress("DEPRECATION")
        fun verifiedProvider(context: Context): GoogleFont.Provider? {
            val pm = context.packageManager
            val info = pm.resolveContentProvider(AUTHORITY, 0) ?: return null
            if (info.packageName != PACKAGE) return null
            if (info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM == 0) return null

            val signing = pm.getPackageInfo(PACKAGE, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo
                ?: return null

            // Current signers as one set, plus each historical cert on its own,
            // so the match works whichever form the font loader compares against.
            val current = signing.apkContentsSigners.map { it.toByteArray() }
            val history = if (signing.hasMultipleSigners()) {
                emptyList()
            } else {
                signing.signingCertificateHistory.map { listOf(it.toByteArray()) }
            }
            val certificates = (listOf(current) + history).filter { it.isNotEmpty() }
            if (certificates.isEmpty()) return null
            return GoogleFont.Provider(AUTHORITY, PACKAGE, certificates)
        }
    }
}
