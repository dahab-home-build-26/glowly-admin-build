package com.glowly.admin

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Quickreply
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class MoreItem(
    val label: String,
    val icon: ImageVector,
    val sub: String? = null,
    val value: String? = null,
    val badge: Int = 0,
    val onClick: (() -> Unit)? = null
)

@Composable
fun MoreScreen(store: SessionStore, onLogout: () -> Unit, onOpen: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    var storeOpen by remember { mutableStateOf(true) }
    var confirmLogout by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }

    val soon = listOf(
        "الإحصائيات والتقارير", "التقييمات", "الكوبونات والعروض", "الشحن والتوصيل",
        "طرق الدفع", "رسائل واتساب الجاهزة", "بيانات المتجر"
    )

    val working = listOf(
        MoreItem("الإعدادات", Icons.Outlined.Settings, sub = "الإشعارات وبياناتك") { onOpen("settings") },
        MoreItem("الإشعارات", Icons.Outlined.Notifications, sub = "أوردرات جديدة وتنبيهات") { onOpen("notifications") },
        MoreItem("الحفظ والنسخ الاحتياطي", Icons.Outlined.Cloud, sub = "المزامنة مع السيرفر") { onOpen("sync") },
        MoreItem("بحث", Icons.Filled.Search, sub = "أوردر أو عميلة أو منتج") { onOpen("search") },
        MoreItem("الشحن والتوصيل", Icons.Outlined.LocalShipping, sub = "شركات الشحن والأوردرات في الطريق") { onOpen("shipping") },
        MoreItem("الكوبونات والعروض", Icons.Outlined.LocalOffer, sub = "أكواد الخصم") { onOpen("coupons") },
        MoreItem("التقييمات", Icons.Outlined.AutoAwesome, sub = "اعتمدي تقييمات العميلات") { onOpen("reviews") },
        MoreItem("طرق الدفع", Icons.Outlined.Payments, sub = "إحصاء الطرق المستخدمة") { onOpen("payments") },
        MoreItem("ملخص اليوم", Icons.Outlined.Insights, sub = "أرقام النهاردة والأسبوع") { onOpen("summary") },
        MoreItem("رسائل واتساب الجاهزة", Icons.Outlined.ChatBubbleOutline, sub = "عدّلي نص الرسايل") { onOpen("wa") },
        MoreItem("بيانات المتجر", Icons.Outlined.Storefront, sub = "اللينك والأرقام") { onOpen("store") },
        MoreItem("الأقسام", Icons.Outlined.Tune, sub = "أقسام المتجر — تعديل وإضافة") { onOpen("categories") },
        MoreItem("قايمة الشحن (البريد)", Icons.Outlined.LocalShipping, sub = "بيانات كل شحنة ورقم البوليصة") { onOpen("shipprep") },
        MoreItem("أسعار المحافظات", Icons.Outlined.Payments, sub = "سعر الشحن لكل محافظة") { onOpen("govprices") },
        MoreItem("المكسب", Icons.Outlined.Insights, sub = "مكسب المنتجات والشحن — أسبوع/شهر/سنة") { onOpen("profit") },
        MoreItem("تشخيص الشبكة", Icons.Outlined.Cloud, sub = "هل التطبيق قادر يوصل للسيرفر؟") { onOpen("netdiag") },
        MoreItem("المظهر", Icons.Outlined.DarkMode, sub = "ليلي/نهاري ولون وخط") { onOpen("appearance") },
        MoreItem("المساعدة والدعم", Icons.Outlined.HelpOutline, sub = "أسئلة شائعة وكلّميني") { onOpen("help") },
        MoreItem("عن التطبيق", Icons.Outlined.Info, sub = "الإصدار ${BuildConfig.VERSION_NAME}") { showAbout = true }
    )

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 104.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("المزيد", color = Text1, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
        item {
            // كارت المتجر بهوية جلوي: كارت أبيض + لوجو وردي بحرف ذهبي (N-26)
            AppCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(30.dp), padding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(42.dp).background(AccentSoft, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("ج", color = Accent, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text("جلوي", color = Text1, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                        Text("متجر إكسسوارات وهدايا", color = Text2, fontSize = 11.5.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(999.dp)).background(Accent)
                        .clickable {
                            runCatching {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://glowly-store.pages.dev")))
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text("فتح المتجر", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (working.isNotEmpty()) {
            item { Spacer(Modifier.height(24.dp)) }
            item { MoreGroupCard("الحساب والتطبيق", working) }
        }

        item { Spacer(Modifier.height(24.dp)) }
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Surface)
                    .border(1.dp, Divider, RoundedCornerShape(20.dp))
                    .clickable { confirmLogout = true }.padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(StLateBg), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Logout, null, tint = StLateFg, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text("تسجيل الخروج", color = StLateFg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("تخرجي من التطبيق؟", color = Text1, fontWeight = FontWeight.Bold) },
            confirmButton = {
                TextButton(onClick = { confirmLogout = false; onLogout() }) {
                    Text("خروج", color = StLateFg, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) { Text("إلغاء", color = Text2) }
            }
        )
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text("جلوي", color = Text1, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("لوحة إدارة متجر جلوي", color = Text2, fontSize = 14.sp)
                    Text("الإصدار ${BuildConfig.VERSION_NAME}", color = Text2, fontSize = 14.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showAbout = false }) { Text("تمام", color = Accent) } }
        )
    }
}

@Composable
private fun MoreGroupCard(title: String, items: List<MoreItem>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Text2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Surface)
                .border(1.dp, Divider, RoundedCornerShape(20.dp))
        ) {
            items.forEachIndexed { i, it ->
                Row(
                    Modifier.fillMaxWidth().height(60.dp)
                        .clickable(enabled = it.onClick != null) { it.onClick?.invoke() }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(AccentSoft), contentAlignment = Alignment.Center) {
                        Icon(it.icon, null, tint = Accent, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(it.label, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        it.sub?.let { s -> Text(s, color = Text2, fontSize = 12.sp) }
                    }
                    it.value?.let { v -> Text(v, color = Text2, fontSize = 13.sp) }
                    if (it.badge > 0) {
                        Box(Modifier.clip(CircleShape).background(Peach).padding(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("${it.badge}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    Icon(Icons.Outlined.ChevronLeft, null, tint = Text3, modifier = Modifier.size(20.dp))
                }
                if (i < items.size - 1) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(Divider))
                }
            }
        }
    }
}
