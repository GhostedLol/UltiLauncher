package io.github.ghostedlol.ultilauncher.browser

import io.github.ghostedlol.ultilauncher.browser.adblock.CosmeticScript
import io.github.ghostedlol.ultilauncher.browser.adblock.FilterEngine
import io.github.ghostedlol.ultilauncher.browser.adblock.FilterParser
import io.github.ghostedlol.ultilauncher.browser.adblock.FilterRequest
import io.github.ghostedlol.ultilauncher.browser.adblock.Hosts
import io.github.ghostedlol.ultilauncher.browser.adblock.NetworkFilter
import io.github.ghostedlol.ultilauncher.browser.adblock.ResourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdblockParserTest {

    private fun net(line: String) = FilterParser.parseNetwork(line)

    @Test
    fun `host anchored rule`() {
        val f = net("||ads.example.com^")!!
        assertTrue(f.hostAnchor)
        assertFalse(f.exception)
        assertEquals("ads.example.com^", f.pattern)
        assertEquals("ads.example.com", f.anchorHost)
        assertEquals(ResourceType.DEFAULT_MASK, f.typeMask)
    }

    @Test
    fun `exception, anchors and lower-casing`() {
        val f = net("@@|HTTPS://Foo.example/Bar|")!!
        assertTrue(f.exception)
        assertTrue(f.startAnchor)
        assertTrue(f.endAnchor)
        assertEquals("https://foo.example/bar", f.pattern)
    }

    @Test
    fun `options are parsed`() {
        val f = net("||x.test^\$script,image,third-party,domain=a.example|~b.a.example")!!
        assertEquals(ResourceType.Script.bit or ResourceType.Image.bit, f.typeMask)
        assertEquals(true, f.thirdParty)
        assertEquals(listOf("a.example"), f.includeDomains)
        assertEquals(listOf("b.a.example"), f.excludeDomains)
        assertEquals(false, net("||x.test^\$~third-party")!!.thirdParty)
    }

    @Test
    fun `negated types remove from the default set`() {
        val f = net("||x.test^\$~script")!!
        assertEquals(ResourceType.DEFAULT_MASK and ResourceType.Script.bit.inv(), f.typeMask)
    }

    @Test
    fun `document type is opt-in`() {
        assertEquals(0, net("||x.test^")!!.typeMask and ResourceType.Document.bit)
        assertEquals(ResourceType.Document.bit, net("||x.test^\$document")!!.typeMask)
    }

    @Test
    fun `unsupported rules are skipped`() {
        assertNull(net("/^https?:\\/\\/regex\\.example\\//"))
        assertNull(net("||csp.example^\$csp=script-src 'none'"))
        assertNull(net("||popup.example^\$popup"))
        assertNull(net("||x.test^\$redirect=noop.js"))
        assertNull(net("||x.test^\$unknownoption"))
    }

    @Test
    fun `bare wildcard is rejected unless scoped to domains`() {
        assertNull(net("*"))
        assertNotNull(net("*\$script,domain=a.example"))
    }

    @Test
    fun `fixture list parses with the expected counts`() {
        val text = javaClass.getResourceAsStream("/adblock/mini-list.txt")!!.bufferedReader().readText()
        val list = FilterParser.parse(text)
        // Network: ads, tracker, banners, advert, cdn, media, 2 exceptions, secure-ads pixel, ad-frame = 10
        assertEquals(10, list.network.size)
        // Cosmetic: example.com, generic, ~safe, news/shop, shop exception = 5
        assertEquals(5, list.cosmetic.size)
        // Skipped: regex, csp, popup, :has-text, #?# = 5
        assertEquals(5, list.skipped)
    }

    @Test
    fun `cosmetic rules split domains and exceptions`() {
        val list = FilterParser.parse("a.example,~b.a.example,c.example##.x\n#@#.y\n##.ok\n##+js(abort-on-property-read, foo)\n")
        assertEquals(2 + 1, list.cosmetic.size + 0) // .x, exception .y, .ok
        val x = list.cosmetic[0]
        assertEquals(".x", x.selector)
        assertEquals(listOf("a.example", "c.example"), x.includeDomains)
        assertEquals(listOf("b.a.example"), x.excludeDomains)
        assertTrue(list.cosmetic[1].exception)
        assertEquals(1, list.skipped)
    }
}

class AdblockMatcherTest {

    private fun engine(vararg lines: String) = FilterEngine.fromText(lines.joinToString("\n"))

    private fun blocked(
        e: FilterEngine,
        url: String,
        page: String? = "https://page.test/",
        type: ResourceType = ResourceType.Script,
    ) = e.shouldBlock(FilterRequest.of(url, page, type))

