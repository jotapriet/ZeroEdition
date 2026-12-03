package com.example.zeroedition.data.update

import com.example.zeroedition.domain.model.AppUpdate

data class ApkIdentity(val packageName: String, val code: Long, val name: String?, val minSdk: Int,
    val signers: Set<String>, val history: Set<String>, val multipleSigners: Boolean)

fun requireCompatibleUpdate(current: ApkIdentity, incoming: ApkIdentity, update: AppUpdate, deviceSdk: Int) {
    require(incoming.packageName == current.packageName) { "La APK pertenece a otra aplicación" }
    require(incoming.code > current.code) { "La APK publicada no es más reciente que tu instalación" }
    update.versionCode?.let { require(incoming.code == it && incoming.name == update.versionName) { "La versión de la APK no coincide con la publicada" } }
    require(incoming.minSdk <= deviceSdk) { "La actualización requiere una versión de Android más reciente" }
    val compatible = if (current.multipleSigners || incoming.multipleSigners)
        current.signers.isNotEmpty() && current.signers == incoming.signers
    else current.signers.isNotEmpty() && incoming.history.containsAll(current.signers)
    require(compatible) { "La firma de esta instalación es distinta de la APK pública. No se puede actualizar conservando los datos entre firmas diferentes" }
}
