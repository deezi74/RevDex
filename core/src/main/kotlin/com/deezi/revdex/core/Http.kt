package com.deezi.revdex.core

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

internal object Http {
    fun get(url: String, timeoutMs: Int = 15_000): String = request("GET", url, null, emptyMap(), timeoutMs)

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
            if (code !in 200..299) throw IOException("HTTP $code: ${text.take(300)}")
            return text
        } finally {
            conn.disconnect()
        }
    }
}
