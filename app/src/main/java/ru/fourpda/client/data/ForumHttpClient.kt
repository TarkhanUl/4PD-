package ru.fourpda.client.data

import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class ForumHttpClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun get(path: String): String {
        val url = ForumConfig.BASE_URL.trimEnd('/') + "/" + path.trimStart('/')
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "4PDA-Android/0.1")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            return response.body?.string().orEmpty()
        }
    }
}
