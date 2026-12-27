package com.schedule.rachelding.ui.login

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback

/**
 * 哈商大统一身份认证 / WebVPN 登录页。
 *
 * SchedR 原本的教务登录是原生账号密码流程（URP）。哈商大的教务地址在
 * 校外只能通过 WebVPN 访问，而 WebVPN 自己还要经过学校统一身份认证
 * （CAS，带验证码/可能二次验证），原生模拟成本高且容易失效。
 *
 * 这里让用户在 App 内的 WebView 自己完成登录：
 *   1. 打开 https://webvpn.hrbcu.edu.cn/
 *   2. 登录后进入教务系统（新版正方，地址中会出现 /jwglxt/）
 *   3. 点到课表/成绩等正方页面后，点「完成」
 * 完成时把当前页面的教务处根地址和 WebView 的 Cookie 交给原生请求层。
 * 原生随后用这个会话访问正方接口，不再重复输入学校密码。
 *
 * 注意：Cookie 只在应用进程内通过 Intent 传递，落盘时由 ZfSessionStore 加密。
 */
class WebVpnLoginActivity : ComponentActivity() {

    companion object {
        const val EXTRA_START_URL = "start_url"
        const val EXTRA_BASE_URL = "base_url"
        const val EXTRA_COOKIE = "cookie"
        const val EXTRA_CSRF = "csrf"
        const val EXTRA_USER_AGENT = "user_agent"
        const val EXTRA_CURRENT_URL = "current_url"
        const val DEFAULT_START_URL = "https://webvpn.hrbcu.edu.cn/"

        fun createIntent(context: Context, startUrl: String = DEFAULT_START_URL): Intent =
            Intent(context, WebVpnLoginActivity::class.java).putExtra(EXTRA_START_URL, startUrl)

        /** 从 WebVPN/教务页面地址里截出正方根地址（到 /jwglxt 为止）。 */
        fun extractBaseUrl(url: String?): String? {
            if (url.isNullOrBlank()) return null
            val lower = url.lowercase()
            val idx = lower.lastIndexOf("/jwglxt")
            if (idx < 0) return null
            return url.substring(0, idx + "/jwglxt".length)
        }
    }

    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar
    private lateinit var finishButton: Button
    private lateinit var titleView: TextView
    private var currentUrl: String = ""
    private var currentTitle: String = ""
    private val night: Boolean by lazy {
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }
    private val bg: Int get() = if (night) Color.rgb(18, 18, 18) else Color.rgb(247, 247, 246)
    private val ink: Int get() = if (night) Color.rgb(238, 238, 238) else Color.rgb(24, 24, 24)
    private val muted: Int get() = if (night) Color.rgb(160, 160, 160) else Color.rgb(105, 105, 105)
    private val brand: Int = Color.rgb(47, 125, 91)

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg

        val startUrl = intent?.getStringExtra(EXTRA_START_URL).orEmpty()
            .ifBlank { DEFAULT_START_URL }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            fitsSystemWindows = true
        }

        // 顶部：关闭 + 标题
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(16), 0)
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
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setOnClickListener { finishCanceled() }
        }
        titleView = TextView(this).apply {
            text = "WebVPN 登录"
            textSize = 17f
            setTextColor(ink)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        top.addView(close)
        top.addView(titleView)
        // 右侧留一个等宽占位，让标题视觉居中
        top.addView(TextView(this).apply {
            text = ""
            layoutParams = LinearLayout.LayoutParams(dp(40), 1)
        })
        root.addView(top)

        val hint = TextView(this).apply {
            text = "登录学校统一身份认证后，进入「本科教务管理系统（正方）」，打开课表或成绩页面，再点底部「完成」。"
            textSize = 12f
            setTextColor(muted)
            setLineSpacing(0f, 1.15f)
            setPadding(dp(16), 0, dp(16), dp(8))
        }
        root.addView(hint)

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

        finishButton = Button(this).apply {
            text = "我在教务页面了，完成"
            isAllCaps = false
            textSize = 15f
            isEnabled = false
            setTextColor(Color.WHITE)
            backgroundTintList = android.content.res.ColorStateList.valueOf(brand)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(48),
            ).also { it.setMargins(dp(16), dp(10), dp(16), dp(12)) }
            setOnClickListener { finishWithSession() }
        }
        root.addView(finishButton)

        setContentView(root)
        configureWebView()
        webView.loadUrl(startUrl)
        currentUrl = startUrl

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack() else finishCanceled()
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
                // 外部 App scheme 交给系统；http/https 留在内置 WebView 里。
                val u = request.url
                if (u.scheme == "http" || u.scheme == "https") return false
                return runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, u))
                    true
                }.getOrDefault(false)
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                currentUrl = url.orEmpty()
                updateFinishState()
            }

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                currentUrl = url.orEmpty()
                currentTitle = view.title.orEmpty()
                updateFinishState()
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

    private fun updateFinishState() {
        val base = extractBaseUrl(currentUrl)
        val onLoginPage = currentUrl.contains("login_slogin", ignoreCase = true) ||
            currentUrl.contains("/cas/", ignoreCase = true) ||
            currentUrl.contains("/users/sign_in", ignoreCase = true) ||
            currentUrl.contains("cas-443", ignoreCase = true)
        val ready = base != null && !onLoginPage
        finishButton.isEnabled = ready
        finishButton.alpha = if (ready) 1f else 0.45f
        titleView.text = when {
            ready -> "教务会话已就绪"
            onLoginPage -> "请完成学校统一认证"
            currentTitle.isNotBlank() -> currentTitle.take(24)
            else -> "WebVPN 登录"
        }
    }

    private fun finishWithSession() {
        val base = extractBaseUrl(currentUrl)
        if (base == null) {
            Toast.makeText(this, "请先进入教务系统（地址中含 /jwglxt/）", Toast.LENGTH_SHORT).show()
            return
        }
        val cookieManager = CookieManager.getInstance()
        val cookie = cookieManager.getCookie(currentUrl).orEmpty()
        if (cookie.isBlank()) {
            Toast.makeText(this, "当前页面没有登录会话，请重新登录教务系统", Toast.LENGTH_SHORT).show()
            return
        }
        cookieManager.flush()
        val data = Intent().apply {
            putExtra(EXTRA_BASE_URL, base)
            putExtra(EXTRA_COOKIE, cookie)
            putExtra(EXTRA_CSRF, "")
            putExtra(EXTRA_USER_AGENT, webView.settings.userAgentString.orEmpty())
            putExtra(EXTRA_CURRENT_URL, currentUrl)
        }
        setResult(RESULT_OK, data)
        finish()
    }

    private fun finishCanceled() {
        setResult(RESULT_CANCELED)
        finish()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
