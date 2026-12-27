package com.schedule.rachelding.ui.homework

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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

/**
 * 知到（智慧树）官方网页登录入口。
 *
 * 知到和学习通是两套账号/接口。这里先把官方网页放进 App 内，用户自己用知到/智慧树
 * 账号登录，再从「课程 → 作业考试」进入；不保存账号密码。登录态会保存在 WebView
 * 的 Cookie 中，返回原生「智慧树作业」页即可只读查看。
 */
class ZhidaoHomeworkActivity : ComponentActivity() {

    companion object {
        const val START_URL = "https://www.zhihuishu.com/"
        fun start(context: Context) {
            context.startActivity(Intent(context, ZhidaoHomeworkActivity::class.java))
        }
    }

    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar
    private var startedLoggedIn = false
    private var loginFinished = false
    private val loginWatcher = Handler(Looper.getMainLooper())
    private val autoFinishRunnable = object : Runnable {
        override fun run() {
            if (isFinishing || isDestroyed) return
            if (!startedLoggedIn && !loginFinished && hasLoginCookie()) {
                loginFinished = true
                setResult(RESULT_OK)
                finish()
                return
            }
            loginWatcher.postDelayed(this, 1000)
        }
    }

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
        top.addView(TextView(this).apply {
            text = "关闭"
            textSize = 14f
            setTextColor(muted)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(12), dp(10), dp(12))
            setOnClickListener { finish() }
        })
        top.addView(TextView(this).apply {
            text = "登录智慧树"
            textSize = 17f
            setTextColor(ink)
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        top.addView(TextView(this).apply {
            text = "刷新"
            textSize = 13f
            setTextColor(brand)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(12), dp(8), dp(12))
            setOnClickListener { webView.reload() }
        })
        root.addView(top)
        root.addView(TextView(this).apply {
            text = "登录知到（智慧树）后关闭本页，返回「智慧树作业」即可查看原生只读列表。"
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
        startedLoggedIn = hasLoginCookie()
        loginWatcher.postDelayed(autoFinishRunnable, 1000)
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
        settings.userAgentString = settings.userAgentString + " NaiwaLife/2.0.11"
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url
                if (u.scheme == "http" || u.scheme == "https") return false
                return runCatching { startActivity(Intent(Intent.ACTION_VIEW, u)) }.isSuccess
            }

            override fun onPageFinished(view: WebView, url: String?) {
                CookieManager.getInstance().flush()
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress in 1..99) ProgressBar.VISIBLE else ProgressBar.GONE
            }
        }
    }

    override fun onDestroy() {
        loginWatcher.removeCallbacks(autoFinishRunnable)
        runCatching { webView.stopLoading() }
        runCatching { webView.destroy() }
        super.onDestroy()
    }

    private fun hasLoginCookie(): Boolean {
        val cm = CookieManager.getInstance()
        return listOf(
            "https://www.zhihuishu.com",
            "https://passport.zhihuishu.com",
            "https://onlineweb.zhihuishu.com",
            "https://onlineexamh5new.zhihuishu.com",
            "https://onlineservice-api.zhihuishu.com",
            "https://studentexam-api.zhihuishu.com",
            "https://appcomm-user.zhihuishu.com",
        ).any { url ->
            cm.getCookie(url).orEmpty().contains("CASLOGC")
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
