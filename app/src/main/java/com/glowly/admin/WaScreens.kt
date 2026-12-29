package com.glowly.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val WA_KINDS = listOf(
    "confirm" to "تأكيد الطلب",
    "ship" to "الشحن والبوليصة",
    "deliver" to "التسليم"
)

/** رسائل واتساب الجاهزة — قابلة للتعديل، وبتتحفظ على الجهاز. */
@Composable
fun WaMessagesScreen(onBack: () -> Unit) {
    androidx.activity.compose.BackHandler { onBack() }
    val ctx = LocalContext.current
    var editing by remember { mutableStateOf<String?>(null) }
    var texts by remember { mutableStateOf(WA_KINDS.associate { (k, _) -> k to WaTemplates.get(ctx, k) }) }

    Column(Modifier.fillMaxSize().background(Bg)) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircleButton(Icons.Filled.ArrowBack, onClick = onBack, size = 48.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("رسائل واتساب الجاهزة", color = Text1, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("النص بيتعدل من هنا وبيتحفظ على جهازك", color = Text2, fontSize = 12.5.sp)
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Text(
                        "المتغيرات اللي بتتغير لوحدها: {الاسم} · {الكود} · {الإجمالي} · {الشركة} · {البوليصة}",
                        color = Text2, fontSize = 12.sp, lineHeight = 19.sp
                    )
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
            items(WA_KINDS.size) { idx ->
                val (kind, label) = WA_KINDS[idx]
                AppCard(Modifier.fillMaxWidth(), onClick = { editing = kind }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        Text("تعديل", color = Accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        WaTemplates.render(
                            texts[kind] ?: "", "سارة", "GLW-1247", 498.0, "أرامكس", "AWB123"
                        ),
                        color = Text2, fontSize = 12.5.sp, lineHeight = 19.sp
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    val kind = editing
    if (kind != null) {
        var draft by remember(kind) { mutableStateOf(texts[kind] ?: WaTemplates.get(ctx, kind)) }
        androidx.compose.ui.window.Dialog(onDismissRequest = { editing = null }) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Surface).padding(18.dp)
            ) {
                Text("تعديل الرسالة", color = Text1, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 140.dp).clip(RoundedCornerShape(16.dp))
                        .background(Surface).border(1.dp, Border, RoundedCornerShape(16.dp))
                        .padding(12.dp)
                ) {
                    BasicTextField(
                        value = draft, onValueChange = { draft = it },
                        textStyle = TextStyle(color = Text1, fontSize = 14.sp, lineHeight = 22.sp),
                        cursorBrush = SolidColor(Accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("حفظ", onClick = {
                        WaTemplates.set(ctx, kind, draft)
                        texts = texts + (kind to WaTemplates.get(ctx, kind))
                        editing = null
                    }, modifier = Modifier.weight(1f))
                    SecondaryButton("رجّعي الأصلي", onClick = {
                        WaTemplates.reset(ctx, kind)
                        texts = texts + (kind to WaTemplates.get(ctx, kind))
                        editing = null
                    }, height = 48.dp, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
