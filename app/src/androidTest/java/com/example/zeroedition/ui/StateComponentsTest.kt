package com.example.zeroedition.ui

import android.graphics.Bitmap
import android.content.Intent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.zeroedition.domain.model.*
import com.example.zeroedition.ui.components.*
import com.example.zeroedition.ui.model.*
import com.example.zeroedition.ui.theme.EditionTheme
import com.example.zeroedition.ui.share.articleShareIntent
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class StateComponentsTest {
    @get:Rule val compose = createComposeRule()
    private val card = NewsCard("a", "s", "Un medio", "medio", "Una noticia disponible sin red", "Resumen local", null, 1, "ES", false, true, 1, url = "https://example.com/noticia")
    @Test fun sharingAndMutingUseOverflowWithoutOpeningOrMarkingArticleRead() {
        var opened = false
        var markedRead = false
        var shared: NewsCard? = null
        var muted: NewsCard? = null
        compose.setContent { EditionTheme(UserSettings(dynamicColor = false)) {
            NewsPanel(ListPanel.Content(listOf(card)), 1, onEmptyAction = {}, onRetry = {}, onSources = {},
                onOpen = { opened = true }, onSave = {}, onRead = { markedRead = true },
                onMute = { muted = it }, onShare = { shared = it })
        } }
        compose.onNodeWithContentDescription("Silenciar ${card.sourceName}").assertDoesNotExist()
        compose.onNodeWithText("Compartir noticia").assertDoesNotExist()
        compose.onNodeWithContentDescription("Más opciones de la noticia").performClick()
        compose.onNodeWithText("Compartir noticia").performClick()
        assertEquals(card, shared)
        assertEquals("https://example.com/noticia", shared!!.url)
        assertFalse(opened || markedRead)
        compose.onNodeWithText("Compartir noticia").assertDoesNotExist()
        compose.onNodeWithContentDescription("Más opciones de la noticia").performClick()
        compose.onNodeWithText("Silenciar medio").performClick()
        assertEquals(card, muted)
        assertFalse(opened || markedRead)
        compose.onNodeWithText("Silenciar medio").assertDoesNotExist()
    }
    @Suppress("DEPRECATION")
    @Test fun shareChooserContainsTheSelectedHeadlineAndOriginalUrl() {
        val chooser = articleShareIntent(card.title, card.url)
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val payload = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND, payload.action)
        assertEquals("text/plain", payload.type)
        assertEquals("${card.title}\n${card.url}", payload.getStringExtra(Intent.EXTRA_TEXT))
    }
    @Test fun skeletonIsAnnouncedAsOneLoadingRegion() {
        show(ListPanel.Loading)
        compose.onNodeWithContentDescription("Cargando noticias").assertIsDisplayed()
        compose.onAllNodes(hasProgressBarRangeInfo(androidx.compose.ui.semantics.ProgressBarRangeInfo.Indeterminate)).assertCountEquals(1)
        capture("skeleton")
    }
    @Test fun emptySearchOffersWorkingClearAction() {
        var cleared = false
        val panel = presentList(NewsListState.Ready(emptyList()), ListContext(saved = true, filtered = true))
        compose.setContent { EditionTheme(UserSettings(dynamicColor = false)) {
            NewsPanel(panel, 1, onEmptyAction = { cleared = it == EmptyAction.CLEAR_FILTERS },
                onRetry = {}, onSources = {}, onOpen = {}, onSave = {}, onRead = {}, onMute = {}, onShare = {})
        } }
        compose.onNodeWithText("No encontramos coincidencias").assertIsDisplayed()
        compose.onNodeWithText("Limpiar filtros").performClick()
        assertTrue(cleared)
        capture("empty-search")
    }
    @Test fun warningKeepsLocalArticlesVisibleAndRetryWorks() {
        var retried = false
        compose.setContent { EditionTheme(UserSettings(dynamicColor = false)) {
            NewsPanel(ListPanel.Content(listOf(card)), 1, warning = "Dos fuentes pendientes. Tus noticias siguen aquí.",
                onEmptyAction = {}, onRetry = { retried = true }, onSources = {}, onOpen = {}, onSave = {}, onRead = {}, onMute = {}, onShare = {})
        } }
        compose.onNodeWithText(card.title).assertIsDisplayed()
        compose.onNodeWithText("Reintentar actualización").performClick()
        assertTrue(retried)
        capture("offline-warning")
    }
    @Test fun sourceWarningCanBeDismissedWithoutHidingArticles() {
        showWarning()
        compose.onNodeWithContentDescription("Cerrar aviso").performClick()
        compose.onNodeWithText("Algunas fuentes no se han actualizado").assertDoesNotExist()
        compose.onNodeWithText(card.title).assertIsDisplayed()
    }
    @Test fun sourceWarningDisappearsAutomatically() {
        compose.mainClock.autoAdvance = false
        showWarning()
        compose.onNodeWithText("Algunas fuentes no se han actualizado").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(9_000)
        compose.onNodeWithText("Algunas fuentes no se han actualizado").assertDoesNotExist()
        compose.onNodeWithText(card.title).assertIsDisplayed()
    }
    private fun showWarning() {
        compose.setContent { EditionTheme(UserSettings(dynamicColor = false)) {
            NewsPanel(ListPanel.Content(listOf(card)), 1, warning = "Dos fuentes pendientes",
                onEmptyAction = {}, onRetry = {}, onSources = {}, onOpen = {}, onSave = {},
                onRead = {}, onMute = {}, onShare = {})
        } }
    }
    @Test fun queryErrorOffersRetryAndSourceReview() {
        var retried = false
        var reviewed = false
        compose.setContent { EditionTheme(UserSettings(dynamicColor = false)) {
            NewsPanel(ListPanel.Failed("No se pudo acceder a los datos locales"), 1,
                onEmptyAction = {}, onRetry = { retried = true }, onSources = { reviewed = true },
                onOpen = {}, onSave = {}, onRead = {}, onMute = {}, onShare = {})
        } }
        compose.onNodeWithText("Reintentar").performClick()
        compose.onNodeWithText("Revisar fuentes").performClick()
        assertTrue(retried && reviewed)
    }
    private fun show(panel: ListPanel) {
        compose.setContent { EditionTheme(UserSettings(dynamicColor = false)) {
            NewsPanel(panel, 1, onEmptyAction = {}, onRetry = {}, onSources = {}, onOpen = {}, onSave = {}, onRead = {}, onMute = {}, onShare = {})
        } }
    }
    private fun capture(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.onRoot().captureToImage().asAndroidBitmap().let { bitmap ->
            context.getExternalFilesDir(null)!!.resolve("phase5-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
