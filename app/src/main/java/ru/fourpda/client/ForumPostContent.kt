package ru.fourpda.client

import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
internal fun ForumPostContent(html: String, modifier: Modifier = Modifier) {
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
                    ): Boolean = true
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
                       font-size: 16px; line-height: 1.5; margin: 0; overflow-wrap: anywhere; }
                img { max-width: 100%; height: auto; }
                table { border-collapse: collapse; max-width: 100%; display: block; overflow-x: auto; }
                td, th { border: 1px solid #777; padding: 5px; }
                blockquote { margin: 8px 0; padding: 8px 12px; border-left: 3px solid #64b5f6;
                             background: rgba(128,128,128,.12); }
                pre, code { white-space: pre-wrap; overflow-wrap: anywhere; }
                a { color: #90caf9; }
                </style></head><body>$html</body></html>
            """.trimIndent()
            webView.loadDataWithBaseURL("https://4pda.to/", styled, "text/html", "UTF-8", null)
        }
    )
}
