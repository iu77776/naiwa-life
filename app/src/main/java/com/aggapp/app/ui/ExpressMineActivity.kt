package com.aggapp.app.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.aggapp.app.ui.theme.AggTheme
import com.schedule.rachelding.ui.common.SyncSystemBarIcons

/**
 * 快递账号管理页（原快递模块的「我的」）。
 *
 * 入口已移到主 App「我的 → 校园服务 → 快递账户」，这里只负责承载原有 MineScreen。
 */
class ExpressMineActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AggTheme {
                SyncSystemBarIcons()
                MineScreen()
            }
        }
    }
}
