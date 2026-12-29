package com.glowly.admin

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * قص صورة العين: بتعرض الصورة، تسحبي مربع على العين، والمقصوص بيتحفظ في eye_photo_url.
 * مفيش تحديث وهمي — بعد الرفع بنقرا الأوردر من السيرفر ونتأكد.
 */
@Composable
fun EyeCropDialog(
    orderId: String,
    sourceUrl: String,
    store: SessionStore?,
    onSaved: () -> Unit,
    onClose: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var loadErr by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var boxPx by remember { mutableStateOf(0f) }          // عرض منطقة العرض بالبكسل
    var squarePx by remember { mutableStateOf(0f) }       // ضلع المربع
    var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }

    LaunchedEffect(sourceUrl) {
        val b = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = Supabase.fetchBytes(sourceUrl)
                    ?: throw RuntimeException("مش قادر أنزّل الصورة")
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw RuntimeException("الصورة مش قابلة للقراءة")
            }
        }
        b.onSuccess { bmp ->
            bitmap = bmp
            squarePx = 0f // هيتحسب بعد ما نعرف المقاس
        }.onFailure { loadErr = it.message }
    }

    Dialog(onDismissRequest = { if (!busy) onClose() }) {
        Column(
            Modifier.fillMaxWidth().background(Surface).padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("اقصي صورة العين", color = Text1, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text("اسحبي المربع على العين وبعدها «اقصي».", color = Text2, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))

            val bmp = bitmap
            if (bmp == null) {
                Text(loadErr ?: "بنحمّل الصورة…", color = if (loadErr != null) StLateFg else Text2, fontSize = 12.5.sp)
            } else {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(bmp.width.toFloat() / bmp.height.toFloat())
                        .onSizeChanged { sz ->
                            boxPx = sz.width.toFloat()
                            if (squarePx == 0f) {
                                squarePx = sz.width * 0.55f
                                offset = androidx.compose.ui.geometry.Offset(
                                    (sz.width - squarePx) / 2f,
                                    (sz.height - squarePx) / 2f
                                )
                            }
                        }
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        Modifier
                            .offset { IntOffset(offset.x.roundToInt(), offset.y.roundToInt()) }
                            .size(with(density) { squarePx.toDp() })
                            .border(2.dp, Accent, androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .pointerInput(Unit) {
                                detectDragGestures { change, drag ->
                                    change.consume()
                                    val maxX = (boxPx - squarePx).coerceAtLeast(0f)
                                    val maxY = (boxPx * (bmp.height.toFloat() / bmp.width.toFloat()) - squarePx)
                                        .coerceAtLeast(0f)
                                    offset = androidx.compose.ui.geometry.Offset(
                                        (offset.x + drag.x).coerceIn(0f, maxX),
                                        (offset.y + drag.y).coerceIn(0f, maxY)
                                    )
                                }
                            }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text("حرّكي المربع بإصبعك", color = Text3, fontSize = 11.sp)
            }

            err?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = StLateFg, fontSize = 12.sp)
            }

            Spacer(Modifier.height(10.dp))
            androidx.compose.foundation.layout.Row {
                TextButton(onClick = { if (!busy) onClose() }) { Text("إلغاء", color = Text2) }
                Spacer(Modifier.weight(1f))
                TextButton(
                    enabled = !busy && bitmap != null && boxPx > 0f,
                    onClick = {
                        val bmp2 = bitmap ?: return@TextButton
                        busy = true
                        err = null
                        scope.launch {
                            val res = runCatching {
                                withContext(Dispatchers.IO) {
                                    val acc = store?.access ?: throw RuntimeException("مفيش جلسة")
                                    // تحويل إحداثيات العرض لبكسلات الصورة الأصلية
                                    val scale = bmp2.width / boxPx
                                    val left = (offset.x * scale).roundToInt().coerceIn(0, bmp2.width - 1)
                                    val top = (offset.y * scale).roundToInt().coerceIn(0, bmp2.height - 1)
                                    val side = (squarePx * scale).roundToInt()
                                        .coerceAtMost(minOf(bmp2.width - left, bmp2.height - top))
                                    val cropped = Bitmap.createBitmap(bmp2, left, top, side, side)
                                    val out = java.io.ByteArrayOutputStream()
                                    cropped.compress(Bitmap.CompressFormat.JPEG, 92, out)
                                    val bytes = out.toByteArray()
                                    val path = OrderPhotos.path(orderId, "eye-crop")
                                    Supabase.uploadObject(acc, OrderPhotos.BUCKET, path, bytes, "image/jpeg")
                                    Supabase.patchOrder(
                                        acc, orderId,
                                        org.json.JSONObject().put("eye_photo_url", path).put("updated_at", nowIso())
                                    )
                                    path
                                }
                            }
                            busy = false
                            res.onSuccess { onSaved(); onClose() }
                                .onFailure { err = it.message ?: "القص فشل" }
                        }
                    }
                ) { Text(if (busy) "بيقُص…" else "اقصي", color = Accent, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}
