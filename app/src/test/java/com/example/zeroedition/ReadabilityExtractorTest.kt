package com.example.zeroedition

import com.example.zeroedition.data.remote.ReadabilityExtractor
import org.junit.Assert.*
import org.junit.Test

class ReadabilityExtractorTest {
    private val extractor = ReadabilityExtractor()
    private val paragraph = "Este párrafo contiene información periodística relevante y suficiente para leer la noticia completa con contexto y detalles sobre lo ocurrido."
    @Test fun prefersActualArticleOverUnrelatedMainParagraphsAndRemovesHiddenContent() {
        val html = """<head><title>Fallback title</title></head><body><main><article><h1> </h1>
            <p>$paragraph</p><p>Detalles: $paragraph</p><div style="display: none"><p>OCULTO $paragraph</p></div>
            <p aria-hidden="true">TAMBIÉN OCULTO $paragraph</p></article>
            ${(1..8).joinToString("") { "<p>AJENO $paragraph</p>" }}</main></body>"""
        val article = extractor.extract(html.toByteArray(), "https://example.com/")
        assertEquals("Fallback title", article.title)
        assertFalse(article.text.contains("OCULTO"))
        assertFalse(article.text.contains("AJENO"))
    }
    @Test fun unsafeMetadataImageIsIgnoredAndSafeBodyImageIsUsed() {
        val html = """<meta property="og:image" content="javascript:alert(1)"><article>
            <p>$paragraph</p><p>Más: $paragraph</p><img src="/safe.jpg"></article>"""
        assertEquals("https://example.com/safe.jpg", extractor.extract(html.toByteArray(), "https://example.com/").imageUrl)
    }
    @Test fun extractsArticleMetadataAndRemovesNoise() {
        val html = """<html><head><meta property="og:title" content="Título limpio">
            <meta name="author" content="Ana"><meta property="og:image" content="/cover.jpg"></head>
            <body><nav>Menú de navegación</nav><main><article><h1>Título</h1><p>$paragraph</p>
            <div class="advertisement"><p>COMPRA AHORA $paragraph</p></div><h2>Contexto</h2><p>Más detalles: $paragraph</p>
            <aside>Publicidad</aside><script>alert('mal')</script><div class="related"><p>OTRA NOTICIA $paragraph</p></div>
            </article></main><footer>Pie de página</footer></body></html>"""
        val article = extractor.extract(html.toByteArray(), "https://example.com/story")
        assertEquals("Título limpio", article.title)
        assertEquals("Ana", article.author)
        assertEquals("https://example.com/cover.jpg", article.imageUrl)
        assertTrue(article.text.contains("Contexto\n\nMás detalles"))
        listOf("COMPRA", "OTRA NOTICIA", "Publicidad", "alert", "Menú", "<p>").forEach { assertFalse(article.text.contains(it)) }
    }
    @Test fun findsNonSemanticArticleContainerAndKeepsAccentedText() {
        val html = "<body><div class='story'><p>$paragraph</p><p>Segunda parte: $paragraph</p><img src='/photo.jpg'></div></body>"
        val article = extractor.extract(html.toByteArray(), "https://example.com/")
        assertTrue(article.text.contains("párrafo"))
        assertEquals("https://example.com/photo.jpg", article.imageUrl)
    }
    @Test(expected = IllegalArgumentException::class) fun shortOrJavascriptOnlyPageTriggersFallback() {
        extractor.extract("<body><script>document.write('content')</script><p>Acepta cookies</p></body>".toByteArray(), "https://example.com")
    }
    @Test(expected = IllegalArgumentException::class) fun linkDirectoryIsNotArticle() {
        extractor.extract("<body><main><p><a href='/a'>$paragraph $paragraph</a></p></main></body>".toByteArray(), "https://example.com")
    }
}
