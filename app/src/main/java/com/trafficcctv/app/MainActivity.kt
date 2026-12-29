package com.trafficcctv.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

class MainActivity : Activity() {

    private lateinit var webView: WebView
    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    companion object {
        private const val APP_HOST = "appassets.local"
        private const val START_URL = "https://$APP_HOST/index.html"
        private const val PROXY_PATH = "/__proxy"
        private const val REQ_FILE_CHOOSER = 1001
        private const val REQ_LOCATION = 1002
        private const val DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    }

    private val permissiveSslContext: SSLContext by lazy {
        val trustAll = arrayOf<TrustManager>(
            object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
        )
        SSLContext.getInstance("TLS").apply {
            init(null, trustAll, SecureRandom())
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.parseColor("#0b1120")
        window.navigationBarColor = Color.parseColor("#0b1120")

        webView = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#0b1120"))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                allowFileAccess = true
                allowContentAccess = true
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                cacheMode = WebSettings.LOAD_DEFAULT
                builtInZoomControls = false
                displayZoomControls = false
                setSupportZoom(false)
                userAgentString = DEFAULT_UA
            }

            addJavascriptInterface(NativeBridge(), "TrafficApkBridge")

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val req = request ?: return null
                    val uri = req.url ?: return null
                    if (uri.host != APP_HOST) return null

                    val path = uri.path ?: "/"
                    if (path == PROXY_PATH) {
                        if (req.method.equals("OPTIONS", ignoreCase = true)) {
                            return corsEmptyResponse(204, "No Content")
                        }
                        val targetUrl = uri.getQueryParameter("url")
                        if (targetUrl.isNullOrBlank()) {
                            return textResponse(400, "Bad Request", "Missing url parameter")
                        }
                        return proxyRequest(targetUrl)
                    }

                    val assetPath = if (path == "/" || path.isEmpty()) "index.html" else path.removePrefix("/")
                    return serveAsset(assetPath)
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri = request?.url ?: return false
                    if (uri.host == APP_HOST) return false
                    return try {
                        val intent = Intent(Intent.ACTION_VIEW, uri)
                        startActivity(intent)
                        true
                    } catch (_: Exception) {
                        false
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?
                ): Boolean {
                    view?.reload()
                    return true
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    this@MainActivity.filePathCallback?.onReceiveValue(null)
                    this@MainActivity.filePathCallback = filePathCallback
                    return try {
                        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "*/*"
                            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/xml", "application/xml", "text/plain"))
                        }
                        startActivityForResult(Intent.createChooser(intent, "選擇 CCTV JSON / XML"), REQ_FILE_CHOOSER)
                        true
                    } catch (_: Exception) {
                        this@MainActivity.filePathCallback = null
                        false
                    }
                }

