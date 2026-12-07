package com.lou.devinci.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object Http {
    fun get(url: String): String = request(url, null)

    fun postForm(url: String, form: Map<String, String>): String =
        request(url, form.entries.joinToString("&") { enc(it.key) + "=" + enc(it.value) })

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun request(url: String, body: String?): String {
        // webcal:// est le nom "abonnement" du même lien https://
        val real = url.replaceFirst(Regex("^webcals?://", RegexOption.IGNORE_CASE), "https://")
        val c = URL(real).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "DevinciPlus/0.1 (Android)")
        if (body != null) {
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        try {
            val code = c.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}
