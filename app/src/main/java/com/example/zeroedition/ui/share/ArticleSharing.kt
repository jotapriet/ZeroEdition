package com.example.zeroedition.ui.share

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent

fun articleShareIntent(title: String, url: String): Intent = Intent.createChooser(
    Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "$title\n$url")
    }, "Compartir noticia")

fun shareArticle(context: Context, title: String, url: String, onError: (String) -> Unit) {
    try { context.startActivity(articleShareIntent(title, url)) }
    catch (_: ActivityNotFoundException) { onError("No hay aplicaciones para compartir") }
    catch (_: SecurityException) { onError("No se pudo abrir el menú para compartir") }
}
