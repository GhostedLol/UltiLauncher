package io.github.ghostedlol.ultilauncher.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {
    @Test fun blackOnWhiteIs21() {
        assertEquals(21.0, Contrast.ratio(Color.Black, Color.White), 0.01)
    }

    @Test fun sameColourIs1() {
        assertEquals(1.0, Contrast.ratio(Color.Red, Color.Red), 0.0001)
    }

    @Test fun textPairsMeetAaInEveryTheme() {
        val failures = mutableListOf<String>()
        for (theme in LauncherThemeChoice.entries) {
            val p = theme.palette
            val surfaces = mapOf(
                "background" to p.background, "tile" to p.tile, "input" to p.input,
                "searchPill" to p.searchPill, "iconTile" to p.iconTile,
            )
            val text = mapOf(
                "text" to p.text, "textMuted" to p.textMuted, "placeholder" to p.placeholder, "accent" to p.accent,
            )
            for ((sn, s) in surfaces) for ((tn, t) in text) {
                val r = Contrast.ratio(t, s)
                if (r < Contrast.AA_NORMAL) failures += "${theme.name}: $tn on $sn = %.2f".format(r)
            }
            for ((sn, s) in surfaces) for ((tn, t) in mapOf("iconMuted" to p.iconMuted, "iconLight" to p.iconLight)) {
                val r = Contrast.ratio(t, s)
                if (r < Contrast.AA_LARGE_OR_ICON) failures += "${theme.name}: $tn on $sn = %.2f".format(r)
            }
            val r = Contrast.ratio(p.onAccent, p.accent)
            if (r < Contrast.AA_NORMAL) failures += "${theme.name}: onAccent on accent = %.2f".format(r)
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun statusAndIconHuesReadOnTiles() {
        val hues = listOf(
            LauncherColors.Online, LauncherColors.Down, LauncherColors.IconBlue, LauncherColors.IconGreen,
            LauncherColors.IconOrange, LauncherColors.IconPurple, LauncherColors.IconPink,
            LauncherColors.IconYellow, LauncherColors.IconTeal, LauncherColors.IconLightStatic,
        )
        for (theme in LauncherThemeChoice.entries) for (h in hues) {
            assertTrue("${theme.name} $h", Contrast.ratio(h, theme.palette.tile) >= Contrast.AA_NORMAL)
        }
    }
}
