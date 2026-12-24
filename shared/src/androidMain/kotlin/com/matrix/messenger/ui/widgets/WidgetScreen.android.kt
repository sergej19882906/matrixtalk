package com.matrix.messenger.ui.widgets

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.matrix.messenger.data.widget.WIDGET_API_VERSIONS
import com.matrix.messenger.data.widget.parseWidgetMessage
import com.matrix.messenger.data.widget.widgetReply
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The widget API bridge: the page posts MSC1236 messages to its own window, the
 * injected listener forwards them to [AndroidWidgetBridge], and the client
 * answers `supported_api_versions`. Only HTTPS widget pages are loaded.
 */
private const val WIDGET_BRIDGE_JS = """
(function() {
  if (window.__matrixTalkBridgeInstalled) return;
  window.__matrixTalkBridgeInstalled = true;
  window.addEventListener('message', function(event) {
    try {
      var data = event.data;
      if (typeof data === 'string') {
        AndroidWidgetBridge.postMessage(data);
      } else if (data && typeof data === 'object') {
        AndroidWidgetBridge.postMessage(JSON.stringify(data));
      }
    } catch (e) {}
  });
})();
"""

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun EmbeddedWidget(
    url: String,
    title: String,
    onBack: () -> Unit,
) {
    val target = remember(url) { Uri.parse(url) }
    val trusted = target.scheme == "https" && !target.host.isNullOrBlank()
    val holder = remember { arrayOfNulls<WebView>(1) }

    DisposableEffect(url) {
        onDispose {
            holder[0]?.apply {
                stopLoading()
                webChromeClient = null
                removeJavascriptInterface("AndroidWidgetBridge")
                destroy()
            }
            holder[0] = null
        }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(title) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                }
            },
        )
    }) { padding ->
        AndroidView(
            modifier = Modifier.fillMaxSize().padding(padding),
            factory = { ctx ->
                WebView(ctx).apply {
                    holder[0] = this
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    addJavascriptInterface(
                        AndroidWidgetBridge { raw -> handleWidgetMessage(this, raw) },
                        "AndroidWidgetBridge",
                    )
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                            super.onPageStarted(view, url, favicon)
                            view.evaluateJavascript(WIDGET_BRIDGE_JS, null)
                        }

                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val uri = request.url
                            return !(uri.scheme == "https" && !uri.host.isNullOrBlank())
                        }
                    }
                    if (trusted) loadUrl(url)
                }
            },
        )
    }
}

private fun handleWidgetMessage(webView: WebView, raw: String) {
    val message = parseWidgetMessage(raw) ?: return
    if (message.api != "fromWidget") return
    val widgetId = message.widgetId ?: return
    val data: JsonObject = when (message.action) {
        "supported_api_versions" -> buildJsonObject {
            put("supported_versions", JsonArray(WIDGET_API_VERSIONS.map { JsonPrimitive(it) }))
        }
        "get_widget_config" -> buildJsonObject {
            put("supported_api_versions", JsonArray(WIDGET_API_VERSIONS.map { JsonPrimitive(it) }))
        }
        else -> JsonObject(emptyMap())
    }
    val reply = widgetReply(message, widgetId, data).toString()
    webView.post {
        webView.evaluateJavascript("window.postMessage($reply, '*');", null)
    }
}

private class AndroidWidgetBridge(private val onMessage: (String) -> Unit) {
    @JavascriptInterface
    fun postMessage(raw: String?) {
        if (!raw.isNullOrBlank()) onMessage(raw)
    }
}
