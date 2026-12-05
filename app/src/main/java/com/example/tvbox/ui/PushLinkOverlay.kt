package com.example.tvbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.border
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.example.tvbox.net.PushServer
import com.example.tvbox.ui.theme.TvBoxColors
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/**
 * 扫码推送弹窗（和参考 App 一样）：左边二维码，右边说明 + 地址。
 * 手机扫码打开网页，粘贴地址提交，电视端立刻收到并生效。
 */
@Composable
fun PushLinkOverlay(
    title: String,
    initial: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler { onDismiss() }

    // 手机推过来的地址先落在这里，电视上点「确定」才真正生效
    var pushed by remember { mutableStateOf(initial) }
    // false = 只显示（聚焦也不弹键盘，遥控器按 OK 才进编辑态）
    var editing by remember { mutableStateOf(false) }

    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var address by remember { mutableStateOf("") }
    val scrimSource = remember { MutableInteractionSource() }
    val innerSource = remember { MutableInteractionSource() }
    val cancelRequester = remember { FocusRequester() }
    val textRequester = remember { FocusRequester() }
    val confirmRequester = remember { FocusRequester() }

    val server = remember {
        PushServer(title = title) { url ->
            pushed = url.trim()
        }
    }

    DisposableEffect(server) {
        server.start(scope)
        address = server.address
        onDispose { server.stop() }
    }

    // 一进来先把焦点放在输入框：扫完码能直接确认，也能手动改
    LaunchedEffect(Unit) { requestFocusWhenReady(textRequester) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color(0xCC000000))
            .clickable(interactionSource = scrimSource, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .background(TvBoxColors.Surface, RoundedCornerShape(8.dp))
                .clickable(interactionSource = innerSource, indication = null) {}
                .padding(22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QrCode(text = address, size = 220)
            Spacer(Modifier.width(22.dp))
            Column {
                Text(
                    text = "使用手机扫描二维码",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TvBoxColors.TextPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(text = "或于浏览器访问地址", fontSize = 14.sp, color = TvBoxColors.TextSecondary)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = address.ifBlank { "正在启动服务…" },
                    fontSize = 16.sp,
                    color = TvBoxColors.Accent,
                )
                Spacer(Modifier.height(10.dp))
                // 显示态：能聚焦、有白框，但不弹系统键盘；按 OK 才切到编辑态
                if (!editing) {
                    TvTile(
                        modifier = Modifier
                            .width(440.dp)
                            .height(48.dp)
                            .focusRequester(textRequester),
                        onClick = { editing = true },
                        radius = 8.dp,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                        background = TvBoxColors.SurfaceFocused,
                    ) {
                        Text(
                            text = pushed.ifBlank { "扫码推送，或按 OK 手动输入…" },
                            fontSize = 14.sp,
                            color = if (pushed.isBlank()) TvBoxColors.TextMuted else TvBoxColors.TextPrimary,
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                } else {
                var fieldFocused by remember { mutableStateOf(false) }
                androidx.compose.foundation.text.BasicTextField(
                    value = pushed,
                    onValueChange = { pushed = it },
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontSize = 15.sp,
                        color = TvBoxColors.TextPrimary,
                    ),
                    maxLines = 2,
                    modifier = Modifier
                        .width(440.dp)
                        .focusRequester(textRequester)
                        .onFocusChanged { fieldFocused = it.isFocused }
                        .background(TvBoxColors.SurfaceFocused, RoundedCornerShape(8.dp))
                        .then(
                            if (fieldFocused) {
                                Modifier.border(2.dp, TvBoxColors.BorderFocused, RoundedCornerShape(8.dp))
                            } else {
                                Modifier.border(1.dp, TvBoxColors.Surface, RoundedCornerShape(8.dp))
                            },
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    decorationBox = { innerTextField ->
                        if (pushed.isBlank()) {
                            Text(
                                text = "扫码推送，或聚焦这里手动输入…",
                                fontSize = 14.sp,
                                color = TvBoxColors.TextMuted,
                                maxLines = 2,
                            )
                        }
                        innerTextField()
                    },
                )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvChip(
                        text = "确定",
                        selected = true,
                        requester = confirmRequester,
                        small = true,
                        onClick = { if (pushed.isNotBlank()) onConfirm(pushed.trim()) },
                    )
                    TvChip(
                        text = "关闭",
                        selected = false,
                        requester = remember { FocusRequester() },
                        small = true,
                        onClick = onDismiss,
                    )
                }
            }
        }
    }
}

@Composable
private fun QrCode(text: String, size: Int) {
    val bitmap = remember(text) {
        if (text.isBlank()) {
            null
        } else {
            runCatching {
                val hints = mapOf(EncodeHintType.MARGIN to 1)
                val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
                val w = matrix.width
                val h = matrix.height
                val pixels = IntArray(w * h)
                for (y in 0 until h) {
                    for (x in 0 until w) {
                        pixels[y * w + x] = if (matrix.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
                    }
                }
                android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888).apply {
                    setPixels(pixels, 0, w, 0, 0, w, h)
                }
            }.getOrNull()
        }
    }

    Box(
        modifier = Modifier
            .size(size.dp)
            .background(androidx.compose.ui.graphics.Color.White, RoundedCornerShape(6.dp))
            .padding(10.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(text = "生成中…", fontSize = 13.sp, color = androidx.compose.ui.graphics.Color.Gray)
        }
    }
}
