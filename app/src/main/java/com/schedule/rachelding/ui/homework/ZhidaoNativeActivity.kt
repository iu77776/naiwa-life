package com.schedule.rachelding.ui.homework

import android.content.Intent
import android.os.Bundle
import android.webkit.CookieManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.schedule.rachelding.ui.common.SyncSystemBarIcons
import com.schedule.rachelding.ui.theme.TimetableTheme
import com.schedule.rachelding.ui.theme.cds.CdsType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal sealed interface ZhidaoUiState {
    data object NoLogin : ZhidaoUiState
    data object Loading : ZhidaoUiState
    data class Error(val message: String) : ZhidaoUiState
    data class Loaded(val items: List<ZhidaoApi.Item>) : ZhidaoUiState
}

/**
 * 智慧树/知到 只读面板。
 *
 * 登录态复用 App 内 WebView，用户登录一次后直接看列表；[showHeader] 只在独立 Activity
 * 中使用，放进作业页时由外层学习通/智慧树来源切换栏统一提供返回和刷新。
 */
@Composable
internal fun ZhidaoPanel(
    modifier: Modifier = Modifier,
    refreshKey: Int = 0,
    showHeader: Boolean = false,
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    var state by remember { mutableStateOf<ZhidaoUiState>(ZhidaoUiState.Loading) }
    var localRefresh by remember { mutableStateOf(0) }
    val loginLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { localRefresh++ }

    fun openLogin() {
        loginLauncher.launch(Intent(context, ZhidaoHomeworkActivity::class.java))
    }

    LaunchedEffect(refreshKey, localRefresh) {
        if (!hasZhidaoLoginCookie()) {
            state = ZhidaoUiState.NoLogin
            return@LaunchedEffect
        }
        state = ZhidaoUiState.Loading
        val cm = CookieManager.getInstance()
        val hosts = listOf(
            "www.zhihuishu.com",
            "studentexam-api.zhihuishu.com",
            "appcomm-user.zhihuishu.com",
            "onlineservice-api.zhihuishu.com",
            "onlineexamh5new.zhihuishu.com",
            "cloudapi.polymas.com",
        )
        val cookies = hosts.associateWith { cm.getCookie("https://$it").orEmpty() }
        val result = runCatching {
            withTimeout(60_000) {
                withContext(Dispatchers.IO) { ZhidaoApi(cookies).fetchAll() }
            }
        }
        state = result.fold(
            onSuccess = { ZhidaoUiState.Loaded(it) },
            onFailure = {
                ZhidaoUiState.Error(
                    if (it is TimeoutCancellationException) "读取智慧树超时，请重试"
                    else it.message ?: "读取智慧树作业失败",
                )
            },
        )
    }

    Box(modifier.fillMaxSize().background(HwColor.bg)) {
        Column(Modifier.fillMaxSize()) {
            if (showHeader) {
                HwTopBar(title = "智慧树作业", onBack = onBack) {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(HwColor.brandSoft)
                            .clickable { localRefresh++ }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "刷新",
                            color = HwColor.brandOnSoft,
                            fontSize = CdsType.label,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
            when (val current = state) {
                ZhidaoUiState.NoLogin -> NoLogin { openLogin() }
                ZhidaoUiState.Loading -> Loading("正在读取智慧树作业和考试…")
                is ZhidaoUiState.Error -> ErrorState(
                    message = current.message,
                    onRetry = { localRefresh++ },
                    onLogin = { openLogin() },
                )
                is ZhidaoUiState.Loaded -> Loaded(current.items)
            }
        }
    }
}

internal fun hasZhidaoLoginCookie(): Boolean {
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

/** 独立启动时用（主流程已并入作业页的来源切换）。 */
class ZhidaoNativeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TimetableTheme {
                SyncSystemBarIcons()
                ZhidaoPanel(showHeader = true, onBack = { finish() })
            }
        }
    }
}

@Composable
private fun NoLogin(onLogin: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("还没有登录智慧树", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = HwColor.ink)
        Spacer(Modifier.height(10.dp))
        Text(
            "在 App 内登录一次后，这里会直接显示智慧树里的作业和考试；只读，不会提交或修改。",
            fontSize = CdsType.bodySm,
            color = HwColor.sub,
            lineHeight = 20.sp,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onLogin) { Text("登录智慧树") }
        Spacer(Modifier.height(10.dp))
        Text("登录成功后会自动返回并刷新", fontSize = CdsType.bodySm, color = HwColor.muted)
    }
}

