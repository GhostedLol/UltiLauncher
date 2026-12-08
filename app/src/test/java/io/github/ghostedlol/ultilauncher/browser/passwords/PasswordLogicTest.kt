package io.github.ghostedlol.ultilauncher.browser.passwords

import android.text.InputType
import io.github.ghostedlol.ultilauncher.browser.passwords.autofill.FieldClassifier
import io.github.ghostedlol.ultilauncher.browser.passwords.autofill.FieldRole
import io.github.ghostedlol.ultilauncher.browser.passwords.autofill.FieldSignals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvTest {
    @Test fun plainRows() {
        assertEquals(listOf(listOf("a", "b"), listOf("c", "d")), Csv.parse("a,b\nc,d\n"))
    }

    @Test fun crlfAndNoTrailingNewline() {
        assertEquals(listOf(listOf("a", "b"), listOf("c", "d")), Csv.parse("a,b\r\nc,d"))
    }

    @Test fun quotedCommasNewlinesAndQuotes() {
        val rows = Csv.parse("n,p\n\"a,b\",\"line1\nline2\"\n\"say \"\"hi\"\"\",x\n")
        assertEquals(listOf("a,b", "line1\nline2"), rows[1])
        assertEquals(listOf("say \"hi\"", "x"), rows[2])
    }

    @Test fun bomAndBlankLinesAndEmptyFields() {
        val rows = Csv.parse("\uFEFFa,b,c\n\n,,\nx,,\"\"\n")
        assertEquals(listOf("a", "b", "c"), rows[0])
        assertEquals(listOf("", "", ""), rows[1])
        assertEquals(listOf("x", "", ""), rows[2])
        assertEquals(3, rows.size)
    }

    @Test fun writeRoundTrips() {
        val rows = listOf(listOf("a,b", "q\"t", "multi\nline", " pad "), listOf("", "x", "y", "z"))
        assertEquals(rows, Csv.parse(Csv.write(rows)))
    }
}

class ChromeCsvTest {
    @Test fun parsesChromeExport() {
        val csv = "name,url,username,password,note\n" +
            "example.com,https://example.com/login,me@x.com,\"p,w\"\"d\",\"my\nnote\"\n" +
            "app,android://abcd@com.example.app/,bob,secret,\n"
        val p = ChromeCsv.parse(csv, now = 5)
        assertEquals(2, p.entries.size)
        assertEquals("p,w\"d", p.entries[0].password)
        assertEquals("my\nnote", p.entries[0].note)
        assertEquals("androidapp://com.example.app", p.entries[1].url)
    }

    @Test fun missingNoteColumnAndBom() {
        val p = ChromeCsv.parse("\uFEFFname,url,username,password\nA,https://a.com,u,p\n")
        assertEquals(1, p.entries.size)
        assertEquals("", p.entries[0].note)
    }

    @Test fun skipsRowsWithoutPasswordOrUrl() {
        val p = ChromeCsv.parse("name,url,username,password,note\nA,https://a.com,u,,\nB,,u,p,\nC,https://c.com,u,p,\n")
        assertEquals(1, p.entries.size)
        assertEquals(2, p.skippedRows)
    }

    @Test fun unknownHeaderGivesNothing() {
        assertTrue(ChromeCsv.parse("foo,bar\n1,2\n").entries.isEmpty())
    }

    @Test fun exportRoundTrip() {
        val e = listOf(VaultEntry(name = "A", url = "https://a.com", username = "u,1", password = "p\"w", note = "n\nm"))
        val back = ChromeCsv.parse(ChromeCsv.export(e)).entries
        assertEquals("u,1", back[0].username)
        assertEquals("p\"w", back[0].password)
        assertEquals("n\nm", back[0].note)
    }

    @Test fun mergeDedupesByOriginAndUsername() {
        val old = VaultEntry(url = "https://a.com/login", username = "u", password = "1")
        val same = VaultEntry(url = "https://A.com/other", username = "u", password = "1")
        val changed = VaultEntry(url = "https://a.com", username = "u", password = "2")
        val other = VaultEntry(url = "https://a.com", username = "v", password = "1")
        val r1 = VaultMerge.merge(listOf(old), listOf(same, other))
        assertEquals(1, r1.added)
        assertEquals(1, r1.duplicates)
        assertEquals(2, r1.entries.size)
        val r2 = VaultMerge.merge(listOf(old), listOf(changed))
        assertEquals(1, r2.updated)
        assertEquals("2", r2.entries.single().password)
        assertEquals(old.id, r2.entries.single().id)
    }

    @Test fun toStringHidesSecrets() {
        assertFalse("hunter2" in VaultEntry(url = "https://a.com", username = "bob", password = "hunter2").toString())
    }

    @Test fun codecRoundTrip() {
        val e = listOf(VaultEntry(name = "n", url = "https://a.com", username = "u", password = "p \"", note = "x", createdAt = 1, updatedAt = 2))
        assertEquals(e, VaultCodec.decode(VaultCodec.encode(e)))
    }
}

class OriginMatcherTest {
    private fun m(entry: String, page: String) = OriginMatcher.match(entry, page)

