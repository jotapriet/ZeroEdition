package com.example.zeroedition.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import com.example.zeroedition.domain.model.*
import com.example.zeroedition.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.*

class DataStoreUserPreferences(private val store: DataStore<Preferences>) : UserPreferencesRepository {
    // IO failures propagate so callers can show an error instead of silently resetting onboarding/settings.
    override val preferences: Flow<UserPreferences> = store.data.map(::decode).distinctUntilChanged()
    override suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        store.edit { values ->
            val previous = decode(values).settings
            val settings = transform(previous).validated()
            if (values[onboarded] == true) require(settings.topicIds.isNotEmpty()) { "Selecciona al menos un tema" }
            write(values, settings)
            if (previous.languages != settings.languages) values.remove(lastAttempt)
        }
    }
    override suspend fun completeOnboarding(settings: UserSettings) {
        val validated = settings.validated()
        require(validated.topicIds.isNotEmpty()) { "Selecciona al menos un tema" }
        store.edit { write(it, validated); it[onboarded] = true; it.remove(lastAttempt) }
    }
    override suspend fun recordRefresh(at: Long, successful: Boolean) {
        require(at >= 0)
        store.edit { it[lastAttempt] = at; if (successful) it[lastSuccess] = at }
    }
    private fun write(p: MutablePreferences, s: UserSettings) {
        p[languages] = s.languages; p[topics] = s.topicIds; p[interval] = s.refreshInterval.name
        p[hideRead] = s.hideRead; p[theme] = s.theme.name; p[dynamic] = s.dynamicColor; p[fontScale] = s.readerFontScale
    }
    private fun decode(p: Preferences): UserPreferences {
        val defaults = UserSettings()
        val langs = p[languages]?.filter { it.matches(Regex("[A-Z]{2,3}")) }?.toSet()?.takeIf { it.isNotEmpty() } ?: defaults.languages
        val scale = p[fontScale]?.takeIf { it.isFinite() }?.coerceIn(0.8f, 1.6f) ?: defaults.readerFontScale
        return UserPreferences(UserSettings(langs, p[topics] ?: emptySet(),
            RefreshInterval.entries.firstOrNull { it.name == p[interval] } ?: defaults.refreshInterval,
            p[hideRead] ?: defaults.hideRead, ThemeMode.entries.firstOrNull { it.name == p[theme] } ?: defaults.theme,
            p[dynamic] ?: defaults.dynamicColor, scale), p[onboarded] ?: false,
            p[lastAttempt]?.takeIf { it >= 0 }, p[lastSuccess]?.takeIf { it >= 0 })
    }
    companion object {
        private val languages = stringSetPreferencesKey("languages")
        private val topics = stringSetPreferencesKey("topics")
        private val interval = stringPreferencesKey("refresh_interval")
        private val hideRead = booleanPreferencesKey("hide_read")
        private val theme = stringPreferencesKey("theme")
        private val dynamic = booleanPreferencesKey("dynamic_color")
        private val fontScale = floatPreferencesKey("reader_font_scale")
        private val onboarded = booleanPreferencesKey("onboarding_completed")
        private val lastAttempt = longPreferencesKey("last_refresh_attempt_at")
        private val lastSuccess = longPreferencesKey("last_refresh_success_at")
    }
}
