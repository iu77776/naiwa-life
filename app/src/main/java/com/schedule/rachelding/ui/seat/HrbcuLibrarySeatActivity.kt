package com.schedule.rachelding.ui.seat

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import android.content.Intent

/**
 * 哈商大图书馆座位预约：直接打开学校官方 H5。
 *
 * 预约系统的统一身份认证和校内/校外访问由学校页面处理；校外可点右上角
 * WebVPN 登录后，从 WebVPN 的图书馆入口进入座位管理系统。
 */
class HrbcuLibrarySeatActivity : ComponentActivity() {

    companion object {
        const val START_URL = "https://xuanzuo.hrbcu.edu.cn/h5"
        const val WEBVPN_URL = "https://webvpn.hrbcu.edu.cn/"
    }

    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar

    private val night: Boolean by lazy {
        (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
    }
    private val bg: Int get() = if (night) Color.rgb(18, 18, 18) else Color.rgb(247, 247, 246)
    private val ink: Int get() = if (night) Color.rgb(238, 238, 238) else Color.rgb(24, 24, 24)
    private val muted: Int get() = if (night) Color.rgb(160, 160, 160) else Color.rgb(105, 105, 105)
    private val brand: Int = Color.rgb(31, 78, 140)

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            fitsSystemWindows = true
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(8), 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(52),
            )
        }
        val close = TextView(this).apply {
            text = "关闭"
            textSize = 14f
            setTextColor(muted)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(12), dp(10), dp(12))
            setOnClickListener { finish() }
        }
        val title = TextView(this).apply {
            text = "图书馆座位预约"
            textSize = 17f
            setTextColor(ink)
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        fun action(text: String, onClick: () -> Unit) = TextView(this).apply {
            this.text = text
            textSize = 13f
            setTextColor(brand)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(12), dp(8), dp(12))
            setOnClickListener { onClick() }
        }
        top.addView(close)
        top.addView(title)
        top.addView(action("刷新") { webView.reload() })
        top.addView(action("WebVPN") { webView.loadUrl(WEBVPN_URL) })
        root.addView(top)

        root.addView(TextView(this).apply {
            text = "校内可直接预约；校外先点「WebVPN」，登录后进入图书馆 → 座位管理系统。"
            textSize = 12f
            setTextColor(muted)
            setLineSpacing(0f, 1.15f)
            setPadding(dp(16), 0, dp(16), dp(8))
        })

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = ProgressBar.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3))
        }
        root.addView(progress)

        webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        root.addView(webView)
        setContentView(root)
        configureWebView()
        webView.loadUrl(START_URL)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack() else finish()
            }
        })
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        val settings: WebSettings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.setSupportMultipleWindows(false)
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.userAgentString = settings.userAgentString + " NaiwaLife/2.0"
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url
                if (u.scheme == "http" || u.scheme == "https") return false
                return runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, u))
                    true
                }.getOrDefault(false)
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                if (newProgress in 1..99) {
                    progress.visibility = ProgressBar.VISIBLE
                    progress.progress = newProgress
                } else {
                    progress.visibility = ProgressBar.GONE
                }
            }
        }
    }

    override fun onDestroy() {
        runCatching { webView.stopLoading() }
        runCatching { webView.destroy() }
        super.onDestroy()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
