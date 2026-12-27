package com.schedule.rachelding.ui.profile

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 选完相册照片后的头像裁剪。
 *
 * 裁剪框就是头像的圆形区域：图片默认铺满圆形框，双指缩放、单指拖动，
 * 确认后从原图取出圆形框对应的正方形区域，再以 512×512 保存。
 * 裁剪只发生在本机，不上传。
 */
@Composable
internal fun AvatarCropDialog(
    uri: Uri,
    onDismiss: () -> Unit,
    onDone: (Bitmap) -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val cropDp = (minOf(configuration.screenWidthDp, configuration.screenHeightDp) * 0.78f).dp
    val cropPx = with(density) { cropDp.toPx() }

    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(uri) { mutableStateOf(false) }
    var zoom by remember(uri) { mutableStateOf(1f) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(uri) {
        val decoded = withContext(Dispatchers.IO) {
            runCatching { decodeAvatarSource(context, uri) }.getOrNull()
        }
        bitmap = decoded
        loadFailed = decoded == null
    }

    fun complete() {
        val source = bitmap ?: return
        val base = max(cropPx / source.width, cropPx / source.height)
        val effective = base * zoom
        val srcSize = (cropPx / effective).roundToInt()
            .coerceIn(1, minOf(source.width, source.height))
        val srcX = ((source.width - srcSize) / 2f - offset.x / effective)
            .roundToInt().coerceIn(0, source.width - srcSize)
        val srcY = ((source.height - srcSize) / 2f - offset.y / effective)
            .roundToInt().coerceIn(0, source.height - srcSize)
        val cropped = Bitmap.createBitmap(source, srcX, srcY, srcSize, srcSize)
        val scaled = if (srcSize == 512) cropped else {
            Bitmap.createScaledBitmap(cropped, 512, 512, true).also {
                if (it !== cropped) cropped.recycle()
            }
        }
        onDone(scaled)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) {
                    Text("取消", color = Color.White, fontSize = 14.sp)
                }
                Text(
                    "裁剪头像",
                    modifier = Modifier.weight(1f),
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(onClick = { complete() }, enabled = bitmap != null) {
                    Text(
                        "完成",
                        color = if (bitmap != null) Color(0xFF7CB8FF) else Color.Gray,
                        fontSize = 14.sp,
                    )
                }
            }

            Box(
                Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    bitmap == null && !loadFailed -> CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        color = Color.White,
                    )

                    loadFailed -> Text("图片读取失败，请重新选择", color = Color.White, fontSize = 14.sp)

                    else -> {
                        val image = bitmap!!.asImageBitmap()
                        Box(
                            Modifier
                                .size(cropDp)
                                .clip(CircleShape)
                                .border(2.dp, Color.White.copy(alpha = 0.9f), CircleShape)
                                .pointerInput(bitmap) {
                                    detectTransformGestures { _, pan, gestureZoom, _ ->
                                        val newZoom = (zoom * gestureZoom).coerceIn(1f, 3f)
                                        val base = max(cropPx / image.width, cropPx / image.height)
                                        val effective = base * newZoom
                                        val maxX = ((image.width * effective - cropPx) / 2f)
                                            .coerceAtLeast(0f)
                                        val maxY = ((image.height * effective - cropPx) / 2f)
                                            .coerceAtLeast(0f)
                                        zoom = newZoom
                                        offset = Offset(
                                            (offset.x + pan.x).coerceIn(-maxX, maxX),
                                            (offset.y + pan.y).coerceIn(-maxY, maxY),
                                        )
                                    }
                                },
                        ) {
                            Canvas(Modifier.fillMaxSize()) {
                                val base = max(size.width / image.width, size.height / image.height)
                                val scale = base * zoom
                                val width = image.width * scale
                                val height = image.height * scale
                                val left = (size.width - width) / 2f + offset.x
                                val top = (size.height - height) / 2f + offset.y
                                drawImage(
                                    image = image,
                                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                                    dstSize = IntSize(width.roundToInt(), height.roundToInt()),
                                    filterQuality = FilterQuality.High,
                                )
                            }
                        }
                    }
                }
            }
            Text(
                "双指缩放 · 拖动调整位置；裁剪区域就是头像",
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 12.sp,
            )
        }
    }
}

private fun decodeAvatarSource(context: android.content.Context, uri: Uri): Bitmap? {
    if (Build.VERSION.SDK_INT >= 28) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val maxDim = max(info.size.width, info.size.height)
            if (maxDim > 2048) decoder.setTargetSampleSize((maxDim + 2047) / 2048)
        }
    }

    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / sample > 2048) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, options)
    }
}