    @Test fun exactHost() = assertEquals(OriginMatcher.Level.Exact, m("https://example.com/login", "https://example.com/a"))

    @Test fun registrableDomainFallback() {
        assertEquals(OriginMatcher.Level.Domain, m("https://example.com", "https://login.example.com/x"))
        assertEquals(OriginMatcher.Level.Domain, m("https://www.example.co.uk", "https://accounts.example.co.uk"))
    }

    @Test fun neverCrossSite() {
        assertEquals(OriginMatcher.Level.None, m("https://example.com", "https://example.com.evil.com"))
        assertEquals(OriginMatcher.Level.None, m("https://example.com", "https://notexample.com"))
        assertEquals(OriginMatcher.Level.None, m("https://a.co.uk", "https://b.co.uk"))
        assertEquals(OriginMatcher.Level.None, m("https://alice.github.io", "https://bob.github.io"))
        assertEquals(OriginMatcher.Level.None, m("https://x.com", "https://y.com"))
    }

    @Test fun noDowngradeToHttp() {
        assertEquals(OriginMatcher.Level.None, m("https://example.com", "http://example.com"))
        assertEquals(OriginMatcher.Level.Exact, m("http://example.com", "https://example.com"))
    }

    @Test fun ipsAndLocalhostExactOnly() {
        assertEquals(OriginMatcher.Level.Exact, m("http://192.168.1.1", "http://192.168.1.1/x"))
        assertEquals(OriginMatcher.Level.None, m("http://192.168.1.1", "http://10.168.1.1"))
        assertEquals(OriginMatcher.Level.None, m("http://localhost", "http://sub.localhost"))
    }

    @Test fun appOrigins() {
        assertTrue(OriginMatcher.matches("androidapp://com.a", "androidapp://com.a"))
        assertFalse(OriginMatcher.matches("androidapp://com.a", "https://a.com"))
    }

    @Test fun originNormalises() {
        assertEquals("https://example.com", OriginMatcher.origin("HTTPS://Example.com:443/x?y"))
        assertEquals("https://example.com:8443", OriginMatcher.origin("https://example.com:8443/"))
        assertEquals("https://example.com", OriginMatcher.origin("example.com/path"))
        assertNull(OriginMatcher.origin(""))
    }

    @Test fun rankPutsExactFirst() {
        val a = VaultEntry(url = "https://example.com", username = "dom", password = "x")
        val b = VaultEntry(url = "https://login.example.com", username = "exact", password = "x")
        val c = VaultEntry(url = "https://other.com", username = "no", password = "x")
        assertEquals(listOf("exact", "dom"), OriginMatcher.rank(listOf(a, b, c), "https://login.example.com/").map { it.username })
    }
}

class FillScriptTest {
    @Test fun escapesQuotesBackslashesAndBreakouts() {
        val lit = FillScript.literal("a\"b\\c\n</script> ")
        assertEquals("\"a\\\"b\\\\c\\n\\u003c/script\\u003e\\u2028\"", lit)
    }

    @Test fun scriptEmbedsOnlyLiterals() {
        val js = FillScript.build("u\"; alert(1); //", "p'w")
        assertTrue(js.endsWith("(\"u\\\"; alert(1); //\",\"p'w\");"))
        assertFalse(js.contains("\n"))
    }
}

class FieldClassifierTest {
    @Test fun hints() {
        assertEquals(FieldRole.Password, FieldClassifier.classify(FieldSignals(autofillHints = listOf("password"))))
        assertEquals(FieldRole.Username, FieldClassifier.classify(FieldSignals(autofillHints = listOf("emailAddress"))))
    }

    @Test fun htmlAndInputType() {
        assertEquals(FieldRole.Password, FieldClassifier.classify(FieldSignals(htmlType = "password")))
        assertEquals(FieldRole.Username, FieldClassifier.classify(FieldSignals(htmlAutocomplete = "username")))
        val pw = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        assertEquals(FieldRole.Password, FieldClassifier.classify(FieldSignals(inputType = pw)))
        val em = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        assertEquals(FieldRole.Username, FieldClassifier.classify(FieldSignals(inputType = em)))
        assertEquals(FieldRole.UsernameWeak, FieldClassifier.classify(FieldSignals(idEntry = "login_name")))
        assertEquals(FieldRole.Other, FieldClassifier.classify(FieldSignals(idEntry = "search_box")))
    }

    @Test fun pickNearestUsernameBeforePassword() {
        val roles = listOf(FieldRole.Username, FieldRole.UsernameWeak, FieldRole.Password, FieldRole.Username)
        assertEquals(FieldClassifier.Pick(0, 2), FieldClassifier.pick(roles))
        assertEquals(FieldClassifier.Pick(null, null), FieldClassifier.pick(listOf(FieldRole.UsernameWeak)))
        assertEquals(FieldClassifier.Pick(1, null), FieldClassifier.pick(listOf(FieldRole.UsernameWeak, FieldRole.Username)))
        assertEquals(FieldClassifier.Pick(1, 2), FieldClassifier.pick(listOf(FieldRole.UsernameWeak, FieldRole.UsernameWeak, FieldRole.Password)))
    }
}
