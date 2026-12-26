package ru.fourpda.client.data

import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.util.concurrent.TimeUnit

class ForumHttpClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun getDocument(path: String): Document {
        val url = if (path.startsWith("http")) path
        else ForumConfig.BASE_URL.trimEnd('/') + "/" + path.trimStart('/')

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36 4PDA-Android/0.2")
            .header("Accept", "text/html,application/xhtml+xml")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Ошибка загрузки: HTTP ${response.code}")
            val body = response.body ?: error("Сайт вернул пустой ответ")
            // Jsoup определяет кодировку по HTTP-заголовку и meta charset страницы.
            return Jsoup.parse(body.byteStream(), null, response.request.url.toString())
        }
    }
}
