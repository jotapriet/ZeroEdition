package com.example.zeroedition.data.remote

import com.example.zeroedition.domain.model.CleanArticle
import com.example.zeroedition.domain.repository.ArticleExtractor
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

class ReadabilityExtractor : ArticleExtractor {
    override fun extract(bytes: ByteArray, baseUrl: String): CleanArticle {
        require(bytes.size <= HttpNewsNetwork.MAX_BYTES) { "HTML demasiado grande" }
        val doc = Jsoup.parse(bytes.inputStream(), null, baseUrl)
        fun meta(selector: String) = doc.selectFirst(selector)?.attr("content")?.trim()?.takeIf { it.isNotBlank() }
        val title = meta("meta[property=og:title]") ?: doc.selectFirst("h1")?.text()?.takeIf { it.isNotBlank() } ?: doc.title().takeIf { it.isNotBlank() }
        val author = meta("meta[name=author]") ?: doc.selectFirst("[rel=author], [itemprop=author]")?.text()
        val image = UrlPolicy.resolve(meta("meta[property=og:image]"), baseUrl)
        doc.select("script,style,nav,aside,footer,header,form,button,iframe,noscript,svg,dialog,[hidden],[aria-hidden=true]").remove()
        val hiddenStyle = Regex("(?:display\\s*:\\s*none|visibility\\s*:\\s*hidden)", RegexOption.IGNORE_CASE)
        doc.select("[style]").filter { hiddenStyle.containsMatchIn(it.attr("style")) }.forEach { it.remove() }
        val noise = Regex("(^|[-_\\s])(ad|ads|advert|advertisement|advertising|banner|cookie|consent|newsletter|paywall|share|social|related|recommendations|comments|sidebar|promo)([-_\\s]|$)", RegexOption.IGNORE_CASE)
        doc.body().getAllElements().toList().filter { it != doc.body() && noise.containsMatchIn(it.id() + " " + it.className()) }.forEach { it.remove() }
        val candidates = (doc.select("article, main, [role=main], [itemprop=articleBody]") +
            doc.select("p").mapNotNull { it.parent() }).distinct()
        val semantic = candidates.filter { (it.tagName() == "article" || it.attr("itemprop") == "articleBody") && score(it) >= 180 }
        val best = (semantic.ifEmpty { candidates }).maxByOrNull { score(it) } ?: throw IllegalArgumentException("No se encontró texto de artículo")
        val paragraphs = best.select("h2,h3,p,blockquote,li").filter { el ->
            el.parents().none { it != best && it.tagName() in setOf("p", "blockquote", "li") } &&
                el.text().length >= (if (el.tagName() in setOf("h2", "h3")) 4 else 30) && linkDensity(el) < 0.5
        }.map { it.text().trim() }.distinct()
        val text = paragraphs.joinToString("\n\n").take(200000)
        require(text.length >= 180 && paragraphs.any { it.length >= 100 }) { "Contenido insuficiente; usar resumen RSS" }
        val mainImage = image ?: best.selectFirst("img[src]")?.attr("src")?.let { UrlPolicy.resolve(it, baseUrl) }
        return CleanArticle(title?.take(1000), text, author?.take(500), mainImage)
    }
    private fun linkDensity(el: Element): Double = el.select("a").sumOf { it.text().length }.toDouble() / el.text().length.coerceAtLeast(1)
    private fun score(el: Element): Double {
        val paragraphs = el.select("p").filter { it.text().length >= 40 }
        val size = paragraphs.sumOf { it.text().length }.toDouble()
        val semantic = if (el.tagName() == "article" || el.attr("itemprop") == "articleBody") 1.3 else 1.0
        return size * (1.0 - linkDensity(el)).coerceAtLeast(0.0) * semantic
    }
}
