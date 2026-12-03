package com.example.zeroedition.domain.ranking

import com.example.zeroedition.domain.model.*
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

/** Bounded, deterministic, conservative clustering. It never deletes or merges article state. */
class HeadlineRanker {
    private data class Headline(val article: RankingCandidate, val tokens: Set<String>)
    fun rank(candidates: List<RankingCandidate>): List<ArticleRanking> {
        require(candidates.size <= MAX_CANDIDATES)
        val sorted = candidates.distinctBy { it.id }.sortedWith(
            compareByDescending<RankingCandidate> { it.publishedAt }.thenBy { it.id })
        val clusters = mutableListOf<MutableList<Headline>>()
        for (candidate in sorted) {
            val headline = Headline(candidate, tokens(candidate.title, candidate.language))
            // Complete linkage prevents unrelated endpoints from joining through a chain of headlines.
            val cluster = clusters.firstOrNull { group -> group.all { similar(headline, it) } }
            if (cluster == null) clusters += mutableListOf(headline) else cluster += headline
        }
        return clusters.flatMap { group ->
            val count = group.map { it.article.publisherKey.lowercase(Locale.ROOT).removePrefix("www.") }.toSet().size
            val key = if (group.size > 1) clusterKey(group.map { it.article.id }.min()) else null
            val boost = ((count - 1) * 0.5).coerceIn(0.0, MAX_BOOST_HOURS)
            group.map { ArticleRanking(it.article.id, key, count, boost) }
        }.sortedBy { it.id }
    }
    fun tokens(title: String, language: String): Set<String> {
        val stopwords = when (language.uppercase(Locale.ROOT)) { "ES" -> spanish; "EN" -> english; else -> emptySet() }
        val normalized = Normalizer.normalize(title.take(1000), Normalizer.Form.NFKD)
            .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)
        return Regex("[\\p{L}\\p{N}]+").findAll(normalized).map { it.value }
            .filter { (it.length > 1 || it.all(Char::isDigit)) && it !in stopwords }.toSet()
    }
    fun jaccard(first: Set<String>, second: Set<String>): Double {
        if (first.isEmpty() || second.isEmpty()) return 0.0
        return first.intersect(second).size.toDouble() / first.union(second).size
    }
    private fun similar(a: Headline, b: Headline): Boolean {
        if (!a.article.language.equals(b.article.language, ignoreCase = true)) return false
        if (kotlin.math.abs(a.article.publishedAt.toDouble() - b.article.publishedAt.toDouble()) > WINDOW_MILLIS) return false
        if (a.tokens.size < 3 || b.tokens.size < 3) return false
        // Preserve contradictions and distinct numeric facts, even when most words coincide.
        if (a.tokens.intersect(negations) != b.tokens.intersect(negations)) return false
        if (a.tokens.filter { it.all(Char::isDigit) }.toSet() != b.tokens.filter { it.all(Char::isDigit) }.toSet()) return false
        return jaccard(a.tokens, b.tokens) >= MIN_SIMILARITY
    }
    private fun clusterKey(id: String): String = "cluster:" + MessageDigest.getInstance("SHA-256")
        .digest(id.toByteArray(Charsets.UTF_8)).take(12).joinToString("") { "%02x".format(it) }
    companion object {
        const val MAX_CANDIDATES = 1000
        const val WINDOW_MILLIS = 6 * 60 * 60 * 1000L
        const val MAX_BOOST_HOURS = 2.0
        const val MIN_SIMILARITY = 0.55
        private val negations = setOf("no", "not", "never", "nunca", "sin", "without")
        private val spanish = setOf("el", "la", "los", "las", "un", "una", "unos", "unas", "de", "del", "al", "en", "por", "para", "con", "que", "se", "su", "sus", "es", "son", "ha", "han", "este", "esta", "como", "tras", "sobre")
        private val english = setOf("the", "a", "an", "of", "to", "in", "on", "at", "by", "for", "with", "and", "or", "is", "are", "was", "were", "has", "have", "this", "that", "as", "after", "from", "its")
    }
}
