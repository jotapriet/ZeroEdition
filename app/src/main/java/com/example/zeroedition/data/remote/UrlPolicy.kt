package com.example.zeroedition.data.remote

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object UrlPolicy {
    /** Legacy feed permalinks may advertise HTTP even when the article supports HTTPS. */
    fun resolveFeedArticle(value: String?, base: String): String? {
        if (value.isNullOrBlank()) return null
        val url = base.toHttpUrlOrNull()?.resolve(value.trim()) ?: return null
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) return null
        val secure = if (url.scheme == "http") url.newBuilder().scheme("https").build() else url
        return resolve(secure.toString(), base)
    }
    /** Only HTTPS, no embedded credentials. Resolve article/image relative URLs against the document. */
    fun resolve(value: String?, base: String): String? {
        if (value.isNullOrBlank()) return null
        val url = base.toHttpUrlOrNull()?.resolve(value.trim()) ?: return null
        if (!url.isHttps || url.username.isNotEmpty() || url.password.isNotEmpty()) return null
        return url.newBuilder().fragment(null).build().toString()
    }
    fun requireHttps(value: String): String = resolve(value, value)
        ?: throw IllegalArgumentException("Se necesita una URL HTTPS válida sin credenciales")
    fun canonical(value: String): String {
        val url = requireHttps(value).toHttpUrlOrNull()!!
        val builder = url.newBuilder()
        url.queryParameterNames.filter {
            it.startsWith("utm_", ignoreCase = true) || it.lowercase() in setOf("fbclid", "gclid", "mc_cid", "mc_eid")
        }.forEach { builder.removeAllQueryParameters(it) }
        return builder.build().toString()
    }
}
