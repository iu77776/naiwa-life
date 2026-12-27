package com.schedule.rachelding.ui.agenda

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.schedule.rachelding.data.WeatherRepository
import com.schedule.rachelding.data.local.AppSettings
import com.schedule.rachelding.ui.theme.BrandGreen
import com.schedule.rachelding.ui.theme.CardWhite
import com.schedule.rachelding.ui.theme.InkDark
import com.schedule.rachelding.ui.theme.InkGray
import com.schedule.rachelding.ui.theme.InkMid
import com.schedule.rachelding.ui.theme.cds.CdsBorder
import com.schedule.rachelding.ui.theme.cds.CdsIcons
import com.schedule.rachelding.ui.theme.cds.CdsRadius
import com.schedule.rachelding.ui.theme.cds.CdsSpace
import com.schedule.rachelding.ui.theme.cds.CdsType
import com.schedule.rachelding.ui.theme.cds.cdsTopHighlight
import kotlin.math.roundToInt

/**
 * 首页今日天气。
 *
 * 定位优先：读取设备当前位置 → 反查城市 → Open-Meteo。没有定位权限且没填
 * 手动城市时只显示授权入口，不拿一个无关城市凑数；手动城市是设置里的兜底。
 * 天气内容只在定位成功后请求，不依赖课表。
 */
@Composable
internal fun HomeWeatherCard(
    settings: AppSettings,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var permission by remember { mutableStateOf(WeatherRepository.hasLocationPermission(context)) }
    var reload by remember { mutableStateOf(0) }
    var weather by remember { mutableStateOf<WeatherRepository.WeatherNow?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val manual = settings.weatherLat != 0.0 && settings.weatherLon != 0.0

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permission = WeatherRepository.hasLocationPermission(context)
        reload++
    }

    LaunchedEffect(
        permission,
        manual,
        settings.weatherLat,
        settings.weatherLon,
        settings.weatherCity,
        reload,
    ) {
        if (!permission && !manual) {
            weather = null
            loading = false
            error = null
            return@LaunchedEffect
        }
        loading = true
        error = null
        val result = WeatherRepository.fetch(context, settings, allowLocation = permission)
        if (result != null) {
            weather = result
        } else if (weather == null) {
            error = if (permission) "没有读到当前位置，请稍后重试" else "没有权限读取当前位置天气"
        }
        loading = false
    }

    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CdsRadius.composer))
            .background(CardWhite)
            .cdsTopHighlight()
            .border(0.5.dp, CdsBorder.hairline, RoundedCornerShape(CdsRadius.composer))
            .padding(CdsSpace.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                CdsIcons.Cloud,
                contentDescription = null,
                tint = BrandGreen,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(CdsSpace.xs))
            Text(
                "今日天气",
                fontSize = CdsType.title,
                fontWeight = FontWeight.Bold,
                color = InkDark,
            )
            Spacer(Modifier.weight(1f))
            weather?.let { w ->
                Text(
                    w.placeName.ifBlank { "当前位置" },
                    fontSize = CdsType.caption,
                    color = InkGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(CdsSpace.xs))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(enabled = !loading) { reload++ }
                        .padding(horizontal = CdsSpace.xs, vertical = CdsSpace.hairline),
                ) {
                    Text("刷新", fontSize = CdsType.caption, color = BrandGreen)
                }
            }
        }

        when {
            weather != null -> {
                val w = weather!!
                Spacer(Modifier.height(CdsSpace.md))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(w.emoji, fontSize = 44.sp)
                    Spacer(Modifier.width(CdsSpace.sm))
                    Column {
                        Text(
                            "${w.temperature.roundToInt()}°",
                            fontSize = CdsType.numLg,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = BrandGreen,
                        )
                        Text(
                            w.description.ifBlank { "当前天气" },
                            fontSize = CdsType.bodySm,
                            color = InkMid,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) {
                        w.high?.let {
                            WeatherLine("最高 ${it.roundToInt()}°", InkDark)
                        }
                        w.low?.let {
                            WeatherLine("最低 ${it.roundToInt()}°", InkGray)
                        }
                    }
                }
                if (w.advice.isNotBlank()) {
                    Spacer(Modifier.height(CdsSpace.xs))
                    Text(
                        "带伞提醒：${w.advice}",
                        fontSize = CdsType.caption,
                        color = BrandGreen,
                    )
                }
                Spacer(Modifier.height(CdsSpace.md))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(CdsSpace.sm),
                ) {
                    WeatherMetric("体感", w.apparent?.let { "${it.roundToInt()}°" } ?: "—", Modifier.weight(1f))
                    WeatherMetric("湿度", w.humidity?.let { "$it%" } ?: "—", Modifier.weight(1f))
                    WeatherMetric(
                        "风速",
                        w.windSpeed?.let { "%.0f km/h".format(it) } ?: "—",
                        Modifier.weight(1f),
                    )
                }
            }

            loading -> {
                Spacer(Modifier.height(CdsSpace.md))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = InkMid,
                    )
                    Spacer(Modifier.width(CdsSpace.sm))
                    Text(
                        "正在获取当前位置天气…",
                        fontSize = CdsType.bodySm,
                        color = InkMid,
                    )
                }
            }

            permission || manual -> {
                Spacer(Modifier.height(CdsSpace.md))
                Text(
                    error ?: "暂时没读到当前位置的天气",
                    fontSize = CdsType.bodySm,
                    color = InkMid,
                )
                TextButton(onClick = { reload++ }, enabled = !loading) {
                    Text("重新读取", fontSize = CdsType.bodySm, color = BrandGreen)
                }
            }

            else -> {
                Spacer(Modifier.height(CdsSpace.md))
                Text(
                    "允许定位后，显示你所在位置的今日天气。",
                    fontSize = CdsType.bodySm,
                    color = InkMid,
                )
                TextButton(
                    onClick = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            )
                        )
                    },
                ) {
                    Text("允许定位", fontSize = CdsType.bodySm, color = BrandGreen)
                }
            }
        }
    }
}

@Composable
private fun WeatherLine(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(text, fontSize = CdsType.bodySm, color = color)
}

@Composable
private fun WeatherMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = CdsType.caption, color = InkGray)
        Spacer(Modifier.height(CdsSpace.hairline))
        Text(value, fontSize = CdsType.bodySm, fontWeight = FontWeight.Medium, color = InkDark)
    }
}
