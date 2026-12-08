package io.github.ghostedlol.ultilauncher.data

import io.github.ghostedlol.ultilauncher.data.apps.AppCategory
import io.github.ghostedlol.ultilauncher.data.apps.AppClassifier
import org.junit.Assert.assertEquals
import org.junit.Test

class ClassifierTest {

    private fun classify(pkg: String, label: String, declared: Int = -1) = AppClassifier.classify(pkg, label, declared)

    @Test
    fun `design apps`() {
        assertEquals(AppCategory.Design, classify("bbl.intl.bambulab.com", "Bambu Handy"))
        assertEquals(AppCategory.Design, classify("com.onshape.app", "Onshape"))
    }

    @Test
    fun `brands win over generic words`() {
        assertEquals(AppCategory.Communication, classify("com.google.android.gm", "Gmail"))
        assertEquals(AppCategory.Google, classify("com.google.android.apps.maps", "Maps"))
        assertEquals(AppCategory.Microsoft, classify("com.microsoft.office.word", "Word"))
        assertEquals(AppCategory.Video, classify("com.crunchyroll.crunchyroid", "Crunchyroll"))
    }

    @Test
    fun `banks and money`() {
        assertEquals(AppCategory.Money, classify("com.paypal.android.p2pmobile", "PayPal"))
        assertEquals(AppCategory.Money, classify("com.example.bank", "My Bank"))
    }

    @Test
    fun `declared category is the fallback`() {
        assertEquals(AppCategory.Games, classify("com.example.puzzle", "Blocks", declared = 0))
        assertEquals(AppCategory.Other, classify("com.example.thing", "Thing"))
        assertEquals(AppCategory.Tools, classify("com.android.settings", "Settings"))
    }
}
