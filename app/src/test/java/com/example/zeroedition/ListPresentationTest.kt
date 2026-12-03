package com.example.zeroedition

import com.example.zeroedition.domain.model.NewsCard
import com.example.zeroedition.ui.model.*
import org.junit.Assert.*
import org.junit.Test

class ListPresentationTest {
    private val empty = NewsListState.Ready(emptyList())
    @Test fun refreshWithoutCachedArticlesShowsSkeletonRatherThanEmptySuccess() {
        assertEquals(ListPanel.Loading, presentList(empty, ListContext(false, refreshing = true)))
    }
    @Test fun failedFeedsWithoutCacheOfferRecoveryRatherThanUpToDateMessage() {
        assertTrue(presentList(empty, ListContext(false, failedSources = 3)) is ListPanel.Failed)
    }
    @Test fun remoteFailuresNeverHideLocalArticles() {
        val cards = listOf(NewsCard("a", "s", "Source", "source", "Title", "Summary", null, 1, "ES", false, false, 1, url = "https://example.com/noticia"))
        assertEquals(ListPanel.Content(cards), presentList(NewsListState.Ready(cards), ListContext(false, failedSources = 3, refreshError = "offline")))
    }
    @Test fun savedSearchEmptyLibraryAndDisabledSourcesHaveDifferentActions() {
        assertEquals(EmptyAction.CLEAR_FILTERS, (presentList(empty, ListContext(true, filtered = true)) as ListPanel.Empty).action)
        assertEquals(EmptyAction.EDITION, (presentList(empty, ListContext(true)) as ListPanel.Empty).action)
        assertEquals(EmptyAction.SOURCES, (presentList(empty, ListContext(false, activeSources = false)) as ListPanel.Empty).action)
        assertEquals(EmptyAction.CLEAR_FILTERS, (presentList(empty, ListContext(false, filtered = true)) as ListPanel.Empty).action)
        assertEquals(EmptyAction.REFRESH, (presentList(empty, ListContext(false)) as ListPanel.Empty).action)
    }
}
