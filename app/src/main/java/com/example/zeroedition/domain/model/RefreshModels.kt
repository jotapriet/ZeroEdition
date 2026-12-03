package com.example.zeroedition.domain.model

enum class RefreshReason { ONBOARDING_REQUIRED, NOT_DUE, COMPLETED, FAILED }
data class RefreshResult(val reason: RefreshReason, val sync: SyncReport? = null,
    val maintenance: MaintenanceReport? = null, val errors: List<String> = emptyList())
data class RefreshState(val running: Boolean = false, val lastResult: RefreshResult? = null)
