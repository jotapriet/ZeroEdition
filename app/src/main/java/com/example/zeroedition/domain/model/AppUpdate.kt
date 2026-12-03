package com.example.zeroedition.domain.model

data class InstalledApp(val versionCode: Long, val versionName: String)

data class AppUpdate(val versionName: String, val versionCode: Long?, val notes: String,
    val apkUrl: String, val size: Long, val sha256: String, val releaseUrl: String)

/** GitHub tags are a fallback for older releases without update.json. */
fun AppUpdate.isNewerThan(installed: InstalledApp): Boolean {
    versionCode?.let { return it > installed.versionCode }
    fun parts(value: String): List<Long> {
        require(value.matches(Regex("[vV]?[0-9]+(?:\\.[0-9]+){0,3}"))) { "La versión publicada no tiene un formato compatible" }
        return value.removePrefix("v").removePrefix("V").split('.').map { it.toLong() }.let { it + List(4 - it.size) { 0L } }
    }
    return parts(versionName).zip(parts(installed.versionName)).firstOrNull { it.first != it.second }
        ?.let { it.first > it.second } ?: false
}
