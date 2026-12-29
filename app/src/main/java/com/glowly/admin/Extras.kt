package com.glowly.admin

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun prefs(ctx: Context) = ctx.getSharedPreferences("glowly_ui", Context.MODE_PRIVATE)

@Composable
private fun ScreenBar(title: String, sub: String = "", onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
        CircleButton(Icons.Filled.ArrowBack, onClick = onBack, size = 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Text1, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (sub.isNotBlank()) Text(sub, color = Text2, fontSize = 13.sp)
        }
        trailing?.invoke()
    }
}

@Composable
internal fun StatRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Text2, fontSize = 13.sp)
        Spacer(Modifier.weight(1f))
        Text(value, color = Text1, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

// ==================== البحث ====================

@Composable
fun SearchScreen(
    orders: List<OrderRow>,
    products: List<ProductRow>,
    onBack: () -> Unit,
    onOpenOrder: (OrderRow) -> Unit,
    onOpenProduct: (ProductRow) -> Unit,
    onOpenCustomer: (Customer) -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("الكل") }
    val customers = remember(orders) { buildCustomers(orders) }

    val q = query.trim()
    val oRes = if (q.isBlank()) emptyList() else orders.filter {
        it.name.contains(q, true) || it.phone.contains(q) || it.ref.contains(q, true)
    }
    val cRes = if (q.isBlank()) emptyList() else customers.filter {
        it.name.contains(q, true) || it.phone.contains(q)
    }
    val pRes = if (q.isBlank()) emptyList() else products.filter {
        it.name.contains(q, true) || it.category.contains(q, true) || it.id.contains(q, true)
    }
    val total = oRes.size + cRes.size + pRes.size

    Column(Modifier.fillMaxSize().background(Bg)) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp)
        ) {
            item { ScreenBar("بحث", "", onBack) }
            item {
                Row(
                    Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp))
                        .background(Surface).border(1.dp, Border, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Search, null, tint = Text3, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("دوري على أي حاجة", color = Text3, fontSize = 14.sp)
                        BasicTextField(
                            value = query, onValueChange = { query = it }, singleLine = true,
                            textStyle = TextStyle(color = Text1, fontSize = 14.sp),
                            cursorBrush = SolidColor(Accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty()) {
                        Icon(Icons.Filled.Close, null, tint = Text3, modifier = Modifier.size(20.dp).clickable { query = "" })
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("الكل" to total, "طلبات" to oRes.size, "عميلات" to cRes.size, "منتجات" to pRes.size)
                        .forEach { (k, n) ->
                            FilterChip(if (q.isBlank()) k else "$k $n", tab == k) { tab = k }
                        }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }

            if (q.isBlank()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Search, null, tint = Text3, modifier = Modifier.size(40.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("دوري على أوردر أو عميلة أو منتج", color = Text1, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text("كله في مكان واحد", color = Text2, fontSize = 13.sp)
                    }
                }
            } else if (total == 0) {
                item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("مفيش نتائج عن «$q»", color = Text1, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                }
            } else {
                if ((tab == "الكل" || tab == "طلبات") && oRes.isNotEmpty()) {
                    item { SectionTitle("طلبات · ${oRes.size}") }
                    items(oRes.take(30)) { o ->
                        OrderStatRow(o) { onOpenOrder(o) }
                        Spacer(Modifier.height(8.dp))
                    }
                }
                if ((tab == "الكل" || tab == "عميلات") && cRes.isNotEmpty()) {
                    item { Spacer(Modifier.height(12.dp)) }
                    item { SectionTitle("عميلات · ${cRes.size}") }
                    items(cRes.take(20)) { c ->
                        SimpleRow(c.name, c.phone + " · ${c.orders} أوردر", "", { onOpenCustomer(c) })
                        Spacer(Modifier.height(8.dp))
                    }
                }
                if ((tab == "الكل" || tab == "منتجات") && pRes.isNotEmpty()) {
                    item { Spacer(Modifier.height(12.dp)) }
                    item { SectionTitle("منتجات · ${pRes.size}") }
                    items(pRes.take(20)) { p ->
                        SimpleRow(
                            p.name,
                            if (p.hidden) "مخفي" else "ظاهر في السايت",
                            if (p.price > 0) money(p.price) else "من غير سعر"
                        ) { onOpenProduct(p) }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderStatRow(o: OrderRow, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), padding = 12.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(AccentSoft), contentAlignment = Alignment.Center) {
                Text(o.name.trim().take(1), color = Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(o.name, color = Text1, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                Text(o.ref + " · " + orderDateShort(o), color = Text2, fontSize = 11.5.sp, maxLines = 1)
            }
            if (o.total.isNotBlank()) Text(num(o.total.toDoubleOrNull() ?: 0.0), color = Text1, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SimpleRow(title: String, sub: String, trailing: String, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), padding = 12.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = Text1, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                Text(sub, color = Text2, fontSize = 11.5.sp, maxLines = 1)
            }
            if (trailing.isNotBlank()) Text(trailing, color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

// ==================== ملف العميلة ====================

@Composable
fun CustomerFileScreen(
    customer: Customer,
    orders: List<OrderRow>,
    onBack: () -> Unit,
    onOpenOrder: (OrderRow) -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val ctx = LocalContext.current
    val mine = remember(customer, orders) {
        orders.filter { !isCanceled(it) && (it.phone.ifBlank { it.name }) == (customer.phone.ifBlank { customer.name }) }
    }
    val lastDate = remember(mine) {
        val newest = mine.maxByOrNull { orderRealDate(it)?.toInstant()?.toEpochMilli() ?: 0L }
        newest?.let { o ->
            orderRealDate(o)?.atZoneSameInstant(java.time.ZoneId.systemDefault())?.toLocalDate()
                ?.let { arDayDate(it, true) }
        } ?: ""
    }
    val totalSum = remember(mine) { mine.sumOf { it.total.toDoubleOrNull() ?: 0.0 } }
    val restSum = remember(mine) {
        mine.sumOf { o ->
            val r = o.json.optDouble("rest", 0.0)
            if (r > 0) r else if (isPaid(o)) 0.0 else (o.total.toDoubleOrNull() ?: 0.0) - o.json.optDouble("upfront", 0.0)
        }
    }
    Column(Modifier.fillMaxSize().background(Bg)) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp)
        ) {
            item { ScreenBar("ملف العميلة", customer.phone, onBack) }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(52.dp).clip(CircleShape).background(AccentSoft), contentAlignment = Alignment.Center) {
                            val letter = customer.name.trim().take(1)
                            if (letter.isBlank()) {
                                Icon(Icons.Outlined.Info, null, tint = Accent, modifier = Modifier.size(24.dp))
                            } else {
                                Text(letter, color = Accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(customer.name, color = Text1, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                customer.phone.ifBlank { "غير محدد" },
                                color = Text2, fontSize = 14.sp,
                                style = TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    StatRow("عدد الأوردرات", "${mine.size}")
                    StatRow("إجمالي المشتريات", money(totalSum))
                    StatRow("المتبقي عليها", money(restSum))
                    StatRow("آخر أوردر", lastDate.ifBlank { "غير مسجل" })
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SecondaryButton("اتصال", onClick = {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${customer.phone}"))) }
                        }, icon = androidx.compose.material.icons.Icons.Outlined.Phone, height = 44.dp, modifier = Modifier.weight(1f))
                        PrimaryButton("واتساب", onClick = {
                            runCatching {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(waLink(customer.phone, ""))))
                            }
                        }, modifier = Modifier.weight(1f))
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
            item { SectionTitle("أوردراتها · ${mine.size}") }
            item { Spacer(Modifier.height(8.dp)) }
            items(mine) { o ->
                OrderStatRow(o) { onOpenOrder(o) }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

// ==================== الإعدادات ====================

@Composable
fun SettingsScreen(
    ordersCount: Int,
    productsCount: Int,
    customersCount: Int,
    versionName: String,
    onBack: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenNotifications: () -> Unit,
    onLogout: () -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val ctx = LocalContext.current
    val p = remember { prefs(ctx) }
    var sound by remember { mutableStateOf(p.getBoolean("sound", true)) }
    var daily by remember { mutableStateOf(p.getBoolean("daily", true)) }
    var msg by remember { mutableStateOf(p.getBoolean("msg", true)) }

    Column(Modifier.fillMaxSize().background(Bg)) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp)
        ) {
            item {
                ScreenBar("الإعدادات", "", onBack, trailing = {
                    CircleButton(Icons.Outlined.Notifications, onClick = onOpenNotifications, size = 44.dp)
                })
            }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(52.dp).clip(CircleShape).background(AccentSoft), contentAlignment = Alignment.Center) {
                            Text("م", color = Accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("منار", color = Text1, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Text("صاحبة جلوي · التطبيق ليكي لوحدك", color = Text2, fontSize = 12.5.sp)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    ToggleRow("إشعار صوتي للطلبات", "رنة على الموبايل أول ما ييجي أوردر", sound) {
                        sound = it; p.edit().putBoolean("sound", it).apply()
                    }
                    Spacer(Modifier.height(12.dp))
                    ToggleRow("ملخص يومي 9 م", "رسالة فيها أرقام النهاردة", daily) {
                        daily = it; p.edit().putBoolean("daily", it).apply()
                    }
                    Spacer(Modifier.height(12.dp))
                    ToggleRow("إشعار الرسايل", "لما عميلة ترد عليك", msg) {
                        msg = it; p.edit().putBoolean("msg", it).apply()
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
            item { SectionTitle("بياناتك") }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth(), onClick = onOpenSync) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(AccentSoft), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Cloud, null, tint = Accent, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("الحفظ والنسخ الاحتياطي", color = Text1, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text("كل حاجة محفوظة على السيرفر", color = Text2, fontSize = 12.sp)
                        }
                        Icon(Icons.Outlined.ChevronLeft, null, tint = Text3, modifier = Modifier.size(20.dp))
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    StatRow("الأوردرات", "$ordersCount محفوظة ✓")
                    StatRow("المنتجات", "$productsCount محفوظة ✓")
                    StatRow("العميلات", "$customersCount محفوظة ✓")
                    StatRow("نسخة التطبيق", versionName)
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
            item {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Surface)
                        .border(1.dp, Divider, RoundedCornerShape(20.dp))
                        .clickable { onLogout() }.padding(horizontal = 16.dp, vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("تسجيل الخروج", color = StLateFg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
            item {
                Text(
                    "جلوي ليكي لوحدك، مش منشور لحد\nبياناتك محفوظة على حسابك في المتجر",
                    color = Text2, fontSize = 12.sp, lineHeight = 20.sp,
                    modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, sub: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(sub, color = Text2, fontSize = 12.sp)
        }
        Switch(
            checked = value, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White, checkedTrackColor = Accent,
                uncheckedThumbColor = Color.White, uncheckedTrackColor = Border
            )
        )
    }
}

// ==================== الإشعارات ====================

@Composable
fun NotificationsScreen(
    orders: List<OrderRow>,
    products: List<ProductRow>,
    onBack: () -> Unit,
    onOpenOrder: (OrderRow) -> Unit,
    onOpenProducts: () -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val news = orders.filter { bucketOf(it) == OrderBucket.NEW }
    val shipped = orders.filter { bucketOf(it) == OrderBucket.SHIPPED }.take(5)
    val noPrice = products.count { it.price <= 0.0 }

    Column(Modifier.fillMaxSize().background(Bg)) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp)
        ) {
            item { ScreenBar("الإشعارات", "", onBack) }
            item { Spacer(Modifier.height(8.dp)) }
            if (news.isEmpty() && shipped.isEmpty() && noPrice == 0) {
                item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("مفيش إشعارات، كله تمام", color = Text1, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            if (news.isNotEmpty()) {
                item { SectionTitle("أوردرات جديدة · ${news.size}") }
                item { Spacer(Modifier.height(8.dp)) }
                items(news.take(20)) { o ->
                    NotifRow("أوردر جديد · ${o.ref}", "${o.name} · ${money(o.total.toDoubleOrNull() ?: 0.0)}", "شوفيه") { onOpenOrder(o) }
                    Spacer(Modifier.height(8.dp))
                }
            }
            if (noPrice > 0) {
                item { Spacer(Modifier.height(12.dp)) }
                item {
                    NotifRow(
                        "$noPrice منتجات من غير سعر",
                        "افتحي المنتجات وظبطي السعر عشان تظهر في السايت",
                        "ظبطي السعر"
                    ) { onOpenProducts() }
                }
            }
            if (shipped.isNotEmpty()) {
                item { Spacer(Modifier.height(12.dp)) }
                item { SectionTitle("اتشحن") }
                item { Spacer(Modifier.height(8.dp)) }
                items(shipped) { o ->
                    NotifRow("اتشحن · ${o.ref}", o.name, "") { onOpenOrder(o) }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun NotifRow(title: String, sub: String, action: String, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), padding = 12.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(AccentSoft), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Notifications, null, tint = Accent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Text1, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                Text(sub, color = Text2, fontSize = 11.5.sp, maxLines = 1)
            }
            if (action.isNotBlank()) {
                Text(action, color = Accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ==================== المزامنة ====================

@Composable
fun SyncScreen(
    ordersCount: Int,
    productsCount: Int,
    customersCount: Int,
    lastSync: String,
    syncing: Boolean,
    onBack: () -> Unit,
    onSync: () -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    Column(Modifier.fillMaxSize().background(Bg)) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp)
        ) {
            item { ScreenBar("الحفظ والنسخ الاحتياطي", "كل حاجة محفوظة على السيرفر", onBack) }
            item { Spacer(Modifier.height(12.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).clip(CircleShape).background(AccentSoft), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Cloud, null, tint = Accent, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("متزامن مع السيرفر", color = Text1, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (lastSync.isBlank()) "لسه ما اتزامنش" else "آخر مزامنة: $lastSync",
                                color = Text2, fontSize = 12.5.sp
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
            item { SectionTitle("إيه اللي محفوظ") }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    StatRow("الأوردرات · $ordersCount", "محفوظة ✓")
                    StatRow("المنتجات · $productsCount", "محفوظة ✓")
                    StatRow("العميلات · $customersCount", "محفوظة ✓")
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
            item {
                PrimaryButton(
                    if (syncing) "بيزامن…" else "زامني دلوقتي",
                    onClick = onSync, enabled = !syncing, modifier = Modifier.fillMaxWidth()
                )
            }
            item { Spacer(Modifier.height(16.dp)) }
            item {
                Text(
                    "البيانات على حساب متجرك على السيرفر — مش على الموبايل بس.\nأي جهاز تدخلي منه بنفس الحساب هتلاقي نفس البيانات.",
                    color = Text2, fontSize = 12.sp, lineHeight = 20.sp,
                    modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}

// ==================== الشحن والتوصيل ====================

@Composable
fun ShippingScreen(
    orders: List<OrderRow>,
    onBack: () -> Unit,
    onOpenOrder: (OrderRow) -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val live = remember(orders) { orders.filter { !isCanceled(it) } }
    val inTransit = remember(live) { live.filter { bucketOf(it) == OrderBucket.SHIPPED } }
    val delivered = remember(live) { live.count { bucketOf(it) == OrderBucket.DONE } }
    val shipTotal = remember(live) { live.sumOf { it.json.optDouble("ship_cost", 0.0) } }
    val companies = remember(live) {
        live.map { o ->
            val name = o.json.s("shipping_company").ifBlank { o.json.s("courier") }
            name to o
        }.filter { it.first.isNotBlank() }
            .groupBy { it.first }
            .map { (name, rows) ->
                Triple(name, rows.size, rows.sumOf { it.second.json.optDouble("ship_cost", 0.0) })
            }
            .sortedByDescending { it.second }
    }

    Column(Modifier.fillMaxSize().background(Bg)) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp)
        ) {
            item { ScreenBar("الشحن والتوصيل", "${inTransit.size} أوردر في الطريق", onBack) }
            item { Spacer(Modifier.height(12.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    StatRow("إجمالي تكلفة الشحن", money(shipTotal))
                    StatRow("أوردرات في الطريق", "${inTransit.size}")
                    StatRow("أوردرات اتسلمت", "$delivered")
                    StatRow("متوسط تكلفة الشحن", if (live.isEmpty()) "—" else money(shipTotal / live.size))
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
            item { SectionTitle("شركات الشحن · ${companies.size}") }
            item { Spacer(Modifier.height(8.dp)) }
            if (companies.isEmpty()) {
                item {
                    Text(
                        "لسه مفيش شركة شحن متسجلة على أي أوردر",
                        color = Text2, fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                items(companies) { (name, count, cost) ->
                    SimpleRow(name, "$count أوردر · شحن ${money(cost)}", "", {})
                    Spacer(Modifier.height(8.dp))
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
            item { SectionTitle("في الطريق · ${inTransit.size}") }
            item { Spacer(Modifier.height(8.dp)) }
            if (inTransit.isEmpty()) {
                item {
                    Text(
                        "مفيش أوردر في الطريق دلوقتي",
                        color = Text2, fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                items(inTransit.take(30)) { o ->
                    OrderStatRow(o) { onOpenOrder(o) }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}
