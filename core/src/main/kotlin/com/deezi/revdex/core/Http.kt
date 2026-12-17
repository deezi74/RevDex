package com.deezi.revdex.core

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** A non-2xx reply; the body is kept for error mapping but never shown raw to the user. */
class HttpError(val code: Int, val body: String) : IOException("HTTP $code")

internal object Http {
    fun get(url: String, timeoutMs: Int = 15_000, headers: Map<String, String> = emptyMap()): String =
        request("GET", url, null, headers, timeoutMs)

    fun postJson(url: String, body: String, headers: Map<String, String>, timeoutMs: Int = 60_000): String =
        request("POST", url, body, headers + ("Content-Type" to "application/json"), timeoutMs)

    private fun request(method: String, url: String, body: String?, headers: Map<String, String>, timeoutMs: Int): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "RevDex-Android")
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            if (body != null) {
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw HttpError(code, text.take(2000))
            return text
        } finally {
            conn.disconnect()
        }
    }
}
