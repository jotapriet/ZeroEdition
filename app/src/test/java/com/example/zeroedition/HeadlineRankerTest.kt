package com.example.zeroedition

import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.ranking.HeadlineRanker
import org.junit.Assert.*
import org.junit.Test

class HeadlineRankerTest {
    private val ranker = HeadlineRanker()
    private val now = 1000000000L
    @Test fun groupsAtWindowBoundaryAndDeduplicatesRepeatedIdentities() {
        val a = RankingCandidate("a", "one", "ES", "Gobierno aprueba nueva ley vivienda", now)
        val b = a.copy(id = "b", publisherKey = "two", publishedAt = now - HeadlineRanker.WINDOW_MILLIS)
        val results = ranker.rank(listOf(a, a, b))
        assertEquals(2, results.size)
        assertTrue(results.all { it.relatedSourceCount == 2 })
    }
    @Test fun samePublisherCoverageDoesNotReceiveRelevanceBoost() {
        val a = RankingCandidate("a", "one", "ES", "Gobierno aprueba nueva ley vivienda", now)
        assertTrue(ranker.rank(listOf(a, a.copy(id = "b"))).all { it.relevanceBoost == 0.0 && it.relatedSourceCount == 1 })
    }
    private fun article(id: String, title: String = "El Gobierno aprueba una nueva ley de vivienda", publisher: String = id,
        at: Long = now, language: String = "ES") = RankingCandidate(id, publisher, language, title, at)

    @Test fun normalizesAccentsPunctuationAndStopwords() {
        assertEquals(setOf("politica", "economia", "2026"), ranker.tokens("¡La POLÍTICA y la economía, en 2026!", "ES"))
        assertEquals(0.5, ranker.jaccard(setOf("a", "b"), setOf("a")), 0.0001)
        assertEquals(0.0, ranker.jaccard(emptySet(), emptySet()), 0.0)
    }
    @Test fun clustersCoverageButCountsPublishersRatherThanFeeds() {
        val results = ranker.rank(listOf(article("a", publisher = "example.com"),
            article("b", publisher = "www.example.com"),
            article("c", "Gobierno aprueba nueva ley de vivienda", "other.com")))
        assertEquals(1, results.map { it.clusterKey }.toSet().size)
        assertNotNull(results.first().clusterKey)
        assertTrue(results.all { it.relatedSourceCount == 2 && it.relevanceBoost == 0.5 })
    }
    @Test fun neverCombinesDifferentLanguagesDistantEventsOrVagueTitles() {
        val input = listOf(article("a"), article("b", language = "EN"),
            article("c", at = now - HeadlineRanker.WINDOW_MILLIS - 1),
            article("d", "Última hora"), article("e", "Última hora"), article("f", "Final deportiva gana campeonato mundial"))
        assertTrue(ranker.rank(input).all { it.clusterKey == null && it.relevanceBoost == 0.0 })
    }
    @Test fun distinguishesNegationAndNumericFacts() {
        val input = listOf(article("a", "Gobierno aprueba ley vivienda Madrid"),
            article("b", "Gobierno no aprueba ley vivienda Madrid"),
            article("c", "Terremoto deja 10 heridos ciudad Madrid"),
            article("d", "Terremoto deja 20 heridos ciudad Madrid"))
        assertTrue(ranker.rank(input).all { it.clusterKey == null })
    }
    @Test fun completeLinkagePreventsChainedUnrelatedHeadlines() {
        val results = ranker.rank(listOf(article("a", "alpha beta gamma delta"),
            article("b", "alpha beta gamma delta epsilon"),
            article("c", "beta gamma delta epsilon zeta")))
        assertEquals(results[0].clusterKey, results[1].clusterKey)
        assertNull(results[2].clusterKey)
    }
    @Test fun orderIsDeterministicAndFreshnessBoostIsBounded() {
        val input = (1..12).map { article("$it", at = now - 3 * 3600000L) } +
            article("fresh", "Otro acontecimiento cultural completamente diferente", at = now)
        val ranked = ranker.rank(input)
        assertEquals(ranked, ranker.rank(input.reversed()))
        assertEquals(2.0, ranked.first { it.id == "1" }.relevanceBoost, 0.0)
        val oldScore = ranked.first { it.id == "1" }.score(now - 3 * 3600000L)
        val newScore = ranked.first { it.id == "fresh" }.score(now)
        assertTrue(newScore > oldScore)
    }
}
