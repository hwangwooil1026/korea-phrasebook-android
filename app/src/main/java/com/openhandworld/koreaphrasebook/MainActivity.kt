package com.openhandworld.koreaphrasebook

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import org.json.JSONObject
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var adView: AdView

    // 한국어 발음 듣기용 네이티브 TTS (WebView에는 speechSynthesis가 없는 경우가 많습니다)
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    // ===== 광고 상태 =====
    private val mainHandler = Handler(Looper.getMainLooper())

    // 전면 광고: 상황별 카테고리 전환 3회마다, 최소 90초 간격, 세션당 최대 2회
    private var sessionStartAt = 0L
    private var categorySwitchCount = 0
    private var interstitialShownCount = 0
    private var lastInterstitialShownAt = 0L
    private var interstitialAd: InterstitialAd? = null
    private var isLoadingInterstitial = false
    private var isInterstitialShowing = false
    private val interstitialReloadRunnable = Runnable { loadInterstitial() }

    // 보상형 광고: Auto-Listen / Quick Survival Cheat Sheet 잠금 해제
    private var rewardedAd: RewardedAd? = null
    private var isLoadingRewarded = false
    private var isRewardedShowing = false
    private var pendingRewardFeature: String? = null
    private var rewardEarnedForPending = false
    private var rewardTimeoutRunnable: Runnable? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        sessionStartAt = SystemClock.elapsedRealtime()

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
            // target=_blank 링크도 같은 WebView에서 shouldOverrideUrlLoading을 거치게 합니다.
            setSupportMultipleWindows(false)
        }

        webView.webViewClient = object : WebViewClient() {
            // assets 안의 페이지는 WebView에서, 외부 링크(Google Play Books·Play 스토어·무료 웹 가이드)는
            // WebView 내부가 아닌 외부 브라우저(또는 Play 스토어 앱)에서 엽니다.
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url
                val scheme = url.scheme?.lowercase(Locale.US) ?: ""
                if (scheme == "file" || url.host == "localhost") return false
                if (scheme != "http" && scheme != "https") return true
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

        // 전면·보상형 광고 미리 불러오기
        loadInterstitial()
        loadRewarded()
    }

    // ===== 전면 광고 =====

    private fun loadInterstitial() {
        if (interstitialAd != null || isLoadingInterstitial || isInterstitialShowing) return
        if (isFinishing || isDestroyed) return
        isLoadingInterstitial = true
        InterstitialAd.load(
            this,
            getString(R.string.interstitial_ad_unit_id),
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    isLoadingInterstitial = false
                    interstitialAd = ad
                    ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                        override fun onAdDismissedFullScreenContent() {
                            isInterstitialShowing = false
                            interstitialAd = null
                            loadInterstitial()
                        }

                        override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                            Log.w(TAG, "Interstitial failed to show: ${adError.message}")
                            isInterstitialShowing = false
                            interstitialAd = null
                            scheduleInterstitialReload()
                        }
                    }
                }

                override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                    Log.w(TAG, "Interstitial failed to load: ${loadAdError.message}")
                    isLoadingInterstitial = false
                    interstitialAd = null
                    scheduleInterstitialReload()
                }
            }
        )
    }

    private fun scheduleInterstitialReload() {
        mainHandler.removeCallbacks(interstitialReloadRunnable)
        mainHandler.postDelayed(interstitialReloadRunnable, 30_000L)
    }

    /** JS에서 상황별 카테고리를 바꿀 때 호출. 3회마다 · 90초 쿨다운 · 세션당 최대 2회. */
    private fun handleCategoryChanged() {
        categorySwitchCount++
        if (categorySwitchCount % INTERSTITIAL_EVERY_N_SWITCHES != 0) return
        if (interstitialShownCount >= MAX_INTERSTITIAL_PER_SESSION) return
        if (isInterstitialShowing) return

        val now = SystemClock.elapsedRealtime()
        val reference = if (lastInterstitialShownAt == 0L) sessionStartAt else lastInterstitialShownAt
        if (now - reference < INTERSTITIAL_COOLDOWN_MS) return

        val ad = interstitialAd
        if (ad == null) {
            loadInterstitial()
            return
        }
        isInterstitialShowing = true
        interstitialShownCount++
        lastInterstitialShownAt = now
        ad.show(this)
    }

    // ===== 보상형 광고 =====

    private fun loadRewarded() {
        if (rewardedAd != null || isLoadingRewarded || isRewardedShowing) return
        if (isFinishing || isDestroyed) return
        isLoadingRewarded = true
        RewardedAd.load(
            this,
            getString(R.string.rewarded_ad_unit_id),
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    isLoadingRewarded = false
                    rewardedAd = ad
                    ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                        override fun onAdDismissedFullScreenContent() {
                            isRewardedShowing = false
                            rewardedAd = null
                            val feature = pendingRewardFeature
                            val earned = rewardEarnedForPending
                            pendingRewardFeature = null
                            rewardEarnedForPending = false
                            cancelRewardTimeout()
                            notifyRewardResult(feature, earned, if (earned) "earned" else "dismissed")
                            loadRewarded()
                        }

                        override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                            Log.w(TAG, "Rewarded failed to show: ${adError.message}")
                            isRewardedShowing = false
                            rewardedAd = null
                            val feature = pendingRewardFeature
                            pendingRewardFeature = null
                            rewardEarnedForPending = false
                            cancelRewardTimeout()
                            notifyRewardResult(feature, false, "show_failed")
                            loadRewarded()
                        }
                    }
                    // 광고를 기다리던 요청이 있으면 바로 표시합니다.
                    if (pendingRewardFeature != null && !isRewardedShowing) showRewardedNow()
                }

                override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                    Log.w(TAG, "Rewarded failed to load: ${loadAdError.message}")
                    isLoadingRewarded = false
                    rewardedAd = null
                    val feature = pendingRewardFeature
                    pendingRewardFeature = null
                    cancelRewardTimeout()
                    notifyRewardResult(feature, false, "load_failed")
                    mainHandler.postDelayed({ loadRewarded() }, 20_000L)
                }
            }
        )
    }

    /** JS: 사용자가 "Watch a short ad to unlock" 버튼을 눌렀을 때. */
    private fun handleShowRewarded(featureId: String) {
        if (isRewardedShowing || isFinishing || isDestroyed) return
        if (pendingRewardFeature != null) {
            if (!isRewardedShowing) notifyRewardResult(featureId, false, "busy")
            return
        }
        pendingRewardFeature = featureId
        rewardEarnedForPending = false
        if (rewardedAd == null) {
            loadRewarded()
            scheduleRewardTimeout()
        } else {
            showRewardedNow()
        }
    }

    private fun showRewardedNow() {
        val ad = rewardedAd ?: return
        if (pendingRewardFeature == null) return
        isRewardedShowing = true
        cancelRewardTimeout()
        ad.show(this) { _ ->
            // 광고를 끝까지 보고 보상을 받음. 결과는 광고가 닫힐 때 JS로 전달합니다.
            rewardEarnedForPending = true
        }
    }

    private fun scheduleRewardTimeout() {
        cancelRewardTimeout()
        val runnable = Runnable {
            if (pendingRewardFeature != null && !isRewardedShowing) {
                val feature = pendingRewardFeature
                pendingRewardFeature = null
                notifyRewardResult(feature, false, "timeout")
            }
        }
        rewardTimeoutRunnable = runnable
        mainHandler.postDelayed(runnable, REWARDED_LOAD_TIMEOUT_MS)
    }

    private fun cancelRewardTimeout() {
        rewardTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        rewardTimeoutRunnable = null
    }

    private fun notifyRewardResult(featureId: String?, granted: Boolean, reason: String) {
        val id = featureId ?: return
        runOnUiThread {
            if (::webView.isInitialized) {
                val js = "window.__koRewarded && window.__koRewarded(" +
                    JSONObject.quote(id) + "," + (if (granted) "true" else "false") + "," +
                    JSONObject.quote(reason) + ")"
                webView.evaluateJavascript(js, null)
            }
        }
    }

    private fun openExternally(uri: Uri): Boolean {
        return try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
            true
        } catch (e: Exception) {
            Log.w(TAG, "외부 브라우저를 열 수 없습니다: $uri", e)
            true // WebView 안에서 외부 페이지를 열지 않도록 막습니다.
        }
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
        mainHandler.removeCallbacksAndMessages(null)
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

    /** JS에서 호출하는 브리지 (window.KoApp) */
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

        /** 외부 링크(Google Play Books, Play 스토어, 무료 웹 가이드)는 기본 브라우저/스토어 앱으로 엽니다. */
        @JavascriptInterface
        fun openExternal(url: String) {
            val uri = Uri.parse(url)
            val scheme = uri.scheme?.lowercase(Locale.US) ?: ""
            if (scheme != "http" && scheme != "https") return
            runOnUiThread { openExternally(uri) }
        }

        /** 상황별 카테고리 전환 알림 (전면 광고 노출 판단) */
        @JavascriptInterface
        fun onCategoryChanged() {
            runOnUiThread { handleCategoryChanged() }
        }

        /** 보상형 광고 요청 ("Watch a short ad to unlock") */
        @JavascriptInterface
        fun showRewarded(featureId: String) {
            runOnUiThread { handleShowRewarded(featureId) }
        }
    }

    private fun shutdownTts() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        ttsReady = false
    }

    companion object {
        private const val TAG = "KoreaPhrasebook"
        private const val INTERSTITIAL_EVERY_N_SWITCHES = 3
        private const val INTERSTITIAL_COOLDOWN_MS = 90_000L
        private const val MAX_INTERSTITIAL_PER_SESSION = 2
        private const val REWARDED_LOAD_TIMEOUT_MS = 20_000L
    }
}
