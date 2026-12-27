package com.schedule.rachelding.ui.life

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aggapp.app.ui.ExpressScreen
import com.aggapp.app.ui.theme.AggTheme
import com.schedule.rachelding.ui.theme.BrandGreen
import com.schedule.rachelding.ui.theme.CardWhite
import com.schedule.rachelding.ui.theme.InkMid
import com.schedule.rachelding.ui.theme.appBackground
import com.schedule.rachelding.ui.theme.cds.CdsRadius
import com.schedule.rachelding.ui.theme.cds.CdsSpace
import com.schedule.rachelding.ui.theme.cds.CdsIcons
import com.schedule.rachelding.ui.ujing.UJingScreen
import com.schedule.rachelding.ui.ujing.UJingViewModel

/**
 * 底部「生活」tab：U净和快递两个板块。
 *
 * U净继续用原页面；快递内嵌 ExpressScreen 的列表页。原快递完整模块（身份码/我的）
 * 仍可通过常用应用的「快递」入口打开，不丢功能。
 */
@Composable
fun LifeScreen(
    ujingModel: UJingViewModel,
    section: Int,
    onSectionChange: (Int) -> Unit,
    onOpenPickupCode: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(appBackground())
            .statusBarsPadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = CdsSpace.lg, vertical = CdsSpace.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LifeSectionTab("U净", selected = section == 0, Modifier.weight(1f)) {
                onSectionChange(0)
            }
            Spacer(Modifier.width(CdsSpace.sm))
            LifeSectionTab("快递", selected = section == 1, Modifier.weight(1f)) {
                onSectionChange(1)
            }
            if (section == 1) {
                Spacer(Modifier.width(CdsSpace.sm))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(CdsRadius.xl))
                        .background(CardWhite)
                        .clickable(onClick = onOpenPickupCode)
                        .padding(horizontal = 12.dp, vertical = CdsSpace.sm),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Icon(
                            CdsIcons.QrCodeScanner,
                            contentDescription = null,
                            tint = BrandGreen,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "取件码",
                            color = BrandGreen,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (section == 1) {
                AggTheme { ExpressScreen(embedded = true) }
            } else {
                UJingScreen(model = ujingModel, embedded = true)
            }
        }
    }
}

@Composable
private fun LifeSectionTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(CdsRadius.xl))
            .background(if (selected) BrandGreen else CardWhite)
            .clickable(onClick = onClick)
            .padding(vertical = CdsSpace.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Color.White else InkMid,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
