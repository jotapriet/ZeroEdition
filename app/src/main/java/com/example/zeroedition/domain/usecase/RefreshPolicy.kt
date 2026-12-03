package com.example.zeroedition.domain.usecase

import com.example.zeroedition.domain.model.*

object RefreshPolicy {
    fun isDue(preferences: UserPreferences, now: Long): Boolean {
        if (!preferences.onboardingCompleted) return false
        val last = preferences.lastRefreshAttemptAt ?: return true
        // A restored backup or a corrected clock must not suppress refresh indefinitely.
        if (now < last) return true
        return now - last >= preferences.settings.refreshInterval.hours * 3600000L
    }
}
