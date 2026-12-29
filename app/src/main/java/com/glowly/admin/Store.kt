package com.glowly.admin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import org.json.JSONObject
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.OpenInNew

private const val STORE_URL = "https://glowly-store.pages.dev"

/** بيانات المتجر — كلها من حالة التطبيق الحقيقية، ومفيش أي تعديل بيتم من هنا. */
@Composable
fun StoreDataScreen(
    store: SessionStore? = null,
    previewRelease: JSONObject? = null,
    ordersCount: Int,
    productsCount: Int,
    customersCount: Int,
    costsCount: Int,
    versionName: String,
    lastSync: String,
    onBack: () -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val ctx = LocalContext.current
    var release by remember { mutableStateOf<JSONObject?>(previewRelease) }
    var releaseChecked by remember { mutableStateOf(previewRelease != null) }
    LaunchedEffect(store?.access) {
        if (previewRelease != null) return@LaunchedEffect
        val acc = store?.access
        if (acc.isNullOrBlank()) { releaseChecked = true; return@LaunchedEffect }
        release = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { Supabase.latestRelease(acc) }.getOrNull()
        }
        releaseChecked = true
    }

    fun copy(text: String, label: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(ctx, "اتنسخ", Toast.LENGTH_SHORT).show()
    }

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
                        Text("بيانات المتجر", color = Text1, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("جلوي · إكسسوارات وهدايا", color = Text2, fontSize = 13.sp)
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Text("لينك المتجر", color = Text2, fontSize = 12.5.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(STORE_URL, color = Text1, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                        CircleButton(
                            Icons.Outlined.ContentCopy,
                            onClick = { copy(STORE_URL, "لينك المتجر") },
                            size = 36.dp, tint = Text2
                        )
                        Spacer(Modifier.width(6.dp))
                        CircleButton(
                            Icons.Outlined.OpenInNew,
                            onClick = {
                                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(STORE_URL))) }
                            },
                            size = 36.dp, tint = Accent
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
            item { SectionTitle("الأرقام الحالية") }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    StatRow("الأوردرات", "$ordersCount")
                    StatRow("المنتجات", "$productsCount")
                    StatRow("العميلات", "$customersCount")
                    StatRow("منتجات مسجّل لها سعر جملة", "$costsCount")
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
            item { SectionTitle("التطبيق") }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    StatRow("نسخة التطبيق", versionName)
                    StatRow("آخر مزامنة", lastSync.ifBlank { "لسه ما اتزامنش" })
                    StatRow("الحساب", "حساب منار الإداري")
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
            item { SectionTitle("تحديثات التطبيق") }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    val latestCode = release?.optInt("version_code", 0) ?: 0
                    val latestName = release?.optString("version_name", "").orEmpty()
                    val newer = latestCode > BuildConfig.VERSION_CODE
                    Text(
                        when {
                            !releaseChecked -> "بيتأكد من آخر نسخة…"
                            newer -> "فيه نسخة أحدث: $latestName"
                            release == null -> "مفيش نسخة منشورة على السيرفر لسه"
                            else -> "التطبيق على آخر نسخة"
                        },
                        color = if (newer) Accent else Text1, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("النسخة اللي عندك: $versionName", color = Text2, fontSize = 12.5.sp)
                    if (newer) {
                        Spacer(Modifier.height(10.dp))
                        val path = release?.optString("apk_path", "").orEmpty()
                        PrimaryButton("نزّلي التحديث", {
                            val acc = store?.access
                            if (acc.isNullOrBlank() || path.isBlank()) {
                                Toast.makeText(ctx, "رابط التحديث مش متاح", Toast.LENGTH_SHORT).show()
                            } else {
                                Thread {
                                    val url = runCatching { Supabase.signedUrl(acc, path, "glowly-app", 3600) }.getOrNull()
                                    (ctx as? android.app.Activity)?.runOnUiThread {
                                        if (url.isNullOrBlank()) {
                                            Toast.makeText(ctx, "مش قادر أجيب رابط التحديث", Toast.LENGTH_SHORT).show()
                                        } else {
                                            runCatching {
                                                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                            }
                                        }
                                    }
                                }.start()
                            }
                        }, Modifier.fillMaxWidth(), height = 46.dp)
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
            item {
                Text(
                    "البيانات محفوظة على حساب المتجر على السيرفر — التطبيق بيقرا منها. تعديل بيانات المتجر نفسه (اللينك، الاسم، السياسات) بيتم من لوحة المتجر، مش من هنا.",
                    color = Text2, fontSize = 12.sp, lineHeight = 20.sp,
                    modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}
