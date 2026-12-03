package com.example.zeroedition.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.room.Room
import com.example.zeroedition.data.local.NewsDatabase
import com.example.zeroedition.MainActivity
import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import java.util.concurrent.atomic.AtomicInteger

class HubJourneyTest {
    @get:Rule val compose = createEmptyComposeRule()
    private var scenario: ActivityScenario<MainActivity>? = null
    private lateinit var testDatabase: NewsDatabase
    private val prefs = TestPreferences()
    private val articleRequests = AtomicInteger()
    @Volatile private var offline = false
    @Before fun setup() {
        testDatabase = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,
            NewsDatabase::class.java).build()
        loadKoinModules(module {
            single<AppUpdates> { object : AppUpdates {
                override suspend fun latest(): AppUpdate? = null
                override suspend fun download(update: AppUpdate, onProgress: (Int) -> Unit): String = error("No updates in the feed journey")
            } }
            single<NewsDatabase> { testDatabase }
            single<UserPreferencesRepository> { prefs }
            single<NewsNetwork> { object : NewsNetwork {
                override suspend fun download(url: String, etag: String?, modified: String?): Download {
                    if (offline) throw java.io.IOException("Sin conexión")
                    if (url.endsWith("/not-a-feed")) return Download("<html><title>Error</title><body>Not RSS</body></html>".toByteArray(), url)
                    val body = if (url == "https://example.com/article") {
                        articleRequests.incrementAndGet()
                        """<html><head><meta property="og:title" content="Una lectura sin distracciones"></head><body><article>
                            <p>Este artículo de prueba permite comprobar que la lectura limpia mantiene todos los párrafos de la noticia y guarda su contenido en el dispositivo para una lectura posterior sin conexión.</p>
                            <p>La segunda parte ofrece detalles adicionales y contexto suficiente para verificar la extracción del artículo, la navegación y los controles de tamaño de fuente de la pantalla de lectura.</p>
                            </article></body></html>"""
                    } else """<rss><channel><title>Fuente de prueba</title><link>https://example.com/</link><item>
                        <guid>phase4-journey</guid><title>Una noticia para tu edición</title><link>https://example.com/article</link>
                        <description>Resumen de la noticia para verificar el recorrido completo.</description></item></channel></rss>"""
                    val extras = if (url == "https://example.com/article") "" else (1..6).joinToString("") {
                        "<item><guid>archive-$it</guid><title>Archivo individual $it</title><link>https://example.com/archive/$it</link><pubDate>2026-01-01T00:00:00Z</pubDate></item>"
                    }
                    return Download(body.replace("</channel>", "$extras</channel>").toByteArray(), url)
                }
            } }
        })
    }
    @After fun close() { scenario?.close(); testDatabase.close() }
    @Test fun onboardingReaderSavedOfflineAndAppearance() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitUntil(15000) { compose.onAllNodesWithText("Crear mi edición").fetchSemanticsNodes().isNotEmpty() }
        capture("onboarding")
        compose.onNodeWithText("Crear mi edición").performScrollTo().performClick()
        compose.waitUntil(30000) { compose.onAllNodesWithText("Una noticia para tu edición").fetchSemanticsNodes().isNotEmpty() }
        // Cards arrive before the asynchronous grouping maintenance finishes.
        compose.waitUntil(30000) { compose.onAllNodesWithText("Ver cobertura de otros medios").fetchSemanticsNodes().isNotEmpty() }
        capture("edition")
        compose.onNodeWithText("Ver cobertura de otros medios").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Una noticia para tu edición").fetchSemanticsNodes().size >= 2 }
        capturePhase5("event-coverage")
        compose.onAllNodesWithText("Una noticia para tu edición")[1].performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Una lectura sin distracciones").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("A TU RITMO").assertDoesNotExist()
        compose.onNodeWithContentDescription("Volver").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Leída").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Volver a Edición").performClick()
        repeat(3) {
            compose.onNodeWithTag("edition-articles").performScrollToIndex(5)
            compose.onNode(hasText("Fuentes") and hasClickAction()).performClick()
            compose.onNodeWithContentDescription("Añadir fuente RSS").assertIsDisplayed()
            compose.onNode(hasText("Edición") and hasClickAction()).performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithTag("edition-articles").fetchSemanticsNodes().isNotEmpty() }
            assertEditionAtTop()
        }
        listOf("Guardados", "Ajustes").forEach { tab ->
            compose.onNode(hasText(tab) and hasClickAction()).performClick()
            compose.onNode(hasText("Fuentes") and hasClickAction()).performClick()
            compose.onNodeWithContentDescription("Añadir fuente RSS").assertIsDisplayed()
            compose.onNode(hasText("Edición") and hasClickAction()).performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithTag("edition-articles").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Actualizar noticias").assertIsDisplayed()
            assertEditionAtTop()
        }
        compose.onNodeWithTag("edition-articles").performScrollToIndex(5)
        compose.onNode(hasText("Edición") and hasClickAction()).performClick()
        assertEditionAtTop()
        compose.onAllNodesWithText("Una noticia para tu edición")[0].performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Una lectura sin distracciones").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Guardar para leer sin conexión").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithContentDescription("Quitar de guardados").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("A+").performClick()
        compose.waitUntil(5000) { prefs.flow.value.settings.readerFontScale > 1f }
        val expectedArticleRequests = articleRequests.get()
        assertTrue(expectedArticleRequests >= 1)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.onRoot().captureToImage().asAndroidBitmap().let { bitmap ->
            context.getExternalFilesDir(null)!!.resolve("phase4-reader.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        offline = true
        compose.onNodeWithContentDescription("Volver").performClick()
        compose.onNodeWithText("Guardados").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Una noticia para tu edición").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Una noticia para tu edición").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Una lectura sin distracciones").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(expectedArticleRequests, articleRequests.get())
        scenario!!.recreate()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Una lectura sin distracciones").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(expectedArticleRequests, articleRequests.get())
        compose.onNodeWithContentDescription("Volver").performClick()
        compose.onNodeWithText("Fuentes").performClick()
        compose.onNodeWithContentDescription("Activar 3DJuegos").performClick().assertIsOff()
        compose.onAllNodesWithText("Silenciar medio")[0].performClick()
        compose.onNodeWithText("Silenciados").performClick()
        compose.onNodeWithText("Desbloquear medio").performClick()
        compose.onNodeWithText("Tus fuentes").performClick()
        compose.onNodeWithContentDescription("Activar 3DJuegos").assertIsOff()
        capture("sources")
        compose.onNodeWithText("Ajustes").performClick()
        compose.onNodeWithText("Oscuro").performScrollTo().performClick()
        compose.waitUntil(5000) { prefs.flow.value.settings.theme == ThemeMode.DARK }
        compose.onRoot().captureToImage().asAndroidBitmap().let { bitmap ->
            context.getExternalFilesDir(null)!!.resolve("phase4-settings.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        compose.onNodeWithText("Edición").performClick()
        compose.onNodeWithContentDescription("Actualizar noticias").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Algunas fuentes no se han actualizado").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Algunas fuentes no se han actualizado").assertIsDisplayed()
        capturePhase5("offline-edition")
        compose.onNodeWithText("Guardados").performClick()
        compose.onNodeWithText("Buscar en guardados").performTextInput("una búsqueda sin coincidencias")
        compose.waitUntil(5000) { compose.onAllNodesWithText("No encontramos coincidencias").fetchSemanticsNodes().isNotEmpty() }
        capturePhase5("saved-empty")
        compose.onNodeWithText("Limpiar filtros").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Una noticia para tu edición").fetchSemanticsNodes().isNotEmpty() }
        offline = false
        compose.onNodeWithText("Fuentes").performClick()
        compose.onNodeWithContentDescription("Añadir fuente RSS").performClick()
        compose.onNodeWithText("URL HTTPS del feed").performTextInput("https://example.com/not-a-feed")
        compose.onAllNodesWithText("General").onLast().performClick()
        compose.onNodeWithText("Validar y añadir").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("La respuesta no es RSS ni Atom").fetchSemanticsNodes().isNotEmpty() }
        capturePhase5("invalid-feed")
        compose.onNodeWithText("URL HTTPS del feed").performTextReplacement("https://example.com/valid-feed")
        compose.onNodeWithText("Validar y añadir").performClick()
        compose.waitUntil(5000) { runBlocking { testDatabase.sourceDao().observeAll().first().any { it.source.feedUrl == "https://example.com/valid-feed" } } }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Añadir fuente RSS").fetchSemanticsNodes().isEmpty() }
        compose.onNode(hasText("Edición") and hasClickAction()).performClick()
        assertEditionAtTop()
        val repository = com.example.zeroedition.data.repository.RoomHubRepository(testDatabase)
        val target = runBlocking { repository.edition(prefs.flow.value.settings, null, 200).first().first() }
        val identity = runBlocking { testDatabase.articleDao().observeById(target.id).first()!!.article.identityKey }
        hideArticle(target.id)
        compose.waitUntil(5000) { runBlocking { testDatabase.articleDao().isHidden(target.sourceId, identity) } }
        compose.waitUntil(5000) { compose.onAllNodesWithTag("article-${target.id}").fetchSemanticsNodes().isEmpty() }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Deshacer").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Deshacer").performClick()
        compose.waitUntil(5000) { runBlocking { !testDatabase.articleDao().isHidden(target.sourceId, identity) } }
        assertTrue(runBlocking { repository.edition(prefs.flow.value.settings, null, 200).first().any { it.id == target.id } })
        compose.onNode(hasText("Edición") and hasClickAction()).performClick()
        assertEditionAtTop()
        compose.waitUntil(5000) { compose.onAllNodesWithTag("article-${target.id}").fetchSemanticsNodes().isNotEmpty() }
        hideArticle(target.id)
        compose.waitUntil(5000) { runBlocking { testDatabase.articleDao().isHidden(target.sourceId, identity) } }
        compose.onNodeWithContentDescription("Actualizar noticias").performClick()
        compose.waitUntil(10000) { runBlocking {
            testDatabase.sourceDao().observeAll().first().filter { it.source.isEnabled && it.source.language == "ES" }.all { it.source.lastError == null }
        } }
        assertTrue(runBlocking { repository.edition(prefs.flow.value.settings, null, 200).first().none { it.id == target.id } })
        scenario!!.recreate()
        compose.waitUntil(10000) { compose.onAllNodesWithTag("edition-articles").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithTag("article-${target.id}").assertCountEquals(0)
        compose.onNode(hasText("Ajustes") and hasClickAction()).performClick()
        compose.onNodeWithText("Noticias ocultas").performScrollTo().performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Restaurar").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(target.title).assertIsDisplayed()
        capturePhase5("hidden-recovery")
        compose.onNodeWithText("Restaurar").performClick()
        compose.waitUntil(5000) { runBlocking { !testDatabase.articleDao().isHidden(target.sourceId, identity) } }
        compose.waitUntil(5000) { compose.onAllNodesWithText("No tienes noticias ocultas").fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("Edición") and hasClickAction()).performClick()
        assertEditionAtTop()
        compose.waitUntil(5000) { runBlocking {
            repository.coverage(com.example.zeroedition.domain.model.CoverageQuery(target.id), prefs.flow.value.settings)
                .first().any { it.id == target.id }
        } }
        compose.onNodeWithTag("topic-filters").performScrollToIndex(11)
        compose.onNodeWithText("Música").performClick()
        compose.waitUntil(5000) { runBlocking { repository.edition(prefs.flow.value.settings, "music", 200).first().isNotEmpty() } }
        val music = runBlocking { repository.edition(prefs.flow.value.settings, "music", 200).first().first() }
        compose.waitUntil(5000) { compose.onAllNodesWithTag("article-${music.id}").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(runBlocking { testDatabase.sourceDao().topicIds(music.sourceId).contains("music") })
        capturePhase5("music-edition")
    }
    private fun hideArticle(id: String) {
        compose.onNode((hasContentDescription("Ocultar noticia") or hasContentDescription("Ocultar esta versión")) and
            hasAnyAncestor(hasTestTag("article-$id"))).performClick()
    }
    private fun assertEditionAtTop() {
        compose.waitUntil(5000) {
            compose.onNodeWithTag("edition-articles").fetchSemanticsNode().config[
                androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange].value() == 0f
        }
    }
    private fun capturePhase5(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // Capture every native window, including dialog and keyboard, rather than a Compose root.
        requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()).let { bitmap ->
            context.getExternalFilesDir(null)!!.resolve("phase5-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    private fun capture(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.onRoot().captureToImage().asAndroidBitmap().let { bitmap ->
            context.getExternalFilesDir(null)!!.resolve("phase4-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    private class TestPreferences : UserPreferencesRepository {
        val flow = MutableStateFlow(UserPreferences())
        override val preferences: Flow<UserPreferences> = flow
        override suspend fun updateSettings(transform: (UserSettings) -> UserSettings) { flow.update { it.copy(settings = transform(it.settings).validated()) } }
        override suspend fun completeOnboarding(settings: UserSettings) { flow.update { it.copy(settings = settings.validated(), onboardingCompleted = true) } }
        override suspend fun recordRefresh(at: Long, successful: Boolean) { flow.update { it.copy(lastRefreshAttemptAt = at, lastRefreshSuccessAt = if (successful) at else it.lastRefreshSuccessAt) } }
    }
}
