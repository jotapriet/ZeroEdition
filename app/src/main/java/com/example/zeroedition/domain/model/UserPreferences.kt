package com.example.zeroedition.domain.model

import java.util.Locale

enum class RefreshInterval(val hours: Long) { ONE_HOUR(1), THREE_HOURS(3), SIX_HOURS(6) }
enum class ThemeMode { SYSTEM, LIGHT, DARK }
data class UserSettings(
    val languages: Set<String> = setOf("ES"),
    /** Empty means all topics until onboarding is completed. */
    val topicIds: Set<String> = emptySet(),
    val refreshInterval: RefreshInterval = RefreshInterval.THREE_HOURS,
    val hideRead: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val readerFontScale: Float = 1f
) {
    fun validated(): UserSettings {
        val normalized = languages.map { it.trim().uppercase(Locale.ROOT) }.toSet()
        require(normalized.isNotEmpty() && normalized.all { it.matches(Regex("[A-Z]{2,3}")) }) { "Selecciona idiomas válidos" }
        require(topicIds.all { it.isNotBlank() && it.length <= 100 }) { "Temas inválidos" }
        require(readerFontScale.isFinite() && readerFontScale in 0.8f..1.6f) { "Tamaño de lectura inválido" }
        return copy(languages = normalized.toSet(), topicIds = topicIds.toSet())
    }
}
data class UserPreferences(
    val settings: UserSettings = UserSettings(),
    val onboardingCompleted: Boolean = false,
    val lastRefreshAttemptAt: Long? = null,
    /** At least one source returned successfully, including HTTP 304. */
    val lastRefreshSuccessAt: Long? = null
)