                override fun onGeolocationPermissionsShowPrompt(
                    origin: String?,
                    callback: GeolocationPermissions.Callback?
                ) {
                    callback?.invoke(origin, true, false)
                }
            }
        }

        val container = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#0b1120"))
            setOnApplyWindowInsetsListener { v, insets ->
                @Suppress("DEPRECATION")
                val top = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                val bottom = insets.systemWindowInsetBottom
                @Suppress("DEPRECATION")
                val left = insets.systemWindowInsetLeft
                @Suppress("DEPRECATION")
                val right = insets.systemWindowInsetRight
                v.setPadding(left, top, right, bottom)
                insets
            }
            addView(
                webView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }

        setContentView(container)
        webView.loadUrl(START_URL)
    }

    private fun serveAsset(assetPath: String): WebResourceResponse {
        return try {
            val stream = assets.open(assetPath)
            val mime = when {
                assetPath.endsWith(".html", true) -> "text/html"
                assetPath.endsWith(".js", true) -> "application/javascript"
                assetPath.endsWith(".css", true) -> "text/css"
                assetPath.endsWith(".json", true) -> "application/json"
                assetPath.endsWith(".svg", true) -> "image/svg+xml"
                assetPath.endsWith(".png", true) -> "image/png"
                else -> "application/octet-stream"
            }
            WebResourceResponse(mime, "UTF-8", stream)
        } catch (_: Exception) {
            textResponse(404, "Not Found", "Asset not found: $assetPath")
        }
    }

    private fun proxyRequest(rawUrl: String): WebResourceResponse {
        val scheme = try {
            Uri.parse(rawUrl).scheme?.lowercase()
        } catch (_: Exception) {
            null
        }
        if (scheme != "http" && scheme != "https") {
            return textResponse(400, "Bad Request", "Unsupported scheme")
        }

        return try {
            executeProxy(rawUrl, allowInsecureTls = false)
        } catch (_: SSLException) {
            try {
                executeProxy(rawUrl, allowInsecureTls = true)
            } catch (e: Exception) {
                textResponse(502, "Bad Gateway", "TLS Proxy error: ${e.message}")
            }
        } catch (e: Exception) {
            textResponse(502, "Bad Gateway", "Proxy error: ${e.message}")
        }
    }

    private fun executeProxy(rawUrl: String, allowInsecureTls: Boolean): WebResourceResponse {
        var currentUrl = rawUrl
        var redirects = 0
        var conn: HttpURLConnection

        while (true) {
            conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 10000
                readTimeout = 15000
                requestMethod = "GET"
                setRequestProperty("User-Agent", DEFAULT_UA)
                setRequestProperty("Accept", "*/*")
                setRequestProperty("Connection", "close")
            }

            if (allowInsecureTls && conn is HttpsURLConnection) {
                conn.sslSocketFactory = permissiveSslContext.socketFactory
                conn.setHostnameVerifier { _, _ -> true }
            }

            val code = conn.responseCode
            if (code in 300..399 && redirects < 5) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (!location.isNullOrBlank()) {
                    currentUrl = URL(URL(currentUrl), location).toString()
                    redirects++
                    continue
                }
            }
            break
        }

        val statusCode = conn.responseCode
        val reason = conn.responseMessage?.ifBlank { "OK" } ?: "OK"
        val rawContentType = conn.contentType ?: "application/octet-stream"
        val mimeType = rawContentType.substringBefore(";").trim().ifBlank { "application/octet-stream" }
        val charset = if (rawContentType.contains("charset=", ignoreCase = true)) {
            rawContentType.substringAfter("charset=", "UTF-8").substringBefore(";").trim()
        } else {
            "UTF-8"
        }

        val headers = mutableMapOf(
            "Access-Control-Allow-Origin" to "*",
            "Access-Control-Allow-Methods" to "GET, OPTIONS",
            "Access-Control-Allow-Headers" to "*",
            "Cache-Control" to "no-store"
        )

        val stream: InputStream = try {
            if (statusCode in 200..299) conn.inputStream else (conn.errorStream ?: ByteArrayInputStream(ByteArray(0)))
        } catch (_: Exception) {
            ByteArrayInputStream(ByteArray(0))
        }

        val isM3u8 = mimeType.contains("mpegurl", ignoreCase = true) ||
            currentUrl.substringBefore("?").endsWith(".m3u8", ignoreCase = true)

        if (statusCode in 200..299 && isM3u8) {
            val playlistText = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()
            val rewritten = rewriteM3u8(playlistText, currentUrl)
            return WebResourceResponse(
                "application/vnd.apple.mpegurl",
                "UTF-8",
                statusCode,
                reason,
                headers,
                ByteArrayInputStream(rewritten.toByteArray(Charsets.UTF_8))
            )
        }

        val safeMime = if (rawContentType.contains("multipart/x-mixed-replace", ignoreCase = true)) {
            rawContentType
        } else {
            mimeType
        }

        return WebResourceResponse(safeMime, charset, statusCode, reason, headers, stream)
    }

    private fun rewriteM3u8(content: String, baseUrl: String): String {
        val base = URL(baseUrl)
        return content.lineSequence().joinToString("\n") { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                line
            } else if (trimmed.startsWith("#")) {
                // Rewrite URI="..." attributes inside tags like #EXT-X-KEY or #EXT-X-MAP
                Regex("""URI="([^"]+)"""").replace(line) { m ->
                    val resolved = URL(base, m.groupValues[1]).toString()
                    val encoded = URLEncoder.encode(resolved, "UTF-8")
                    """URI="https://$APP_HOST$PROXY_PATH?url=$encoded""""
                }
            } else {
                val resolved = URL(base, trimmed).toString()
                val encoded = URLEncoder.encode(resolved, "UTF-8")
                "https://$APP_HOST$PROXY_PATH?url=$encoded"
            }
        }
    }

    private fun corsEmptyResponse(status: Int, reason: String): WebResourceResponse {
        val headers = mapOf(
            "Access-Control-Allow-Origin" to "*",
            "Access-Control-Allow-Methods" to "GET, OPTIONS",
            "Access-Control-Allow-Headers" to "*"
        )
        return WebResourceResponse("text/plain", "UTF-8", status, reason, headers, ByteArrayInputStream(ByteArray(0)))
    }

    private fun textResponse(status: Int, reason: String, body: String): WebResourceResponse {
        val headers = mapOf(
            "Access-Control-Allow-Origin" to "*",
            "Cache-Control" to "no-store"
        )
        return WebResourceResponse("text/plain", "UTF-8", status, reason, headers, ByteArrayInputStream(body.toByteArray(Charsets.UTF_8)))
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_FILE_CHOOSER) {
            val result = if (resultCode == RESULT_OK && data?.data != null) {
                arrayOf(data.data!!)
            } else {
                null
            }
            filePathCallback?.onReceiveValue(result)
            filePathCallback = null
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        webView.evaluateJavascript("window.__handleAndroidBack ? window.__handleAndroidBack() : false") { result ->
            if (result != "true") {
                runOnUiThread {
                    if (webView.canGoBack()) {
                        webView.goBack()
                    } else {
                        finish()
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }

    inner class NativeBridge {
        @JavascriptInterface
        fun isApk(): Boolean = true

        @JavascriptInterface
        fun getAppVersion(): String = "1.0.0"

        @JavascriptInterface
        fun openExternal(url: String) {
            runOnUiThread {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (_: Exception) {
                }
            }
        }

        @JavascriptInterface
        fun requestLocationPermission(): Boolean {
            val fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val coarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (fine || coarse) return true
            runOnUiThread {
                requestPermissions(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ),
                    REQ_LOCATION
                )
            }
            return false
        }
    }
}
