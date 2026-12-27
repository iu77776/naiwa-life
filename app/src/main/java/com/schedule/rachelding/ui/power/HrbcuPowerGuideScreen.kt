package com.schedule.rachelding.ui.power

import android.content.Intent
import android.content.ComponentName
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.schedule.rachelding.ui.theme.BrandGreen
import com.schedule.rachelding.ui.theme.CardWhite
import com.schedule.rachelding.ui.theme.InkDark
import com.schedule.rachelding.ui.theme.InkGray
import com.schedule.rachelding.ui.theme.InkMid
import com.schedule.rachelding.ui.theme.appBackground
import com.schedule.rachelding.ui.theme.cds.CdsIcons
import com.schedule.rachelding.ui.theme.cds.CdsRadius
import com.schedule.rachelding.ui.theme.cds.CdsSpace
import com.schedule.rachelding.ui.theme.cds.CdsType
import com.schedule.rachelding.ui.theme.cds.cdsTopHighlight

/**
 * 哈商大电费：官方入口在财务处微信公众号，没有公开网页/API。
 *
 * 这里做官方步骤指引，避免继续展示天工「慧新E校」的绑定/余额界面；
 * 真正的认证、购电和支付仍在微信「哈尔滨商业大学财务处」里完成。
 */
@Composable
fun HrbcuPowerGuideScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    BackHandler(enabled = true) { onBack() }

    Column(
        Modifier.fillMaxSize().background(appBackground()).statusBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = CdsSpace.lg, vertical = CdsSpace.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(CdsRadius.xl))
                    .clickable { onBack() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(CdsIcons.ArrowBack, "返回", tint = InkDark, modifier = Modifier.size(21.dp))
            }
            Text(
                "哈商大电费",
                modifier = Modifier.padding(start = CdsSpace.sm),
                fontSize = CdsType.titleLg,
                fontWeight = FontWeight.SemiBold,
                color = InkDark,
            )
        }

        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = CdsSpace.lg),
            verticalArrangement = Arrangement.spacedBy(CdsSpace.md),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CdsRadius.xxl))
                    .background(CardWhite).cdsTopHighlight()
                    .padding(CdsSpace.lg),
            ) {
                Text(
                    "学校官方缴费入口",
                    fontSize = CdsType.title,
                    fontWeight = FontWeight.Bold,
                    color = InkDark,
                )
                Spacer(Modifier.size(CdsSpace.xs))
                Text(
                    "寝室电费通过「哈尔滨商业大学财务处」微信公众号缴纳，App 目前只做步骤指引，余额和充值请在微信里完成。",
                    fontSize = CdsType.bodySm,
                    lineHeight = 19.sp,
                    color = InkMid,
                )
                Spacer(Modifier.size(CdsSpace.md))
                GuideStep("1", "微信搜索并关注「哈尔滨商业大学财务处」公众号。")
                GuideStep("2", "公众号菜单：学生服务 → 学生认证（首次使用，用本人微信操作）。")
                GuideStep("3", "学生服务 → 其他缴费 → 寝室购电。")
                GuideStep("4", "绑定你的房间号，然后查询余额或充值。")
                Spacer(Modifier.size(CdsSpace.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(CdsSpace.xs)) {
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString("哈尔滨商业大学财务处"))
                        Toast.makeText(context, "已复制公众号名称", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("复制公众号名称", fontSize = CdsType.bodySm, color = BrandGreen)
                    }
                    TextButton(onClick = {
                        val candidates = listOfNotNull(
                            context.packageManager.getLaunchIntentForPackage("com.tencent.mm"),
                            Intent(Intent.ACTION_MAIN).apply {
                                addCategory(Intent.CATEGORY_LAUNCHER)
                                setPackage("com.tencent.mm")
                            },
                            Intent(Intent.ACTION_VIEW, Uri.parse("weixin://")),
                            Intent().setComponent(
                                ComponentName("com.tencent.mm", "com.tencent.mm.ui.LauncherUI")
                            ),
                        )
                        var opened = false
                        for (intent in candidates) {
                            val ok = runCatching {
                                context.startActivity(
                                    Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }.isSuccess
                            if (ok) {
                                opened = true
                                break
                            }
                        }
                        if (!opened) {
                            Toast.makeText(
                                context, "未找到微信，请手动打开微信", Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }) {
                        Text("打开微信", fontSize = CdsType.bodySm, color = BrandGreen)
                    }
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CdsRadius.xxl))
                    .background(CardWhite)
                    .padding(CdsSpace.lg),
            ) {
                Text(
                    "提示",
                    fontSize = CdsType.body,
                    fontWeight = FontWeight.SemiBold,
                    color = InkDark,
                )
                Spacer(Modifier.size(CdsSpace.xs))
                Text(
                    "每间寝室每月有基础免费电量，超出部分按哈尔滨居民电价自费购电；余额不足约 5 度时会提前断电报警，建议提前充值。具体以学校最新通知为准。",
                    fontSize = CdsType.bodySm,
                    lineHeight = 19.sp,
                    color = InkGray,
                )
                Spacer(Modifier.size(CdsSpace.sm))
                Text(
                    "受功能限制，暂无法提供 App 内缴费服务，请在微信官方公众号完成。",
                    fontSize = CdsType.bodySm,
                    lineHeight = 19.sp,
                    color = InkGray,
                )
            }
        }
    }
}

@Composable
private fun GuideStep(number: String, text: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = CdsSpace.xs),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            number,
            modifier = Modifier.padding(end = CdsSpace.sm),
            fontSize = CdsType.bodySm,
            fontWeight = FontWeight.Bold,
            color = BrandGreen,
        )
        Text(text, fontSize = CdsType.bodySm, lineHeight = 19.sp, color = InkMid)
    }
}