@Composable
private fun Loading(text: String) {
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(color = HwColor.brandFill)
        Spacer(Modifier.height(12.dp))
        Text(text, color = HwColor.sub, fontSize = CdsType.bodySm)
    }
}

@Composable
private fun ErrorState(message: String, onRetry: () -> Unit, onLogin: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("读取失败", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = HwColor.ink)
        Spacer(Modifier.height(8.dp))
        Text(message, fontSize = CdsType.bodySm, color = HwColor.sub, lineHeight = 20.sp)
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onRetry) { Text("重试") }
            Button(onClick = onLogin) { Text("重新登录") }
        }
    }
}

private data class FilterOption(val id: Int, val label: String)

@Composable
private fun Loaded(items: List<ZhidaoApi.Item>) {
    var filter by remember { mutableStateOf(0) }
    val counts = remember(items) {
        listOf(
            items.size,
            items.count { !it.done && !it.expired },
            items.count { it.done },
            items.count { it.expired },
        )
    }
    val filtered = remember(items, filter) {
        when (filter) {
            1 -> items.filter { !it.done && !it.expired }
            2 -> items.filter { it.done }
            3 -> items.filter { it.expired }
            else -> items
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(HwColor.card)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                FilterOption(0, "全部"),
                FilterOption(1, "未完成"),
                FilterOption(2, "已完成"),
                FilterOption(3, "已过期"),
            ).forEach { option ->
                FilterChip(
                    selected = filter == option.id,
                    onClick = { filter = option.id },
                    label = { Text("${option.label} ${counts[option.id]}") },
                )
            }
        }
        Text(
            "来源：智慧树（知到） · 只读",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            fontSize = CdsType.bodySm,
            color = HwColor.muted,
        )
        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("这个筛选下没有作业或考试", color = HwColor.sub, fontSize = CdsType.bodySm)
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                items(filtered, key = { it.key }) { item -> ZhidaoItemCard(item) }
            }
        }
    }
}

@Composable
private fun ZhidaoItemCard(item: ZhidaoApi.Item) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = HwColor.card),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Badge("智慧树", HwColor.brandSoft, HwColor.brandOnSoft)
                Spacer(Modifier.width(6.dp))
                Badge(item.kind, HwColor.surfaceSubtle, HwColor.ink)
                Spacer(Modifier.weight(1f))
                val status = when {
                    item.done -> "已完成" to HwColor.success
                    item.expired -> "已过期" to HwColor.danger
                    else -> "未完成" to HwColor.warning
                }
                Badge(status.first, status.second.copy(alpha = 0.14f), status.second)
            }
            Spacer(Modifier.height(9.dp))
            Text(
                item.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = HwColor.ink,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(item.course, fontSize = CdsType.bodySm, color = HwColor.sub)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.endText?.let { "截止 ${formatDeadline(it)}" } ?: "无截止时间",
                    fontSize = CdsType.bodySm,
                    color = HwColor.muted,
                )
                if (item.answered >= 0 && item.problemNum > 0) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "已答 ${item.answered}/${item.problemNum}",
                        fontSize = CdsType.bodySm,
                        color = HwColor.muted,
                    )
                }
            }
            if (!item.score.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text("得分 ${item.score}", fontSize = CdsType.bodySm, color = HwColor.muted)
            }
        }
    }
}

@Composable
private fun Badge(text: String, bg: Color, fg: Color) {
    Box(
        Modifier.clip(RoundedCornerShape(999.dp)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

private fun formatDeadline(raw: String): String {
    val patterns = listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyy-MM-dd")
    for (p in patterns) {
        try {
            val d = SimpleDateFormat(p, Locale.CHINA).parse(raw) ?: continue
            return SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(d)
        } catch (_: Exception) {
        }
    }
    raw.toLongOrNull()?.let { value ->
        val ms = if (value < 100_000_000_000L) value * 1000 else value
        return SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(ms))
    }
    return raw
}