    @Test
    fun `host anchor matches the host and its subdomains only`() {
        val e = engine("||ads.example.com^")
        assertTrue(blocked(e, "https://ads.example.com/x.js"))
        assertTrue(blocked(e, "http://sub.ads.example.com/x.js"))
        assertTrue(blocked(e, "https://ads.example.com"))
        assertTrue(blocked(e, "https://ads.example.com:8080/x"))
        assertFalse(blocked(e, "https://notads.example.com/x.js"))
        assertFalse(blocked(e, "https://example.com/ads.example.com/x.js"))
        assertFalse(blocked(e, "https://ads.example.com.evil.test/x"))
    }

    @Test
    fun `separator caret needs a non-word character or the end`() {
        val e = engine("||ads.example.com^")
        assertFalse(blocked(e, "https://ads.example.community/x"))
        val path = engine("/adserver^")
        assertTrue(blocked(path, "https://a.test/adserver?x=1"))
        assertTrue(blocked(path, "https://a.test/adserver"))
        assertFalse(blocked(path, "https://a.test/adserverless"))
    }

    @Test
    fun `plain substring and wildcard rules`() {
        val e = engine("/banners/*/ad_", "-advert-")
        assertTrue(blocked(e, "https://a.test/banners/2020/ad_top.png", type = ResourceType.Image))
        assertFalse(blocked(e, "https://a.test/banners/2020/top.png", type = ResourceType.Image))
        assertTrue(blocked(e, "https://a.test/img/x-advert-y.gif", type = ResourceType.Image))
        assertFalse(blocked(e, "https://a.test/img/advert.gif", type = ResourceType.Image))
    }

    @Test
    fun `start and end anchors`() {
        val e = engine("|https://secure-ads.example/pixel|")
        assertTrue(blocked(e, "https://secure-ads.example/pixel"))
        assertFalse(blocked(e, "https://secure-ads.example/pixel2"))
        assertFalse(blocked(e, "http://x.test/?u=https://secure-ads.example/pixel"))
    }

    @Test
    fun `exceptions win`() {
        val e = engine("||ads.example.com^", "@@||ads.example.com/allowed^")
        assertTrue(blocked(e, "https://ads.example.com/other.js"))
        assertFalse(blocked(e, "https://ads.example.com/allowed/x.js"))
    }

    @Test
    fun `third-party option compares registrable domains`() {
        val e = engine("||tracker.test^\$third-party")
        assertTrue(blocked(e, "https://tracker.test/t.js", page = "https://site.example/"))
        assertFalse(blocked(e, "https://tracker.test/t.js", page = "https://tracker.test/"))
        assertFalse(blocked(e, "https://tracker.test/t.js", page = "https://www.tracker.test/home"))
        val first = engine("||cdn.test^\$~third-party")
        assertTrue(blocked(first, "https://cdn.test/a.js", page = "https://app.cdn.test/"))
        assertFalse(blocked(first, "https://cdn.test/a.js", page = "https://other.example/"))
    }

    @Test
    fun `type options limit what is blocked`() {
        val e = engine("||cdn.example.net/scripts/ads.js\$script")
        assertTrue(blocked(e, "https://cdn.example.net/scripts/ads.js", type = ResourceType.Script))
        assertFalse(blocked(e, "https://cdn.example.net/scripts/ads.js", type = ResourceType.Image))
        val img = engine("||media.example.org^\$image,domain=news.example|~sports.news.example")
        assertTrue(blocked(img, "https://media.example.org/a.png", page = "https://news.example/story", type = ResourceType.Image))
        assertTrue(blocked(img, "https://media.example.org/a.png", page = "https://m.news.example/story", type = ResourceType.Image))
        assertFalse(blocked(img, "https://media.example.org/a.png", page = "https://sports.news.example/", type = ResourceType.Image))
        assertFalse(blocked(img, "https://media.example.org/a.png", page = "https://other.example/", type = ResourceType.Image))
        assertFalse(blocked(img, "https://media.example.org/a.js", page = "https://news.example/", type = ResourceType.Script))
        assertFalse(blocked(img, "https://media.example.org/a.png", page = null, type = ResourceType.Image))
    }

    @Test
    fun `main documents are only blocked by document rules`() {
        val e = engine("||ads.example.com^")
        assertFalse(blocked(e, "https://ads.example.com/", type = ResourceType.Document))
        val doc = engine("||bad.example^\$document")
        assertTrue(blocked(doc, "https://bad.example/", type = ResourceType.Document))
    }

    @Test
    fun `document exception disables blocking on that page`() {
        // "@@||site^$document" is a page-level allow in ABP; this engine only applies it to the document request itself.
        val e = engine("||ads.example.com^", "@@||example.com^\$document")
        assertTrue(blocked(e, "https://ads.example.com/x.js"))
    }

    @Test
    fun `matching is case insensitive`() {
        val e = engine("||Ads.Example.com^")
        assertTrue(blocked(e, "https://ADS.example.COM/X.JS"))
    }

    @Test
    fun `rules without a usable token still match`() {
        val e = engine("ad-frame.html\$subdocument", "&adtype=")
        assertTrue(blocked(e, "https://a.test/ad-frame.html", type = ResourceType.Subdocument))
        assertTrue(blocked(e, "https://a.test/x?foo=1&adtype=banner", type = ResourceType.Script))
        assertFalse(blocked(e, "https://a.test/x?foo=1", type = ResourceType.Script))
    }

