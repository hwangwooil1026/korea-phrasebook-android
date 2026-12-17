package com.openhandworld.koreaphrasebook

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.webkit.JavascriptInterface
import org.json.JSONObject
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var adView: AdView

    // 한국어 발음 듣기용 네이티브 TTS (WebView에는 speechSynthesis가 없는 경우가 많습니다)
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // AdMob 초기화 (앱 ID는 AndroidManifest + strings.xml에서 관리)
        MobileAds.initialize(this) { }

        webView = findViewById(R.id.webView)
        adView = findViewById(R.id.adView)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            allowContentAccess = false
            cacheMode = WebSettings.LOAD_DEFAULT
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = false
            textZoom = 100
        }

        webView.webViewClient = object : WebViewClient() {
            // assets 안의 페이지는 WebView에서, 외부 링크는 기본 브라우저에서 엽니다.
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url
                if (url.scheme == "file" || url.host == "localhost") return false
                return openExternally(url)
            }
        }

        // index.html의 발음 듣기 버튼이 window.KoApp.speak(...)으로 연결됩니다.
        // 페이지 스크립트가 실행되기 전에 브리지를 등록해야 합니다.
        setupTts()
        webView.addJavascriptInterface(TtsBridge(), "KoApp")

        webView.loadUrl("file:///android_asset/index.html")

        // 하단 배너 광고 (strings.xml의 banner_ad_unit_id)
        adView.loadAd(AdRequest.Builder().build())
    }

    private fun openExternally(uri: Uri): Boolean = try {
        startActivity(Intent(Intent.ACTION_VIEW, uri))
        true
    } catch (e: Exception) {
        false
    }

    // 뒤로가기: 웹페이지 히스토리가 있으면 뒤로, 없으면 앱 종료
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::adView.isInitialized) adView.resume()
    }

    override fun onPause() {
        if (::adView.isInitialized) adView.pause()
        super.onPause()
    }

    override fun onDestroy() {
        if (::adView.isInitialized) adView.destroy()
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        shutdownTts()
        super.onDestroy()
    }

    private fun setupTts() {
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = tts?.setLanguage(Locale.KOREAN)
                ttsReady = result != TextToSpeech.LANG_MISSING_DATA &&
                    result != TextToSpeech.LANG_NOT_SUPPORTED
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) = notifyTtsDone(utteranceId)
                    override fun onError(utteranceId: String?) = notifyTtsDone(utteranceId)
                })
            }
        }
    }

    private fun notifyTtsDone(utteranceId: String?) {
        val id = utteranceId ?: return
        runOnUiThread {
            if (::webView.isInitialized) {
                webView.evaluateJavascript(
                    "window.__koTtsDone && window.__koTtsDone(" + JSONObject.quote(id) + ")",
                    null
                )
            }
        }
    }

    /** JS에서 호출하는 TTS 브리지 */
    inner class TtsBridge {
        @JavascriptInterface
        fun speak(text: String, rate: Float, id: String) {
            val engine = tts
            if (engine == null || !ttsReady) {
                notifyTtsDone(id)
                return
            }
            engine.setSpeechRate(rate.coerceIn(0.5f, 1.5f))
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        }

        @JavascriptInterface
        fun stop() {
            tts?.stop()
        }
    }

    private fun shutdownTts() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        ttsReady = false
    }
}
