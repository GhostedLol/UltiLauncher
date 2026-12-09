package io.github.ghostedlol.ultilauncher.data

import io.github.ghostedlol.ultilauncher.data.search.Calculator
import io.github.ghostedlol.ultilauncher.data.search.SearchResults
import io.github.ghostedlol.ultilauncher.data.search.SystemShortcut
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculatorTest {
    @Test fun basicArithmetic() {
        assertEquals("84", Calculator.evaluate("12*(3+4)"))
        assertEquals("1024", Calculator.evaluate("2^10"))
        assertEquals("-1.75", Calculator.evaluate("-3.5/2"))
        assertEquals("7", Calculator.evaluate("1 + 2 * 3"))
        assertEquals("20", Calculator.evaluate("(1+1)×10"))
        assertEquals("2.5", Calculator.evaluate("5 ÷ 2"))
        assertEquals("1000", Calculator.evaluate("1,000 * 1"))
    }

    @Test fun percentages() {
        assertEquals("12", Calculator.evaluate("15% of 80"))
        assertEquals("230", Calculator.evaluate("200 + 15%"))
        assertEquals("170", Calculator.evaluate("200 - 15%"))
        assertEquals("12", Calculator.evaluate("15%*80"))
    }

    @Test fun notMaths() {
        assertNull(Calculator.evaluate("spotify"))
        assertNull(Calculator.evaluate("42"))
        assertNull(Calculator.evaluate("-3"))
        assertNull(Calculator.evaluate("1/0"))
        assertNull(Calculator.evaluate("2+"))
        assertNull(Calculator.evaluate("box 2+2"))
        assertNull(Calculator.evaluate(""))
    }

    @Test fun formatting() {
        assertEquals("0.333333333333", Calculator.evaluate("1/3"))
        assertEquals("0.3", Calculator.evaluate("0.1+0.2"))
    }

    @Test fun settingsShortcuts() {
        assertEquals(SystemShortcut.Wifi, SystemShortcut.match("wifi").first())
        assertEquals(SystemShortcut.Battery, SystemShortcut.match("batt").first())
        assertTrue(SystemShortcut.match("bl").isEmpty())
        assertTrue(SystemShortcut.match("spotify").isEmpty())
    }

    @Test fun searchResultsCarryAnswerAndSettings() {
        val sum = SearchResults.build("6*7", emptyList(), emptyList())
        assertEquals("42", sum.answer)
        assertFalse(sum.showPlayStore)
        val wifi = SearchResults.build("wifi", emptyList(), emptyList())
        assertEquals(SystemShortcut.Wifi, wifi.settings.first())
        assertNull(wifi.answer)
    }
}
