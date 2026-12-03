package com.example.zeroedition.data.remote

import com.example.zeroedition.domain.model.Download
import com.example.zeroedition.domain.repository.NewsNetwork
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.SkipCallbackExecutor
import retrofit2.http.*
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

interface NewsHttpService {
    // Streaming bodies must be consumed on OkHttp's worker, never Retrofit's Android main executor.
    @SkipCallbackExecutor @Streaming @GET
    fun get(@Url url: String, @Header("If-None-Match") etag: String?,
        @Header("If-Modified-Since") modified: String?): Call<ResponseBody>
}

class HttpNewsNetwork(private val service: NewsHttpService) : NewsNetwork {
    override suspend fun download(url: String, etag: String?, modified: String?): Download =
        suspendCancellableCoroutine { continuation ->
            val call = service.get(UrlPolicy.requireHttps(url), etag, modified)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback<ResponseBody> {
                override fun onFailure(call: Call<ResponseBody>, error: Throwable) {
                    continuation.resumeWithException(error)
                }
                override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                    try {
                        val finalUrl = response.raw().request.url.toString()
                        UrlPolicy.requireHttps(finalUrl)
                        val bytes = response.body()?.use { body ->
                            if (body.contentLength() > MAX_BYTES) throw IOException("Respuesta demasiado grande")
                            body.byteStream().use { input ->
                                val output = ByteArrayOutputStream()
                                val buffer = ByteArray(8192)
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    if (output.size() + read > MAX_BYTES) throw IOException("Respuesta demasiado grande")
                                    output.write(buffer, 0, read)
                                }
                                output.toByteArray()
                            }
                        } ?: ByteArray(0)
                        response.errorBody()?.close()
                        if (response.code() == 304) {
                            continuation.resume(Download(bytes, finalUrl, response.headers()["ETag"],
                                response.headers()["Last-Modified"], notModified = true))
                        } else {
                            if (!response.isSuccessful) throw IOException("HTTP ${response.code()}")
                            if (bytes.isEmpty()) throw IOException("Respuesta vacía")
                            continuation.resume(Download(bytes, finalUrl, response.headers()["ETag"], response.headers()["Last-Modified"]))
                        }
                    } catch (error: Exception) {
                        response.body()?.close()
                        response.errorBody()?.close()
                        continuation.resumeWithException(error)
                    }
                }
            })
        }

    companion object {
        const val MAX_BYTES = 4 * 1024 * 1024
        fun createClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS).callTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false).followSslRedirects(false)
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder()
                    .header("User-Agent", "ZeroEdition/1.0 (personal RSS reader)")
                    .header("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml, text/html;q=0.8")
                    .build())
            }
            .addNetworkInterceptor { chain ->
                UrlPolicy.requireHttps(chain.request().url.toString())
                val response = chain.proceed(chain.request())
                // Retrofit buffers error bodies even with @Streaming. Discard them before conversion.
                if (!response.isSuccessful) {
                    response.body?.close()
                    response.newBuilder().removeHeader("Content-Encoding").removeHeader("Transfer-Encoding")
                        .header("Content-Length", "0").body(ByteArray(0).toResponseBody()).build()
                } else response
            }.build()
        fun createService(client: OkHttpClient): NewsHttpService = Retrofit.Builder()
            .baseUrl("https://localhost/").client(client).build().create(NewsHttpService::class.java)
    }
}
