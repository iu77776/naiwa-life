package com.schedule.rachelding.widget

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.schedule.rachelding.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Widget 真机预览（QA 用）：用与桌面完全相同的渲染管线输出 2×2 / 4×2 实际 RemoteViews，
 * 便于在 App 内快速核对明暗模式与各动态状态，无需反复钉到桌面。
 *
 * 演示模式：adb shell am start -n com.schedule.rachelding/.widget.WidgetPreviewActivity
 *          -e demo active|soon|urgent|next|gap|over|noclass（重复调用走 onNewIntent 即时切换）
 */
class WidgetPreviewActivity : ComponentActivity() {

    private lateinit var slotSmall: LinearLayout
    private lateinit var slotMedium: LinearLayout
    private var mediumWidthDp = 360

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val root = ScrollView(this).apply {
            setBackgroundColor(ContextCompat.getColor(this@WidgetPreviewActivity, R.color.window_background))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }
        root.addView(column)
        setContentView(root)

        column.addView(TextView(this).apply {
            text = "桌面小组件"
            textSize = 22f
            // 用系统默认文字色，避免主题切换时变成纯黑/纯白撞色
            setTextColor(if (isDarkUi()) android.graphics.Color.WHITE else android.graphics.Color.BLACK)
            setPadding(0, dp(4), 0, dp(4))
        })
        column.addView(TextView(this).apply {
            text = "选择下面两种样式之一，按“如何添加到桌面”的步骤添加。"
            textSize = 13f
            setTextColor(if (isDarkUi()) android.graphics.Color.LTGRAY else android.graphics.Color.DKGRAY)
            setPadding(0, 0, 0, dp(2))
        })

        fun label(text: String): TextView = TextView(this).apply {
            this.text = text
            textSize = 13f
            setPadding(0, dp(18), 0, dp(8))
        }
        // 固定标准比例：2×2 正方形、4×2 横长条（2:1）
        column.addView(label("2×2 · 小尺寸核心"))
        slotSmall = LinearLayout(this).apply { id = View.generateViewId() }
        column.addView(slotSmall, LinearLayout.LayoutParams(dp(180), dp(180)))
        column.addView(label("4×2 · 信息增强"))
        slotMedium = LinearLayout(this).apply { id = View.generateViewId() }
        mediumWidthDp = (resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt() - 32
        column.addView(
            slotMedium,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(mediumWidthDp / 2)),
        )

        column.addView(label("如何添加到桌面"))
        listOf(
            "第一步：进入桌面编辑状态" to
                "长按手机桌面空白区域，进入编辑状态，点击「编辑/添加工具」或「添加小组件」，打开小组件库。",
            "第二步：添加奶娃生活小组件" to
                "在小组件库里找到「奶娃生活」/「下一节课」，按自己的偏好选择 2×2 或 4×2 尺寸，添加到桌面即可。",
        ).forEach { (title, body) ->
            column.addView(TextView(this).apply {
                text = title
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(if (isDarkUi()) android.graphics.Color.WHITE else android.graphics.Color.BLACK)
                setPadding(0, dp(14), 0, dp(4))
            })
            column.addView(TextView(this).apply {
                text = body
                textSize = 13f
                setLineSpacing(0f, 1.2f)
                setTextColor(if (isDarkUi()) android.graphics.Color.LTGRAY else android.graphics.Color.DKGRAY)
            })
        }
        column.addView(TextView(this).apply {
            text = "不同手机桌面的入口名称可能不同；找不到时可在桌面设置里搜索「小组件」或「添加工具」。"
            textSize = 12f
            setLineSpacing(0f, 1.2f)
            setTextColor(if (isDarkUi()) android.graphics.Color.GRAY else android.graphics.Color.GRAY)
            setPadding(0, dp(16), 0, 0)
        })

        renderDemo(intent?.getStringExtra("demo"))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        renderDemo(intent?.getStringExtra("demo"))
    }

    /** 用与桌面一致的渲染管线输出指定（或真实）状态的 2×2 / 4×2 */
    private fun renderDemo(demoKind: String?) {
        val app = applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            val snap = if (demoKind != null) {
                WidgetData.demoSnapshot(demoKind)
            } else {
                WidgetData.load(app)
            }
            val weather = WidgetWeather.cached(app)
            val small = WidgetRenderer.render(this@WidgetPreviewActivity, medium = false, snap, weather, 180)
            val medium = WidgetRenderer.render(this@WidgetPreviewActivity, medium = true, snap, weather, mediumWidthDp)
            runOnUiThread {
                slotSmall.removeAllViews()
                slotMedium.removeAllViews()
                slotSmall.addView(small.apply(this@WidgetPreviewActivity, slotSmall))
                slotMedium.addView(medium.apply(this@WidgetPreviewActivity, slotMedium))
            }
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun isDarkUi(): Boolean =
        (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
}
