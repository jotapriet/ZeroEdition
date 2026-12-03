package com.example.zeroedition.data.update

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*
import java.io.IOException
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class UpdateTransport {
    private val client = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS).callTimeout(120, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false).followSslRedirects(false)
        .addNetworkInterceptor { chain ->
            val url = chain.request().url
            if (!url.isHttps || url.username.isNotEmpty() || url.password.isNotEmpty() || url.host !in setOf(
                "api.github.com", "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com"))
                throw IOException("El servidor de actualización no es válido")
            chain.proceed(chain.request())
        }.build()

    suspend fun <T> read(url: String, consume: (Response) -> T): T = suspendCancellableCoroutine { continuation ->
        val request = Request.Builder().url(url).header("User-Agent", "ZeroEdition updater")
            .header("Accept", if (url.startsWith("https://api.github.com/")) "application/vnd.github+json" else "application/octet-stream")
            .header("X-GitHub-Api-Version", "2022-11-28").build()
        val call = client.newCall(request)
        if (url.startsWith("https://api.github.com/") || url.endsWith(".json")) call.timeout().timeout(20, TimeUnit.SECONDS)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { if (continuation.isActive) continuation.resumeWithException(e) }
            override fun onResponse(call: Call, response: Response) {
                try { response.use { if (continuation.isActive) continuation.resume(consume(it)) } }
                catch (error: Exception) { if (continuation.isActive) continuation.resumeWithException(error) }
            }
        })
    }

    suspend fun json(url: String): String? = read(url) { response ->
        if (response.code == 404 && url == GitHubReleaseParser.API_URL) null else {
            requireSuccess(response)
            val body = response.body ?: throw IOException("Respuesta vacía de GitHub")
            body.byteStream().use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(output.size() + count <= 1024 * 1024) { "Los metadatos de actualización son demasiado grandes" }
                    output.write(buffer, 0, count)
                }
                output.toString("UTF-8")
            }
        }
    }

    fun requireSuccess(response: Response) {
        if (!response.isSuccessful) throw IOException(when (response.code) {
            403, 429 -> "GitHub ha limitado las consultas. Inténtalo más tarde"
            else -> "GitHub respondió con HTTP ${response.code}"
        })
    }
}
