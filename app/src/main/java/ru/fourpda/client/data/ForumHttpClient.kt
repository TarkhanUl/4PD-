package ru.fourpda.client.data

import android.webkit.CookieManager
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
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
        // Reuse the authenticated WebView session for native requests.
        .addInterceptor { chain ->
            val original = chain.request()
            val cookieHeader = runCatching {
                CookieManager.getInstance().getCookie(original.url.toString())
            }.getOrNull()
            val request = if (cookieHeader.isNullOrBlank()) original else {
                original.newBuilder().header("Cookie", cookieHeader).build()
            }
            val response = chain.proceed(request)
            response.headers("Set-Cookie").forEach { cookie ->
                runCatching { CookieManager.getInstance().setCookie(original.url.toString(), cookie) }
            }
            runCatching { CookieManager.getInstance().flush() }
            response
        }
        // Validate every network hop, including redirects.
        .addNetworkInterceptor { chain ->
            val requestUrl = chain.request().url
            if (!requestUrl.isHttps || !isAllowedHost(requestUrl.host)) {
                throw IOException("Разрешены только HTTPS-страницы официального сайта 4PDA")
            }
            chain.proceed(chain.request())
        }
        .build()

    fun getDocument(path: String): Document {
        val requestUrl = resolveUrl(path)
        val request = baseRequest(requestUrl).get().build()
        val result = execute(request)
        return Jsoup.parse(result.second, result.first)
    }

    fun getText(path: String, xhr: Boolean = false): String {
        val requestUrl = resolveUrl(path)
        val builder = baseRequest(requestUrl)
        if (xhr) builder.header("X-Requested-With", "XMLHttpRequest")
        return execute(builder.get().build()).second
    }

    fun postForm(path: String, fields: Map<String, String>, xhr: Boolean = false): String {
        val requestUrl = resolveUrl(path)
        val form = FormBody.Builder().apply {
            fields.forEach { (key, value) -> add(key, value) }
        }.build()
        val builder = baseRequest(requestUrl).post(form)
        if (xhr) builder.header("X-Requested-With", "XMLHttpRequest")
        return execute(builder.build()).second
    }

    private fun baseRequest(url: HttpUrl): Request.Builder = Request.Builder()
        .url(url)
        .header(
            "User-Agent",
            "Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36 4PDA-Android/0.3"
        )
        .header("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
        .header("Accept-Language", "ru-RU,ru;q=0.9,en;q=0.7")
        .header("Referer", ForumConfig.BASE_URL)

    private fun execute(request: Request): Pair<String, String> {
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val diagnosticTitle = runCatching { Jsoup.parse(body).title() }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                val retryAfter = response.header("Retry-After")
                val details = buildList {
                    add("HTTP " + response.code)
                    if (diagnosticTitle != null) add("Страница: " + diagnosticTitle)
                    if (!retryAfter.isNullOrBlank()) add("Повторить через: " + retryAfter)
                }.joinToString(". ")
                if (response.code == 403) {
                    error(details + ". Сервер 4PDA отклонил запрос; приложение не обходит ограничения доступа.")
                }
                error("Ошибка загрузки: " + details)
            }
            val finalUrl = response.request.url.toString()
            val lower = body.lowercase()
            check(!lower.contains("checking your browser") && !lower.contains("verify you are human")) {
                "Сайт показал проверочную страницу. Приложение не обходит ограничения доступа. Повторите попытку позже."
            }
            return finalUrl to body
        }
    }

    private fun resolveUrl(path: String): HttpUrl {
        val rawUrl = if (path.startsWith("https://", ignoreCase = true)) path
        else ForumConfig.BASE_URL.trimEnd('/') + "/" + path.trimStart('/')
        val requestUrl = rawUrl.toHttpUrlOrNull() ?: error("Некорректный адрес страницы")
        require(requestUrl.isHttps && isAllowedHost(requestUrl.host)) {
            "Разрешены только HTTPS-страницы официального сайта 4PDA"
        }
        return requestUrl
    }

    private fun isAllowedHost(host: String): Boolean =
        host == ALLOWED_HOST || host.endsWith("." + ALLOWED_HOST)

    private companion object {
        const val ALLOWED_HOST = "4pda.to"
    }
}