package com.example.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebViewDatabase
import com.example.data.local.PrivacyPreferences
import com.example.data.local.RoutingMode
import com.example.data.local.SiteShieldEntity
import com.example.privacy.AdBlockEngine
import com.example.privacy.BlockMatch
import com.example.privacy.HybridRouter
import com.example.privacy.PrivacyScripts
import com.example.privacy.PrivacySearchEngine

interface WebViewCallbacks {
    fun getPreferences(): PrivacyPreferences
    fun getSiteShield(host: String): SiteShieldEntity?
    fun getTabRoutingOverride(tabId: String): RoutingMode?
    fun onPageStarted(tabId: String, url: String)
    fun onPageFinished(tabId: String, url: String, title: String, canGoBack: Boolean, canGoForward: Boolean)
    fun onProgressChanged(tabId: String, progress: Int)
    fun onTitleChanged(tabId: String, title: String)
    fun onNavigationStateChanged(tabId: String, canGoBack: Boolean, canGoForward: Boolean)
    fun onResourceBlocked(tabId: String, match: BlockMatch)
    fun onPageError(tabId: String, description: String)
}

class BrowserWebViewManager(
    private val appContext: Context,
    private val adBlockEngine: AdBlockEngine,
    private val hybridRouter: HybridRouter,
    private val callbacks: WebViewCallbacks
) {
    private val webViews = mutableMapOf<String, WebView>()

    fun getOrCreateWebView(tabId: String): WebView {
        webViews[tabId]?.let { existing ->
            (existing.parent as? ViewGroup)?.removeView(existing)
            return existing
        }
        val created = createHardenedWebView(tabId)
        webViews[tabId] = created
        return created
    }

    fun loadUrl(tabId: String, url: String) {
        val wv = getOrCreateWebView(tabId)
        val host = PrivacySearchEngine.extractHost(url)
        applyPrivacySettings(wv, host)
        wv.loadUrl(url)
    }

    fun reload(tabId: String) {
        val wv = webViews[tabId] ?: return
        val host = PrivacySearchEngine.extractHost(wv.url.orEmpty())
        applyPrivacySettings(wv, host)
        wv.reload()
    }

    fun stopLoading(tabId: String) {
        webViews[tabId]?.stopLoading()
    }

    fun goBack(tabId: String): Boolean {
        val wv = webViews[tabId] ?: return false
        return if (wv.canGoBack()) {
            wv.goBack()
            true
        } else {
            false
        }
    }

    fun goForward(tabId: String): Boolean {
        val wv = webViews[tabId] ?: return false
        return if (wv.canGoForward()) {
            wv.goForward()
            true
        } else {
            false
        }
    }

    fun destroyTab(tabId: String) {
        val wv = webViews.remove(tabId) ?: return
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.stopLoading()
        wv.loadUrl("about:blank")
        wv.clearHistory()
        wv.removeAllViews()
        wv.destroy()
    }

    fun burnAllWebViews() {
        val ids = webViews.keys.toList()
        for (id in ids) {
            destroyTab(id)
        }
        runCatching {
            CookieManager.getInstance().apply {
                removeAllCookies(null)
                flush()
            }
        }
        runCatching {
            WebStorage.getInstance().deleteAllData()
        }
        runCatching {
            WebViewDatabase.getInstance(appContext).clearFormData()
        }
        runCatching {
            val cleaner = WebView(appContext)
            cleaner.clearCache(true)
            cleaner.clearHistory()
            cleaner.clearFormData()
            cleaner.destroy()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun applyPrivacySettings(webView: WebView, host: String) {
        val prefs = callbacks.getPreferences()
        val site = if (host.isNotEmpty()) callbacks.getSiteShield(host) else null
        val shieldsActive = site?.shieldsEnabled ?: true
        val blockScripts = if (shieldsActive) (site?.blockScripts ?: prefs.globalBlockJavaScript) else false
        val block3pCookies = if (shieldsActive) (site?.blockThirdPartyCookies ?: prefs.globalBlockThirdPartyCookies) else false

        webView.settings.apply {
            javaScriptEnabled = !blockScripts
            domStorageEnabled = true
            databaseEnabled = false
            setGeolocationEnabled(false)
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            saveFormData = false
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            mixedContentMode = if (prefs.httpsOnlyEnabled) {
                WebSettings.MIXED_CONTENT_NEVER_ALLOW
            } else {
                WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                // Prevent remote Safe Browsing URL hash lookups to third-party servers
                safeBrowsingEnabled = false
            }
        }

        runCatching {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(webView, !block3pCookies)
        }
    }

    private fun createHardenedWebView(tabId: String): WebView {
        val webView = WebView(appContext)
        webView.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        webView.setBackgroundColor(0xFF0B0E14.toInt())
        applyPrivacySettings(webView, "")

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                callbacks.onProgressChanged(tabId, newProgress)
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    callbacks.onTitleChanged(tabId, title)
                }
            }
        }

        webView.webViewClient = object : WebViewClient() {

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val url = request?.url?.toString() ?: return false
                if (!url.startsWith("http://", ignoreCase = true) &&
                    !url.startsWith("https://", ignoreCase = true)
                ) {
                    // Block non-HTTP schemes (e.g. intent://, tel:, app deep links) from leaking silently
                    return true
                }

                val prefs = callbacks.getPreferences()
                var modified = url
                if (prefs.httpsOnlyEnabled && modified.startsWith("http://", ignoreCase = true)) {
                    val host = PrivacySearchEngine.extractHost(modified)
                    if (!PrivacySearchEngine.isLocalOrPrivateHost(host)) {
                        modified = "https://" + modified.substringAfter("://")
                    }
                }
                if (prefs.stripTrackingParams) {
                    modified = AdBlockEngine.stripTrackingQueryParams(modified)
                }
                if (modified != url) {
                    view?.loadUrl(modified)
                    return true
                }
                return false
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val url = request?.url?.toString() ?: return null
                if (!url.startsWith("http://", ignoreCase = true) &&
                    !url.startsWith("https://", ignoreCase = true)
                ) {
                    return null
                }

                val prefs = callbacks.getPreferences()
                val pageHost = PrivacySearchEngine.extractHost(view?.url.orEmpty())
                    .ifEmpty { PrivacySearchEngine.extractHost(url) }
                val site = if (pageHost.isNotEmpty()) callbacks.getSiteShield(pageHost) else null
                val shieldsActive = site?.shieldsEnabled ?: true
                val blockAds = if (shieldsActive) (site?.blockAdsTrackers ?: prefs.globalBlockAdsTrackers) else false

                if (blockAds) {
                    val match = adBlockEngine.evaluate(url, pageHost)
                    if (match != null) {
                        callbacks.onResourceBlocked(tabId, match)
                        return HybridRouter.emptyBlockedResponse()
                    }
                }

                val effectiveRouting = callbacks.getTabRoutingOverride(tabId)
                    ?: site?.useCustomServer?.let { if (it) RoutingMode.CUSTOM_SERVER else RoutingMode.ON_DEVICE }
                    ?: prefs.routingMode

                if (effectiveRouting == RoutingMode.CUSTOM_SERVER) {
                    return hybridRouter.fetchViaCustomServer(
                        targetUrl = url,
                        requestHeaders = request.requestHeaders ?: emptyMap(),
                        serverBaseUrl = prefs.customServerBaseUrl,
                        headerName = prefs.customServerHeaderName,
                        headerValue = prefs.customServerHeaderValue,
                        isMainFrame = request.isForMainFrame
                    )
                }

                return null
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                val currentUrl = url ?: return
                val host = PrivacySearchEngine.extractHost(currentUrl)
                if (view != null) {
                    applyPrivacySettings(view, host)
                }
                callbacks.onPageStarted(tabId, currentUrl)
                injectPrivacyShims(view, host)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val currentUrl = url ?: return
                val host = PrivacySearchEngine.extractHost(currentUrl)
                injectPrivacyShims(view, host)
                callbacks.onPageFinished(
                    tabId = tabId,
                    url = currentUrl,
                    title = view?.title.orEmpty().ifBlank { host.ifBlank { currentUrl } },
                    canGoBack = view?.canGoBack() ?: false,
                    canGoForward = view?.canGoForward() ?: false
                )
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                callbacks.onNavigationStateChanged(
                    tabId = tabId,
                    canGoBack = view?.canGoBack() ?: false,
                    canGoForward = view?.canGoForward() ?: false
                )
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    val msg = error?.description?.toString().orEmpty().ifBlank { "Unable to load page" }
                    callbacks.onPageError(tabId, msg)
                }
            }
        }

        return webView
    }

    private fun injectPrivacyShims(view: WebView?, host: String) {
        if (view == null) return
        val prefs = callbacks.getPreferences()
        val site = if (host.isNotEmpty()) callbacks.getSiteShield(host) else null
        val shieldsActive = site?.shieldsEnabled ?: true
        val blockScripts = if (shieldsActive) (site?.blockScripts ?: prefs.globalBlockJavaScript) else false
        if (blockScripts) return

        val antiFp = if (shieldsActive) (site?.antiFingerprinting ?: prefs.globalAntiFingerprinting) else false
        val cosmetic = if (shieldsActive) (site?.blockAdsTrackers ?: prefs.globalBlockAdsTrackers) else false

        if (antiFp) {
            view.post { view.evaluateJavascript(PrivacyScripts.antiFingerprintJs, null) }
        }
        if (cosmetic) {
            val cssJs = adBlockEngine.buildCosmeticCssScript()
            if (cssJs.isNotEmpty()) {
                view.post { view.evaluateJavascript(cssJs, null) }
            }
        }
    }
}
