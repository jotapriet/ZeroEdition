package com.example.zeroedition.data.update

import android.content.Context
import com.example.zeroedition.domain.model.AppUpdate
import com.example.zeroedition.domain.repository.AppUpdates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

class GitHubAppUpdates(private val context: Context, private val transport: UpdateTransport,
    private val verifier: ApkVerifier) : AppUpdates {
    override suspend fun latest(): AppUpdate? = withContext(Dispatchers.IO) {
        val text = transport.json(GitHubReleaseParser.API_URL) ?: return@withContext null
        val release = GitHubReleaseParser.parseRelease(text)
        val manifest = GitHubReleaseParser.manifestAsset(release)?.let { transport.json(GitHubReleaseParser.assetUrl(it)) }
        GitHubReleaseParser.parse(release, manifest)
    }

    override suspend fun download(update: AppUpdate, onProgress: (Int) -> Unit): String = withContext(Dispatchers.IO) {
        require(update.sha256.matches(Regex("[a-fA-F0-9]{64}")) && update.size in 1..GitHubReleaseParser.MAX_APK_BYTES)
        val directory = File(context.cacheDir, "updates").apply { check(isDirectory || mkdirs()) }
        // Only this dedicated private cache directory contains updater-owned files.
        directory.listFiles()?.filter { it.isFile }?.forEach { it.delete() }
        val partial = File(directory, "download.part")
        val ready = File(directory, "${update.sha256}.apk")
        var completed = false
        try {
            transport.read(update.apkUrl) { response ->
                transport.requireSuccess(response)
                val body = response.body ?: throw IOException("La descarga está vacía")
                if (body.contentLength() > update.size) throw IOException("El tamaño descargado no coincide con el publicado")
                body.byteStream().use { input -> partial.outputStream().use { output ->
                    val buffer = ByteArray(32768)
                    var total = 0L
                    var lastProgress = -1
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= update.size) { "El tamaño descargado supera el publicado" }
                        output.write(buffer, 0, count)
                        val progress = (total * 100 / update.size).toInt().coerceIn(0, 100)
                        if (progress != lastProgress) { onProgress(progress); lastProgress = progress }
                    }
                } }
            }
            verifier.verify(partial, update)
            check(partial.renameTo(ready)) { "No se pudo preparar la actualización para instalar" }
            completed = true
            ready.absolutePath
        } finally {
            partial.delete()
            if (!completed) ready.delete()
        }
    }
}
