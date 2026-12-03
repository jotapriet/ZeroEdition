package com.example.zeroedition

import com.example.zeroedition.data.remote.FeedParser
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class FeedParserTest {
    private val parser = FeedParser()
    private val now = Instant.parse("2026-12-03T10:00:00Z").toEpochMilli()
    private fun parse(xml: String) = parser.parse(xml.toByteArray(), "https://example.com/feed", now)

    @Test fun legacyHttpArticleLinksUseHttpsWithoutChangingFeedGuid() {
        // Microsiervos serves its feed over HTTPS but still publishes HTTP item links/GUIDs.
        val guid = "http://www.microsiervos.com/archivo/tecnologia/noticia.html"
        val feed = parser.parse("""<rss><channel><title>Microsiervos</title><item>
            <title>Noticia de tecnología</title><link>$guid</link><guid isPermaLink="true">$guid</guid>
            </item></channel></rss>""".toByteArray(), "https://www.microsiervos.com/index.xml", now)
        assertEquals("https://www.microsiervos.com/archivo/tecnologia/noticia.html", feed.items.single().url)
        assertEquals("guid:$guid", feed.items.single().identity)
    }
    @Test fun legacyHttpGuidCanBeUsedWhenLinkIsAbsentAndUnsafeUrlsAreRejected() {
        val feed = parse("""<rss><channel><item><title>News</title><guid>http://example.com/a</guid></item>
            <item><title>Credentials</title><link>http://user:pass@example.com/private</link></item>
            <item><title>Unsafe</title><link>javascript:alert(1)</link></item></channel></rss>""")
        assertEquals("https://example.com/a", feed.items.single().url)
    }

    @Test fun prefixedAtomChoosesHtmlAlternativeAndResolvesInheritedBase() {
        val feed = parse("""<atom:feed xmlns:atom="http://www.w3.org/2005/Atom" xml:base="https://example.com/news/">
            <atom:title>Prefixed</atom:title><atom:link href="./"/>
            <atom:entry xml:base="section/"><atom:id>id:1</atom:id><atom:title>Entry</atom:title>
            <atom:link rel="alternate" type="application/json" href="story.json"/>
            <atom:link rel="alternate" type="text/html" href="story"/>
            <atom:content>&lt;p&gt;Content&lt;/p&gt;&lt;img src='photo.jpg'&gt;</atom:content>
            </atom:entry></atom:feed>""")
        assertEquals("https://example.com/news/", feed.websiteUrl)
        assertEquals("https://example.com/news/section/story", feed.items.single().url)
        assertEquals("https://example.com/news/section/photo.jpg", feed.items.single().imageUrl)
    }
    @Test fun invalidEntriesDoNotConsumeValidEntryBudget() {
        val invalid = "<item><title>Invalid</title></item>".repeat(250)
        val valid = (1..210).joinToString("") { "<item><title>Item $it</title><link>https://example.com/$it</link></item>" }
        assertEquals(200, parse("<rss><channel>$invalid$valid</channel></rss>").items.size)
    }
    @Test fun rdfAndDeclaredNonUtf8EncodingAreSupported() {
        val xml = """<?xml version="1.0" encoding="ISO-8859-1"?><rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
            <channel><title>Edición</title></channel><item><title>Información española</title><link>https://example.com/a</link>
            <enclosure type="image/jpeg" url="https://example.com/a.jpg"/></item></rdf:RDF>"""
        val feed = parser.parse(xml.toByteArray(Charsets.ISO_8859_1), "https://example.com/feed", now)
        assertEquals("Información española", feed.items.single().title)
        assertEquals("https://example.com/a.jpg", feed.items.single().imageUrl)
    }

    @Test fun rssCdataNamespacesDatesImagesAndTracking() {
        val feed = parse("""<?xml version="1.0"?><rss xmlns:dc="urn:dc" xmlns:media="urn:media"><channel>
            <title>Noticias</title><link>https://example.com</link><item><guid>abc</guid>
            <title><![CDATA[Un <b>titular</b> &amp; más]]></title><link>https://example.com/story?utm_source=rss&amp;page=2#top</link>
            <description><![CDATA[<p>Texto &amp; resumen</p><script>bad()</script>]]></description>
            <pubDate>Wed, 02 Dec 2026 10:00:00 GMT</pubDate><dc:creator>Ana</dc:creator>
            <media:thumbnail url="/image.jpg"/></item></channel></rss>""")
        val item = feed.items.single()
        assertEquals("Noticias", feed.title)
        assertEquals("Un titular & más", item.title)
        assertEquals("Texto & resumen", item.summary)
        assertEquals("https://example.com/story?page=2", item.url)
        assertEquals("guid:abc", item.identity)
        assertEquals("Ana", item.author)
        assertEquals("https://example.com/image.jpg", item.imageUrl)
        assertEquals(Instant.parse("2026-12-02T10:00:00Z").toEpochMilli(), item.publishedAt)
    }
    @Test fun atomDefaultNamespaceRelativeBaseAndAlternativeLink() {
        val item = parse("""<feed xmlns="http://www.w3.org/2005/Atom" xml:base="https://example.com/news/">
            <title>Atom</title><entry><id>tag:1</id><title>Entry</title>
            <link rel="self" href="entry.xml"/><link rel="alternate" href="story"/>
            <summary type="html">&lt;p&gt;Resumen&lt;/p&gt;</summary>
            <author><name>Author</name></author><published>2026-12-01T12:30:00+02:00</published></entry></feed>""").items.single()
        assertEquals("https://example.com/news/story", item.url)
        assertEquals("Resumen", item.summary)
        assertEquals("Author", item.author)
        assertEquals(Instant.parse("2026-12-01T10:30:00Z").toEpochMilli(), item.publishedAt)
    }
    @Test fun malformedXmlSkipsBadEntriesAndDeduplicates() {
        val feed = parse("""<rss><channel><title>News</title>
            <item><title>Bad</title><link>javascript:alert(1)</link></item>
            <item><title>Good & unescaped</title><link>/good</link><pubDate>nonsense</pubDate></item>
            <item><title>Duplicate</title><link>/good</link></item>""")
        assertEquals(1, feed.items.size)
        assertEquals(now, feed.items.single().publishedAt)
    }
    @Test fun futureDatesAreClampedAndEmptyValidFeedIsAccepted() {
        assertTrue(parse("<feed><title>Empty</title></feed>").items.isEmpty())
        val item = parse("<rss><channel><item><title>Future</title><link>/a</link><pubDate>2099-01-01</pubDate></item></channel></rss>").items.single()
        assertEquals(now, item.publishedAt)
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsHtmlErrorPage() {
        parse("<html><body>Access denied</body></html>")
    }
    @Test fun externalEntitiesAreNeverExpanded() {
        val feed = parse("""<!DOCTYPE rss [<!ENTITY xxe SYSTEM "file:///does-not-exist">]>
            <rss><channel><title>News</title><item><title>&xxe; title</title><link>/a</link></item></channel></rss>""")
        assertFalse(feed.items.single().title.contains("does-not-exist"))
    }
}
