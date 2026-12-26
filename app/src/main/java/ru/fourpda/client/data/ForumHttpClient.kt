package ru.fourpda.client.data

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException
import java.util.concurrent.TimeUnit

class ForumHttpClient {
    // Keep forum session cookies between requests during this app process.
    // Login and encrypted persistent cookie storage will be added separately.
    private val sessionCookieJar = object : CookieJar {
        private val lock = Any()
        private val cookies = LinkedHashMap<String, Cookie>()

        override fun saveFromResponse(url: HttpUrl, newCookies: List<Cookie>) {
            synchronized(lock) {
                val now = System.currentTimeMillis()
                cookies.entries.removeAll { it.value.expiresAt <= now }
                newCookies.forEach { cookie ->
                    val key = "${cookie.name};${cookie.domain};${cookie.path}"
                    if (cookie.expiresAt <= now) cookies.remove(key)
                    else cookies[key] = cookie
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> =
            synchronized(lock) {
                val now = System.currentTimeMillis()
                cookies.entries.removeAll { it.value.expiresAt <= now }
                cookies.values.filter { it.matches(url) }
            }
    }

    private val client = OkHttpClient.Builder()
        .cookieJar(sessionCookieJar)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        // Validate every network hop, including redirects.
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
            .header("Accept-Language", "ru-RU,ru;q=0.9,en;q=0.7")
            .header("Referer", ForumConfig.BASE_URL)
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body ?: error("Сайт вернул пустой ответ")
            if (!response.isSuccessful) {
                val diagnosticTitle = runCatching { Jsoup.parse(body.string()).title() }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                val retryAfter = response.header("Retry-After")
                val details = buildList {
                    add("HTTP ${response.code}")
                    if (diagnosticTitle != null) add("Страница: $diagnosticTitle")
                    if (!retryAfter.isNullOrBlank()) add("Повторить через: $retryAfter")
                }.joinToString(". ")
                if (response.code == 403) {
                    error("$details. Сервер 4PDA отклонил запрос; приложение не обходит ограничения доступа.")
                }
                error("Ошибка загрузки: $details")
            }
            return Jsoup.parse(body.byteStream(), null, response.request.url.toString())
        }
    }

    private companion object {
        const val ALLOWED_HOST = "4pda.to"
    }
}
