package com.glowly.admin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** تشخيص الشبكة: بيوري السيرفر اللي التطبيق بيستخدمه ونتيجة اتصال حقيقي. */
@Composable
fun NetDiagScreen(onBack: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf("بنجرّب الاتصال…") }
    var busy by remember { mutableStateOf(false) }

    fun run() {
        if (busy) return
        busy = true
        report = "بنجرّب الاتصال…"
        scope.launch {
            val r = withContext(Dispatchers.IO) { Supabase.diag() }
            report = r
            busy = false
        }
    }

    androidx.compose.runtime.LaunchedEffect(Unit) { run() }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(30.dp))
        Text("تشخيص الشبكة", color = Text1, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            "بنحلّل اسم السيرفر ونجرّب اتصال حقيقي. لو التحليل فشل، المشكلة في شبكة الموبايل مش في التطبيق.",
            color = Text2, fontSize = 12.5.sp, lineHeight = 19.sp
        )
        Spacer(Modifier.height(16.dp))
        AppCard(Modifier.fillMaxWidth()) {
            Text(report, color = Text1, fontSize = 11.5.sp, lineHeight = 18.sp, fontFamily = FontFamily.Monospace)
        }
        Spacer(Modifier.height(14.dp))
        TextButton(enabled = !busy, onClick = { run() }) {
            Text(if (busy) "بنجرّب…" else "جربي تاني", color = Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        TextButton(onClick = {
            runCatching {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Glowly net", report))
            }
        }) { Text("انسخي التقرير", color = Text2, fontSize = 12.5.sp) }
        val lastErr = remember { Diag.savedCrash(ctx) }
        if (lastErr.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text("آخر خطأ محفوظ على الجهاز:", color = Text1, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            AppCard(Modifier.fillMaxWidth()) {
                Text(
                    lastErr.take(700),
                    color = Text2, fontSize = 10.sp, lineHeight = 15.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
        onBack?.let {
            TextButton(onClick = it) { Text("رجوع", color = Text2, fontSize = 13.sp) }
        }
    }
}
