package ru.fourpda.client

import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
internal fun ForumPostContent(html: String, modifier: Modifier = Modifier, onLinkClick: (String) -> Unit = {}) {
    val currentOnLinkClick = rememberUpdatedState(onLinkClick)
    AndroidView(
        modifier = modifier.fillMaxWidth().heightIn(min = 36.dp, max = 1600.dp),
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(AndroidColor.TRANSPARENT)
                settings.javaScriptEnabled = false
                settings.domStorageEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.setSupportZoom(false)
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val targetUri = request?.url
                        val host = targetUri?.host?.lowercase().orEmpty()
                        if (targetUri?.scheme == "https" && (host == "4pda.to" || host.endsWith(".4pda.to"))) {
                            currentOnLinkClick.value(targetUri.toString())
                        }
                        return true
                    }
                }
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
        },
        update = { webView ->
            val styled = """
                <html><head><meta name="viewport" content="width=device-width, initial-scale=1">
                <style>
                body { color: #e6e6e6; background: transparent; font-family: sans-serif;
                       font-size: 16px; line-height: 1.55; margin: 0; overflow-wrap: anywhere; }
                img, video { max-width: 100%; height: auto; border-radius: 6px; }
                table { border-collapse: collapse; max-width: 100%; display: block; overflow-x: auto; }
                td, th { border: 1px solid #777; padding: 6px; }
                blockquote { margin: 10px 0; padding: 10px 12px; border-left: 3px solid #64b5f6;
                             background: rgba(128,128,128,.12); border-radius: 0 6px 6px 0; }
                pre, code { white-space: pre-wrap; overflow-wrap: anywhere; }
                pre { padding: 10px; border-radius: 6px; background: rgba(128,128,128,.16); }
                hr { border: 0; border-top: 1px solid #777; margin: 14px 0; }
                a { color: #90caf9; }
                iframe, object, embed { max-width: 100%; }
                </style></head><body>$html</body></html>
            """.trimIndent()
            webView.loadDataWithBaseURL("https://4pda.to/", styled, "text/html", "UTF-8", null)
        }
    )
}
