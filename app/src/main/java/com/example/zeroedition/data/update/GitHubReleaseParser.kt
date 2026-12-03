package com.example.zeroedition.data.update

import com.example.zeroedition.domain.model.AppUpdate
import kotlinx.serialization.json.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Only this public repository is an update source; no account or access token is required. */
object GitHubReleaseParser {
    const val REPOSITORY = "jotapriet/ZeroEdition"
    const val API_URL = "https://api.github.com/repos/$REPOSITORY/releases/latest"
    const val MAX_APK_BYTES = 128L * 1024 * 1024
    private val json = Json { ignoreUnknownKeys = true }
    fun parseRelease(text: String): JsonObject = json.parseToJsonElement(text).jsonObject
    fun assetUrl(asset: JsonObject): String = asset.getValue("browser_download_url").jsonPrimitive.content.also {
        val url = it.toHttpUrlOrNull()
        require(url != null && url.isHttps && url.host == "github.com" && url.username.isEmpty() && url.password.isEmpty() &&
            url.encodedPath.startsWith("/$REPOSITORY/releases/download/")) { "La descarga no pertenece al repositorio de Zero Edition" }
    }
    fun manifestAsset(release: JsonObject): JsonObject? = release["assets"]?.jsonArray
        ?.map { it.jsonObject }?.firstOrNull { it["name"]?.jsonPrimitive?.content == "update.json" }

    fun parse(release: JsonObject, manifestText: String? = null): AppUpdate? {
        if (release["draft"]?.jsonPrimitive?.booleanOrNull == true || release["prerelease"]?.jsonPrimitive?.booleanOrNull == true) return null
        val assets = release["assets"]?.jsonArray?.map { it.jsonObject }.orEmpty()
        val apk = assets.firstOrNull { it["name"]?.jsonPrimitive?.content == "ZeroEdition.apk" } ?: return null
        val url = assetUrl(apk)
        val size = apk["size"]?.jsonPrimitive?.longOrNull ?: error("La APK publicada no indica su tamaño")
        require(size in 1..MAX_APK_BYTES) { "El tamaño de la actualización no es válido" }
        val manifest = manifestText?.let { json.parseToJsonElement(it).jsonObject }
        if (manifest != null) {
            require(manifest["packageName"]?.jsonPrimitive?.content == "com.example.zeroedition" &&
                manifest["assetName"]?.jsonPrimitive?.content == "ZeroEdition.apk") { "El manifiesto no corresponde a esta aplicación" }
        }
        val apiDigest = apk["digest"]?.jsonPrimitive?.contentOrNull?.removePrefix("sha256:")
            ?.takeIf { it.matches(Regex("[a-fA-F0-9]{64}")) }
        val manifestDigest = manifest?.get("sha256")?.jsonPrimitive?.content
        if (apiDigest != null && manifestDigest != null) require(apiDigest.equals(manifestDigest, true)) { "Las sumas de verificación publicadas no coinciden" }
        val digest = apiDigest ?: manifestDigest ?: error("La release no incluye una suma SHA-256 verificable")
        require(digest.matches(Regex("[a-fA-F0-9]{64}"))) { "La suma SHA-256 no es válida" }
        val code = manifest?.get("versionCode")?.jsonPrimitive?.longOrNull
        if (manifest != null) require(code != null && code > 0) { "La versión de la APK no es válida" }
        val tag = release.getValue("tag_name").jsonPrimitive.content
        val name = manifest?.get("versionName")?.jsonPrimitive?.content ?: tag.removePrefix("v").removePrefix("V")
        require(name.isNotBlank() && name.length <= 100) { "La versión publicada no es válida" }
        return AppUpdate(name, code, release["body"]?.jsonPrimitive?.contentOrNull.orEmpty().take(20000),
            url, size, digest.lowercase(), "https://github.com/$REPOSITORY/releases/tag/${tag.toHttpUrlPathSegment()}")
    }
    private fun String.toHttpUrlPathSegment(): String = okhttp3.HttpUrl.Builder().scheme("https").host("github.com")
        .addPathSegment(this).build().encodedPath.removePrefix("/")
}