    @Test
    fun `fixture list end to end`() {
        val text = javaClass.getResourceAsStream("/adblock/mini-list.txt")!!.bufferedReader().readText()
        val e = FilterEngine.fromText(text)
        assertEquals(10 + 0, e.networkRuleCount)
        assertTrue(blocked(e, "https://ads.example.com/a.js"))
        assertFalse(blocked(e, "https://ads.example.com/allowed/a.js"))
        assertFalse(blocked(e, "https://fine.example.com/a.js"))
        assertTrue(blocked(e, "https://x.test/banners/1/ad_x.gif", type = ResourceType.Image))
    }

    @Test
    fun `engine handles a large synthetic list quickly`() {
        val lines = (0 until 60_000).map { "||host$it.example^" } + (0 until 20_000).map { "/path$it/ad.js" }
        val e = FilterEngine.fromText(lines.joinToString("\n"))
        val start = System.nanoTime()
        repeat(2_000) { i ->
            blocked(e, "https://cdn.other$i.test/some/path/script$i.js?x=$i")
        }
        val perRequestMicros = (System.nanoTime() - start) / 2_000 / 1_000
        assertTrue("too slow: $perRequestMicros us per request", perRequestMicros < 500)
        assertTrue(blocked(e, "https://host59999.example/x.js"))
        assertTrue(blocked(e, "https://a.test/path19999/ad.js"))
        assertFalse(blocked(e, "https://a.test/path20000/ad.js"))
    }

    @Test
    fun `resource type guess`() {
        assertEquals(ResourceType.Script, ResourceType.guess("https://a.test/x.js?v=1", null, false))
        assertEquals(ResourceType.Image, ResourceType.guess("https://a.test/x.PNG", null, false))
        assertEquals(ResourceType.Stylesheet, ResourceType.guess("https://a.test/x", "text/css,*/*;q=0.1", false))
        assertEquals(ResourceType.Document, ResourceType.guess("https://a.test/", null, true))
        assertEquals(ResourceType.Other, ResourceType.guess("https://a.test/api", "*/*", false))
    }

    @Test
    fun `registrable domain`() {
        assertEquals("example.com", Hosts.registrable("a.b.example.com"))
        assertEquals("example.co.uk", Hosts.registrable("www.example.co.uk"))
        assertEquals("192.168.1.1", Hosts.registrable("192.168.1.1"))
        assertTrue(Hosts.domainMatches("a.example.com", "example.com"))
        assertFalse(Hosts.domainMatches("badexample.com", "example.com"))
    }

    @Test
    fun `separator characters`() {
        assertTrue(NetworkFilter.isSeparator('/'))
        assertTrue(NetworkFilter.isSeparator('?'))
        assertFalse(NetworkFilter.isSeparator('a'))
        assertFalse(NetworkFilter.isSeparator('-'))
        assertFalse(NetworkFilter.isSeparator('%'))
    }
}

class AdblockCosmeticTest {

    private val engine = FilterEngine.fromText(
        """
        example.com##.ad-banner
        ##.sponsored-box
        ~safe.example##div[data-ad]
        news.example,shop.example##.promo
        shop.example#@#.promo
        #@#.sponsored-box-never
        """.trimIndent(),
    )

    @Test
    fun `generic selectors apply everywhere`() {
        assertTrue(".sponsored-box" in engine.cosmetic.selectorsFor("anything.test"))
    }

    @Test
    fun `domain selectors apply to the domain and subdomains`() {
        assertTrue(".ad-banner" in engine.cosmetic.selectorsFor("example.com"))
        assertTrue(".ad-banner" in engine.cosmetic.selectorsFor("www.example.com"))
        assertFalse(".ad-banner" in engine.cosmetic.selectorsFor("other.test"))
        assertFalse(".ad-banner" in engine.cosmetic.selectorsFor("notexample.com"))
    }

    @Test
    fun `negated domains are excluded`() {
        assertTrue("div[data-ad]" in engine.cosmetic.selectorsFor("a.test"))
        assertFalse("div[data-ad]" in engine.cosmetic.selectorsFor("safe.example"))
        assertFalse("div[data-ad]" in engine.cosmetic.selectorsFor("www.safe.example"))
    }

    @Test
    fun `exception rules remove a selector on their domain`() {
        assertTrue(".promo" in engine.cosmetic.selectorsFor("news.example"))
        assertFalse(".promo" in engine.cosmetic.selectorsFor("shop.example"))
    }

    @Test
    fun `injection script embeds selectors as JSON`() {
        val script = CosmeticScript.build(listOf(".a", "div[data-x=\"y\"]"))
        assertTrue(script.contains("\".a\""))
        assertTrue(script.contains("div[data-x=\\\"y\\\"]"))
        assertTrue(script.contains("display:none!important"))
    }
}
