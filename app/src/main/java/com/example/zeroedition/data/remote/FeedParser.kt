package com.example.zeroedition.data.remote

import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.FeedDecoder
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Jsoup XML recovery never fetches DTDs or expands external entities. Malformed entries are skipped. */
class FeedParser : FeedDecoder {
    override fun parse(bytes: ByteArray, baseUrl: String, now: Long): FeedDocument {
        require(bytes.size <= HttpNewsNetwork.MAX_BYTES) { "Feed demasiado grande" }
        val doc = Jsoup.parse(bytes.inputStream(), null, baseUrl, Parser.xmlParser())
        val root = doc.children().firstOrNull { it.localTag() in setOf("rss", "feed", "rdf") }
            ?: throw IllegalArgumentException("La respuesta no es RSS ni Atom")
        val channel = root.children().firstOrNull { it.localTag() == "channel" } ?: root
        val entries = root.getAllElements().filter { it.localTag() in setOf("item", "entry") }.take(2000)
        val items = entries.asSequence().mapNotNull { item ->
            val rawUrl = link(item) ?: item.childValue("guid")?.takeIf {
                it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
            }
            val url = UrlPolicy.resolveFeedArticle(rawUrl, itemBase(item, baseUrl))?.let(UrlPolicy::canonical)
            val title = plain(item.childValue("title").orEmpty()).take(1000)
            if (url == null || title.isBlank()) return@mapNotNull null
            val guid = (item.childValue("guid") ?: item.childValue("id"))?.trim()?.takeIf { it.isNotBlank() }
            val rawSummary = item.childValue("description") ?: item.childValue("summary")
                ?: item.childValue("content:encoded") ?: item.childValue("content") ?: ""
            val summary = plain(rawSummary).take(20000)
            val published = parseDate(item.childValue("pubDate") ?: item.childValue("published")
                ?: item.childValue("dc:date") ?: item.childValue("updated"))?.coerceAtMost(now) ?: now
            val authorNode = item.children().firstOrNull { it.localTag() == "author" }
            val author = plain(item.childValue("dc:creator") ?: authorNode?.childValue("name") ?: authorNode?.text().orEmpty()).takeIf { it.isNotBlank() }
            val image = item.getAllElements().firstNotNullOfOrNull { el ->
                when (el.localTag()) {
                    "thumbnail", "content" -> el.attr("url").takeIf {
                        el.attr("type").startsWith("image/") || el.attr("medium") == "image" || el.localTag() == "thumbnail"
                    }
                    "enclosure" -> el.attr("url").takeIf { el.attr("type").startsWith("image/") }
                    else -> null
                }?.let { UrlPolicy.resolve(it, itemBase(item, baseUrl)) }
            } ?: Jsoup.parse(rawSummary).selectFirst("img[src]")
                ?.attr("src")?.let { UrlPolicy.resolve(it, itemBase(item, baseUrl)) }
            FeedItem(guid?.let { "guid:$it" } ?: "url:$url", url, title, summary, published, author, image)
        }.distinctBy { it.identity }.take(200).toList()
        require(entries.isEmpty() || items.isNotEmpty()) { "Feed sin entradas utilizables" }
        return FeedDocument(plain(channel.childValue("title").orEmpty()).take(1000),
            UrlPolicy.resolve(link(channel), itemBase(channel, baseUrl)), items)
    }

    private fun itemBase(item: Element, fallback: String): String {
        val bases = generateSequence(item) { it.parent() }.toList().asReversed()
        return bases.fold(fallback) { base, el -> UrlPolicy.resolve(el.attr("xml:base"), base) ?: base }
    }
    private fun Element.localTag(): String = normalName().substringAfter(':').lowercase(Locale.ROOT)
    private fun link(item: Element): String? = item.children().filter { it.localTag() == "link" }
        .filter { (!it.hasAttr("rel") || it.attr("rel") == "alternate") && (it.attr("href").isNotBlank() || it.text().isNotBlank()) }
        .sortedByDescending { when(it.attr("type").lowercase(Locale.ROOT)) { "text/html", "application/xhtml+xml" -> 2; "" -> 1; else -> 0 } }
        .firstOrNull()?.let { it.attr("href").ifBlank { it.text() } }
    private fun Element.childValue(name: String): String? = children().firstOrNull {
        if (':' in name) it.normalName().equals(name, ignoreCase = true) else it.localTag().equals(name, ignoreCase = true)
    }?.let { if (it.children().isEmpty()) it.text() else it.html() }
    private fun plain(html: String): String = Jsoup.parse(html).apply { select("script,style").remove() }.text().trim()
    internal fun parseDate(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        val text = value.trim()
        return runCatching { Instant.parse(text).toEpochMilli() }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(text).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { ZonedDateTime.parse(text, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrNull()
            ?: listOf("EEE, dd MMM yyyy HH:mm:ss Z", "dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm Z").firstNotNullOfOrNull { pattern ->
                runCatching { ZonedDateTime.parse(text, DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)).toInstant().toEpochMilli() }.getOrNull()
            }
            ?: runCatching { LocalDate.parse(text).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
    }
}
