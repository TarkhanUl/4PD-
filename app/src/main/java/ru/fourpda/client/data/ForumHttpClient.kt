package ru.fourpda.client.data

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException
import java.util.concurrent.TimeUnit

class ForumHttpClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        // Проверяем каждый сетевой переход, включая redirects.
        .addNetworkInterceptor { chain ->
            val requestUrl = chain.request().url
            if (!requestUrl.isHttps || requestUrl.host != ALLOWED_HOST) {
                throw IOException("Разрешены только HTTPS-страницы официального сайта 4PDA")
            }
            chain.proceed(chain.request())
        }
        .build()

    fun getDocument(path: String): Document {
        val rawUrl = if (path.startsWith("https://", ignoreCase = true)) path
        else ForumConfig.BASE_URL.trimEnd('/') + "/" + path.trimStart('/')

        val requestUrl: HttpUrl = rawUrl.toHttpUrlOrNull()
            ?: error("Некорректный адрес страницы")
        require(requestUrl.isHttps && requestUrl.host == ALLOWED_HOST) {
            "Разрешены только HTTPS-страницы официального сайта 4PDA"
        }

        val request = Request.Builder()
            .url(requestUrl)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36 4PDA-Android/0.2"
            )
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

    private companion object {
        const val ALLOWED_HOST = "4pda.to"
    }
}
