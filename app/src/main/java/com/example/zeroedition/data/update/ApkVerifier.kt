package com.example.zeroedition.data.update

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.PackageInfo
import android.os.Build
import com.example.zeroedition.domain.model.AppUpdate
import com.example.zeroedition.domain.model.InstalledApp
import java.io.File
import java.security.MessageDigest

class ApkVerifier(private val context: Context) {
    @Suppress("DEPRECATION")
    fun installed(): InstalledApp = context.packageManager.getPackageInfo(context.packageName, 0)
        .let { InstalledApp(it.longVersionCode, it.versionName ?: it.longVersionCode.toString()) }

    @Suppress("DEPRECATION")
    fun verify(file: File, update: AppUpdate) {
        require(file.length() == update.size) { "La descarga de la APK está incompleta" }
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) }
        }
        require(digest.digest().joinToString("") { "%02x".format(it) }.equals(update.sha256, true)) { "La APK descargada no coincide con su SHA-256" }
        val manager = context.packageManager
        val apk = manager.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
            ?: error("El archivo descargado no es una APK válida")
        val current = manager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        requireCompatibleUpdate(current.identity(), apk.identity(), update, Build.VERSION.SDK_INT)
    }

    private fun PackageInfo.identity(): ApkIdentity {
        val info = signingInfo ?: error("No se pudo comprobar la firma de la APK")
        return ApkIdentity(packageName, longVersionCode, versionName, applicationInfo?.minSdkVersion ?: Int.MAX_VALUE,
            info.apkContentsSigners.map { it.toCharsString() }.toSet(),
            info.signingCertificateHistory?.map { it.toCharsString() }?.toSet().orEmpty(), info.hasMultipleSigners())
    }
}
