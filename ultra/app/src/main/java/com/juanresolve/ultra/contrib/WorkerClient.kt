package com.juanresolve.ultra.contrib

import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/** Cliente del Worker para la red de contribución (PLAN-ULTRA §6). */
object WorkerClient {

    const val API = "https://juanresolve.juandiscordrpc.workers.dev"

    fun post(path: String, body: JSONObject): JSONObject? {
        return try {
            val conn = URL(API + path).openConnection() as HttpURLConnection
            conn.connectTimeout = 5000
            conn.readTimeout = 8000
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
            val code = conn.responseCode
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            conn.disconnect()
            if (text.isEmpty()) null else JSONObject(text)
        } catch (e: Exception) {
            null
        }
    }

    fun get(path: String): JSONObject? {
        return try {
            val conn = URL(API + path).openConnection() as HttpURLConnection
            conn.connectTimeout = 5000
            conn.readTimeout = 8000
            conn.requestMethod = "GET"
            val code = conn.responseCode
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            conn.disconnect()
            if (text.isEmpty()) null else JSONObject(text)
        } catch (e: Exception) {
            null
        }
    }
}
