package com.kerenpandi.porttube

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.os.Bundle
import android.os.Message
import android.view.Gravity
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import java.io.ByteArrayInputStream

class MainActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var tabHome: TextView
    private lateinit var tabShorts: TextView
    private lateinit var tabSubs: TextView
    private lateinit var tabHistory: TextView
    private lateinit var dialogContainer: FrameLayout
    private var currentTab = 0

    companion object {
        private val AD_HOSTS = listOf(
            "doubleclick.net",
            "googlesyndication.com",
            "googleadservices.com",
            "adservice.google.com",
            "ads.youtube.com",
            "google-analytics.com",
            "googletagmanager.com",
            "adsystem.com",
            "scorecardresearch.com",
            "quantserve.com",
            "adnxs.com",
            "adform.net",
            "amazon-adsystem.com",
            "taboola.com",
            "outbrain.com",
            "criteo.com",
            "pubmatic.com",
            "rubiconproject.com",
            "openx.net",
            "serving-sys.com"
        )
        private val AD_PATHS = listOf(
            "/pagead/",
            "/api/stats/ads",
            "/ptracking",
            "/get_midroll_info",
            "youtube.com/api/stats/ads",
            "/pagead/lvz",
            "/youtubei/v1/player/ad_break",
            "/youtubei/v1/log_event?alt=json",
            "&adformat=",
            "/ad_break?",
            "&oad=",
            "ad_type=",
            "adunit=",
            "ad_slot="
        )
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.web_view)
        dialogContainer = findViewById(R.id.web_dialog_container)
        tabHome = findViewById(R.id.tab_home)
        tabShorts = findViewById(R.id.tab_shorts)
        tabSubs = findViewById(R.id.tab_subs)
        tabHistory = findViewById(R.id.tab_history)

        setupWebView()

        tabHome.setOnClickListener { switchTab(0) }
        tabShorts.setOnClickListener { switchTab(1) }
        tabSubs.setOnClickListener { Toast.makeText(this, "Langganan — segera hadir", Toast.LENGTH_SHORT).show() }
        tabHistory.setOnClickListener { Toast.makeText(this, "Riwayat — segera hadir", Toast.LENGTH_SHORT).show() }

        if (savedInstanceState == null) {
            webView.loadUrl("https://m.youtube.com/")
        }
    }

    private fun switchTab(tab: Int) {
        currentTab = tab
        val active = 0xFFFFFFFF.toInt()
        val idle = 0xFF717171.toInt()
        tabHome.setTextColor(if (tab == 0) active else idle)
        tabShorts.setTextColor(if (tab == 1) active else idle)
        tabSubs.setTextColor(if (tab == 2) active else idle)
        tabHistory.setTextColor(if (tab == 3) active else idle)
        when (tab) {
            0 -> webView.loadUrl("https://m.youtube.com/")
            1 -> webView.loadUrl("https://m.youtube.com/shorts")
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = false
            displayZoomControls = false
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString =
                "Mozilla/5.0 (Linux; Android 12; SM-G991B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        // rasa aplikasi: tanpa glow, tanpa seleksi teks, tanpa scrollbar
        webView.overScrollMode = View.OVER_SCROLL_NEVER
        webView.isVerticalScrollBarEnabled = false
        webView.isHorizontalScrollBarEnabled = false
        webView.setOnLongClickListener { true }
        webView.isHapticFeedbackEnabled = false

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                return routeInsideApp(view, request.url.toString())
            }

            @Suppress("DEPRECATION")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                return routeInsideApp(view, url)
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val uri = request.url
                val host = uri.host?.lowercase().orEmpty()
                val url = uri.toString().lowercase()
                val blockedHost = AD_HOSTS.any { host == it || host.endsWith(".$it") }
                val blockedPath = AD_PATHS.any { url.contains(it) }
                if (blockedHost || blockedPath) {
                    return WebResourceResponse(
                        "text/plain",
                        "utf-8",
                        204,
                        "No Content",
                        emptyMap(),
                        ByteArrayInputStream(ByteArray(0))
                    )
                }
                return null
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                injectAdBlock()
            }
        }
    }

    /**
     * Keep every web destination inside Geco. YouTube's intent:// links are
     * converted back to their HTTP(S) data URI instead of launching a browser
     * or the official YouTube app.
     */
    private fun routeInsideApp(view: WebView, rawUrl: String): Boolean {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return true
        val scheme = uri.scheme?.lowercase().orEmpty()

        if (scheme == "http" || scheme == "https") {
            return false
        }

        if (scheme == "intent") {
            val parsedIntent = runCatching {
                Intent.parseUri(rawUrl, Intent.URI_INTENT_SCHEME)
            }.getOrNull()

            val parsedData = parsedIntent?.dataString
            val fallback = parsedIntent?.getStringExtra("browser_fallback_url")
            val reconstructed = rawUrl.substringBefore("#Intent;")
                .replaceFirst(Regex("^intent://", RegexOption.IGNORE_CASE), "https://")

            val destination = sequenceOf(parsedData, reconstructed, fallback)
                .filterNotNull()
                .firstOrNull { candidate ->
                    runCatching {
                        val parsed = Uri.parse(candidate)
                        parsed.scheme.equals("http", true) || parsed.scheme.equals("https", true)
                    }.getOrDefault(false)
                }

            if (destination != null) {
                view.loadUrl(destination)
            } else {
                Toast.makeText(this, "Tautan ini tidak didukung", Toast.LENGTH_SHORT).show()
            }
            return true
        }

        // Handle common YouTube app-link forms without leaving the app.
        if (scheme == "vnd.youtube") {
            val videoId = uri.schemeSpecificPart.substringBefore("?").trimStart('/')
            if (videoId.isNotBlank()) {
                view.loadUrl("https://m.youtube.com/watch?v=" + Uri.encode(videoId))
            }
            return true
        }

        // Do not launch external applications for mailto:, market:, custom
        // schemes, or unknown protocols. The user remains in Geco.
        return true
    }

    private fun injectAdBlock() {
        val js = """
            (function(){
              if (window.__portTubeInjected) return;
              window.__portTubeInjected = true;
              var style = document.createElement('style');
              style.textContent = [
                'ytd-display-ad-renderer','ytm-promoted-video-renderer','ytm-companion-slot',
                'ad-slot-renderer','ytd-ads-engagement-panel-content-renderer','#masthead-ad',
                'ytm-promoted-sparkles-web-renderer','.ytp-ad-player-overlay-layout','#player-ads',
                'ytd-mealbar-promo-renderer','ytm-statement-banner-renderer',
                'ytd-in-feed-ad-layout-renderer','ytm-in-feed-ad-layout-renderer',
                'ytd-compact-promoted-video-renderer','ytm-featured-promo-renderer',
                '.ytp-featured-product','.ytp-suggested-action-badge',
                'ytm-paid-content-overlay-renderer','ytd-banner-promo-renderer',
                'ytm-companion-slot-renderer','.ytp-ad-action-interactive'
              ].join(',') + '{display:none !important;}';

              var appStyle = document.createElement('style');
              appStyle.textContent = [
                'ytm-pivot-bar-renderer','#bottom-nav','.pivot-bar',
                'ytm-open-app','ytm-mealbar-promo-renderer',
                'ytm-statement-banner-renderer','.yt-spec-banner',
                'a[href*="/howyoutubeworks"]','#footer'
              ].join(',') + '{display:none !important;}' +
              '#page-manager{padding-bottom:0 !important;}';
              document.documentElement.appendChild(appStyle);

              // YouTube inserts promoted cards dynamically after navigation.
              // Observe new nodes as well as applying the initial cosmetic rules.
              var adSelectors = [
                'ytm-promoted-video-renderer','ytm-promoted-sparkles-web-renderer',
                'ytd-display-ad-renderer','ytd-promoted-sparkles-web-renderer',
                'ytd-in-feed-ad-layout-renderer','ytm-in-feed-ad-layout-renderer',
                'ytd-compact-promoted-video-renderer','ytm-companion-slot-renderer',
                'ytd-banner-promo-renderer','ytm-paid-content-overlay-renderer',
                '.ytp-ad-player-overlay-layout','#player-ads','.ytp-ad-overlay-container'
              ];
              var hideAds = function(root){
                try {
                  if (root.nodeType !== 1 && root !== document) return;
                  if (root.matches && root.matches(adSelectors.join(','))) {
                    root.style.setProperty('display','none','important');
                  }
                  if (root.querySelectorAll) {
                    var found = root.querySelectorAll(adSelectors.join(','));
                    for (var n = 0; n < found.length; n++) {
                      found[n].style.setProperty('display','none','important');
                    }
                  }
                } catch(e) {}
              };
              hideAds(document);
              try {
                new MutationObserver(function(records){
                  for (var r = 0; r < records.length; r++) {
                    var nodes = records[r].addedNodes || [];
                    for (var n = 0; n < nodes.length; n++) hideAds(nodes[n]);
                  }
                }).observe(document.documentElement, {childList:true,subtree:true});
              } catch(e) {}

              var mutedByUs = false;
              var adWasShowing = false;

              setInterval(function(){
                try {
                  var skip = document.querySelectorAll(
                    '.ytp-ad-skip-button-modern,.ytp-ad-skip-button,.ytp-skip-ad-button,' +
                    '.ytp-ad-skip-button-slot button,.ytp-ad-overlay-close-button,' +
                    '.ytp-ad-survey-answer-button,.ytp-ad-overlay-close-container,' +
                    '.ytp-ad-skip-button-container button,.videoAdUiSkipButton');
                  for (var i = 0; i < skip.length; i++) skip[i].click();

                  var mp = document.getElementById('movie_player');
                  var adShowing = mp && mp.classList.contains('ad-showing');
                  var v = document.querySelector('video.html5-main-video');
                  if (adShowing && !adWasShowing) {
                    adWasShowing = true;
                    if (v && !v.muted) { v.muted = true; mutedByUs = true; }
                  } else if (!adShowing && adWasShowing) {
                    adWasShowing = false;
                    if (v && mutedByUs) { v.muted = false; mutedByUs = false; }
                    if (v) { try { v.play(); } catch (e) {} }
                  }
                } catch (e) {}
              }, 300);

              var sbVideoId = null;
              var sbSegments = null;
              var loadSponsorBlock = function(){
                var m = location.href.match(/[?&]v=([A-Za-z0-9_-]{11})/);
                if (!m || m[1] === sbVideoId) return;
                sbVideoId = m[1];
                sbSegments = null;
                var cats = encodeURIComponent('["sponsor","selfpromo","interaction","intro","outro","preview"]');
                fetch('https://sponsor.ajay.app/api/skipSegments?videoID=' + sbVideoId + '&categories=' + cats)
                  .then(function(r){ return r.ok ? r.json() : []; })
                  .then(function(d){ sbSegments = Array.isArray(d) ? d : []; })
                  .catch(function(){ sbSegments = []; });
              };
              setInterval(function(){
                try {
                  loadSponsorBlock();
                  var v = document.querySelector('video.html5-main-video');
                  if (!v || !sbSegments || !sbSegments.length) return;
                  var t = v.currentTime;
                  for (var i = 0; i < sbSegments.length; i++) {
                    var seg = sbSegments[i].segment;
                    if (t >= seg[0] && t < seg[1] - 0.3) {
                      v.currentTime = seg[1];
                      break;
                    }
                  }
                } catch (e) {}
              }, 500);
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onResume() {
        super.onResume()
        webView.resumeTimers()
        webView.onResume()
        if (currentTab == 0) {
            // tetap di beranda setelah kembali ke app
        }
    }

    override fun onPause() {
        webView.onPause()
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }
}
