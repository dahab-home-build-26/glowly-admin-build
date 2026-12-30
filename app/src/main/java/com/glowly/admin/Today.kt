package com.glowly.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun orderDate(o: OrderRow): LocalDate? {
    val raw = o.json.s("created_at")
    if (raw.isBlank()) return null
    return runCatching {
        OffsetDateTime.parse(raw).atZoneSameInstant(ZoneId.systemDefault()).toLocalDate()
    }.recoverCatching {
        LocalDateTime.parse(raw).toLocalDate()
    }.recoverCatching {
        LocalDate.parse(raw.take(10))
    }.getOrNull()
}

internal fun todayDateLine(): String {
    val f = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.forLanguageTag("ar-EG-u-nu-latn"))
    return LocalDate.now().format(f)
}

internal fun nowClock(): String =
    java.time.LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a", Locale.forLanguageTag("ar-EG-u-nu-latn")))

internal fun firstLetter(name: String): String {
    val t = name.trim()
    if (t.isEmpty()) return "؟"
    val first = t.first()
    return if (first.isLetter()) first.toString() else "؟"
}

/**
 * رقم للعرض. بنلفّه في عزل LTR (FSI/PDI) عشان علامة السالب ما تتنقلش
 * للجهة التانية في الواجهة العربي وتطلع "-812" بشكل "812-".
 */
internal fun num(v: Double): String {
    val x = if (v == 0.0) 0.0 else v   // سالب صفر بيتعرض "-0" — بنطّشه
    return "\u2066" + String.format(Locale.US, "%,.0f", x) + "\u2069"
}

/** اليوم — تصميم ميوز (v2). */
@Composable
fun TodayScreen(
    orders: List<OrderRow>,
    products: List<ProductRow>,
    costs: Map<String, Double> = emptyMap(),
    monthExpenses: Double? = 0.0,
    loading: Boolean,
    error: String?,
    onTab: (String) -> Unit,
    onRetry: () -> Unit
) {
    val today = LocalDate.now()
    val updatedDay = { o: OrderRow ->
        orderUpdated(o)?.atZoneSameInstant(ZoneId.systemDefault())?.toLocalDate()
    }
    val live = orders.filter { !isCanceled(it) }
    val byUpdated = live.groupBy { updatedDay(it) }
    val byCreated = live.groupBy { orderDate(it) }

    // «كسبتي النهاردة» = المدفوع فعليًا للأوردرات اللي اتحدّثت النهاردة، بدون الملغي (زي ميوز)
    val todayUpdated = byUpdated[today].orEmpty()
    val todayMoney = todayUpdated.map { orderMoney(it, costs) }
    val todayProfit = todayUpdated.map { profitOf(it, costs).realized }
    val revenueToday = todayMoney.sumOf { it.revenue }
    val marginToday = if (todayProfit.any { it == null }) null else todayProfit.sumOf { it ?: 0.0 }
    val missingToday = todayProfit.count { it == null }
    val costToday = if (marginToday == null) null else revenueToday - marginToday
    val salesToday = revenueToday
    val yesterday = byUpdated[today.minusDays(1)].orEmpty().sumOf { orderPaid(it) }
    val delta = if (yesterday > 0) ((salesToday - yesterday) / yesterday * 100).toInt() else null

    val week = (0..6).map { back -> today.minusDays(back.toLong()) }
    val weekTotals = week.map { d -> byUpdated[d].orEmpty().sumOf { orderPaid(it) } }
    val maxWeek = weekTotals.maxOrNull()?.takeIf { it > 0.0 && !it.isNaN() } ?: 1.0

    val newOrders = live.filter { it.status.equals("new", true) }
    // عدّادات «النهاردة بالأرقام»: جديدة = النهاردة، والباقي على كل الأوردرات (زي ميوز)
    val newToday = byCreated[today].orEmpty().size
    val shippedAll = live.count { bucketOf(it) == OrderBucket.SHIPPED }
    val deliveredAll = live.count { bucketOf(it) == OrderBucket.DONE }
    val toShip = live.count { bucketOf(it) == OrderBucket.WAIT }
    val noPrice = products.filter { it.price <= 0.0 }

    val monthStart = today.withDayOfMonth(1)
    val monthOrders = live.filter { d ->
        updatedDay(d)?.let { !it.isBefore(monthStart) } == true
    }
    // مكسب الشهر = نفس معادلة «كسبتي» و«مكسب الأوردر» ناقص مصروفات الشهر
    val monthProfit = monthOrders.map { profitOf(it, costs).realized }
    val monthMargin = if (monthProfit.any { it == null } || monthExpenses == null) null
        else monthProfit.sumOf { it ?: 0.0 } - (monthExpenses ?: 0.0)

    val ctx = androidx.compose.ui.platform.LocalContext.current
    var goal by remember { androidx.compose.runtime.mutableStateOf(Prefs.goal(ctx)) }
    var editGoal by remember { androidx.compose.runtime.mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 120.dp)
    ) {
        item { TodayHeader(onBell = { onTab("more") }, onRefresh = onRetry) }

        if (error != null && orders.isEmpty()) {
            item {
                Spacer(Modifier.height(16.dp))
                AppCard(Modifier.fillMaxWidth()) {
                    Text("مش قادرين نجيب بيانات المتجر", color = Text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text("النت قطع أو السيرفر مش رادّ — الأرقام مش معروضة عشان ما تبقاش غلط.", color = Text2, fontSize = 12.5.sp, lineHeight = 19.sp)
                    Spacer(Modifier.height(12.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(999.dp)).background(Accent)
                            .clickable { onRetry() }
                            .padding(horizontal = 18.dp, vertical = 9.dp)
                    ) { Text("جربي تاني", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }

        if (loading && orders.isEmpty()) {
            item {
                Spacer(Modifier.height(16.dp))
                AppCard(Modifier.fillMaxWidth()) {
                    Text("بنحمّل بيانات المتجر…", color = Text2, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    SkeletonBox(18.dp, Modifier.fillMaxWidth(0.5f))
                    Spacer(Modifier.height(8.dp))
                    SkeletonBox(40.dp, Modifier.fillMaxWidth(0.8f))
                }
            }
        }
        item {
            Text(
                "${todayDateLine()} · ${nowClock()}",
                color = Text3, fontSize = 12.5.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp), textAlign = TextAlign.End
            )
        }

        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                Text("مكسبك النهاردة", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                if (marginToday == null) {
                    Text("المكسب غير محقق", color = Text2, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text("إيراد ${num(revenueToday)} ج.م", color = Text2, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    if (missingToday > 0) Box(
                        Modifier.clip(RoundedCornerShape(999.dp)).background(Surface)
                            .border(1.dp, AccentSoft, RoundedCornerShape(999.dp))
                            .clickable { onTab("products") }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            "$missingToday أوردر فيهم أصناف من غير تكلفة · ظبطي التكلفة",
                            color = Text1, fontSize = 11.5.sp, fontWeight = FontWeight.Medium
                        )
                    }
                } else {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(num(marginToday), color = Text1, fontSize = 42.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(4.dp))
                        Text("ج.م", color = Text2, fontSize = 16.sp, modifier = Modifier.padding(bottom = 8.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "إيراد ${num(revenueToday)} · تكلفة ${num(costToday ?: 0.0)}",
                        color = Text2, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(999.dp)).background(Surface)
                            .border(1.dp, AccentSoft, RoundedCornerShape(999.dp))
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            when {
                                delta == null -> "مبيعات النهاردة ${num(revenueToday)} ج.م"
                                kotlin.math.abs(delta) > 90 && delta > 0 -> "أكتر من امبارح بكتير"
                                delta > 0 -> "أكتر من امبارح $delta٪"
                                else -> "أقل من امبارح ${-delta}٪"
                            },
                            color = Text2, fontSize = 11.5.sp, fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(18.dp)) }
        item { WeekBars(week, weekTotals, maxWeek) }
        item { Spacer(Modifier.height(20.dp)) }

        item {
            WaitingCard(
                orders = newOrders.take(3),
                total = newOrders.size,
                onAll = { onTab("orders") },
                onOpen = { onTab("orders") }
            )
        }

        item { Spacer(Modifier.height(16.dp)) }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatPill(newOrders.size, "جديد", Modifier.weight(1f)) { onTab("orders") }
                StatPill(toShip, "مستنية شحن", Modifier.weight(1f)) { onTab("orders") }
            }
        }

        item { Spacer(Modifier.height(22.dp)) }

        item {
            Column(Modifier.fillMaxWidth()) {
                SectionHead("النهاردة بالأرقام", "ملخص اليوم")
                Spacer(Modifier.height(8.dp))
                AppCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), padding = 0.dp) {
                    Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                        MiniRow("أوردرات جديدة", "$newToday")
                        MiniRow("اتشحنوا ومع المندوب", "$shippedAll")
                        MiniRow("اتسلموا", "$deliveredAll")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(22.dp)) }

        item {
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("هدف المكسب", color = Text1, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Text(
                        num(goal) + " ج.م · تعديل", color = Accent, fontSize = 11.5.sp,
                        modifier = Modifier.clickable { editGoal = true }
                    )
                }
                Spacer(Modifier.height(8.dp))
                GoalCard(
                    sales = monthMargin ?: 0.0,
                    goal = goal,
                    unknown = monthMargin == null,
                    reason = when {
                        monthProfit.any { it == null } -> "فيه أصناف من غير تكلفة — ظبطي سعر الجملة"
                        monthExpenses == null -> "المصروف غير محسوب"
                        else -> null
                    },
                    expenses = monthExpenses
                ) { editGoal = true }
            }
        }

        if (noPrice.isNotEmpty()) {
            item { Spacer(Modifier.height(16.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${noPrice.size} منتجات من غير سعر",
                            color = Text1, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f), textAlign = TextAlign.End
                        )
                        Spacer(Modifier.width(12.dp))
                        Box(
                            Modifier.clip(RoundedCornerShape(999.dp)).background(Accent)
                                .clickable { onTab("products") }
                                .padding(horizontal = 15.dp, vertical = 7.dp)
                        ) {
                            Text("ظبطيهم", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
    if (editGoal) {
        var txt by remember { androidx.compose.runtime.mutableStateOf(goal.toInt().toString()) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { editGoal = false },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    txt.toDoubleOrNull()?.takeIf { it > 0 }?.let { Prefs.setGoal(ctx, it); goal = it }
                    editGoal = false
                }) { Text("حفظ", color = Accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { editGoal = false }) { Text("إلغاء", color = Text2) }
            },
            title = { Text("هدف الشهر", color = Text1, fontWeight = FontWeight.Bold) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = txt,
                    onValueChange = { v -> txt = v.filter { it.isDigit() }.take(7) },
                    label = { Text("بالجنيه") },
                    singleLine = true
                )
            },
            containerColor = Surface
        )
    }
}

@Composable
private fun TodayHeader(onBell: () -> Unit, onRefresh: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(42.dp).background(AccentSoft, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text("ج", color = Accent, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            Text("Glowly", color = Text1, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
            Text("محلك في جيبك", color = Text2, fontSize = 11.5.sp)
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.size(40.dp).background(Surface, CircleShape)
                .border(1.dp, AccentSoft, CircleShape)
                .clickable { onRefresh() },
            contentAlignment = Alignment.Center
        ) {
            Icon(MuseIcons.cloud, "تحديث", tint = Text2, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.size(40.dp).shadow(6.dp, CircleShape).background(Surface, CircleShape)
                .border(1.dp, AccentSoft, CircleShape)
                .clickable { onBell() },
            contentAlignment = Alignment.Center
        ) {
            Icon(MuseIcons.bell, "الإشعارات", tint = Text2, modifier = Modifier.size(21.dp))
            Box(
                Modifier.align(Alignment.TopStart).offset(x = 7.dp, y = 7.dp)
                    .size(8.dp).background(Accent, CircleShape)
                    .border(2.dp, Surface, CircleShape)
            )
        }
    }
}

@Composable
private fun WeekBars(week: List<LocalDate>, totals: List<Double>, max: Double) {
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
    ) {
    Row(
        Modifier.fillMaxWidth().height(80.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        week.forEachIndexed { i, d ->
            val v = totals.getOrElse(i) { 0.0 }
            val h = if (v <= 0) 6.dp else (14 + (v / max) * 34).dp
            val isToday = d == week.first()
            val pale = v < max * 0.45
            val gold = isToday && v > 0
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                Box(
                    Modifier.fillMaxWidth().height(h)
                        .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                        .background(
                            when {
                                gold -> Accent
                                pale -> Color(0xFFF3D9D7)
                                else -> PinkBar
                            }
                        )
                )
                Spacer(Modifier.height(6.dp))
                Text("${d.dayOfMonth}", color = Text3, fontSize = 10.sp)
            }
        }
    }
    }
}

@Composable
private fun WaitingCard(
    orders: List<OrderRow>,
    total: Int,
    onAll: () -> Unit,
    onOpen: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(RoseSoft)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("مستني منك", color = Text1, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(999.dp)).background(Color.White.copy(alpha = 0.7f))
                    .padding(horizontal = 11.dp, vertical = 5.dp)
            ) {
                Text("$total طلبات", color = Text2, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
        if (orders.isEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text("مفيش طلبات مستنية — كله متظبط", color = Text2, fontSize = 13.sp)
        }
        orders.forEach { o ->
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onOpen() }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(36.dp).background(Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(firstLetter(o.name), color = Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(o.name, color = Text1, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    Text(
                        itemsSummary(o) + " · " + money(o.total.toDoubleOrNull() ?: 0.0),
                        color = Text2, fontSize = 11.5.sp, maxLines = 1
                    )
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(999.dp)).background(Text1)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("جديد", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "شوفي كل الطلبات",
            color = Text1, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().clickable { onAll() }, textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun StatPill(value: Int, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Surface)
            .clickable { onClick() }
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("$value", color = Text1, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Text2, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun SectionHead(title: String, side: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(side, color = Text3, fontSize = 12.sp)
        Spacer(Modifier.weight(1f))
        Text(title, color = Text1, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MiniRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Text2, fontSize = 13.sp)
        Spacer(Modifier.weight(1f))
        Text(value, color = Text1, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun GoalCard(
    sales: Double,
    goal: Double,
    unknown: Boolean = false,
    reason: String? = null,
    expenses: Double? = 0.0,
    onClick: () -> Unit = {}
) {
    val pct = ((sales / goal) * 100).coerceIn(0.0, 100.0)
    AppCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (unknown) "غير محسوب" else money(sales), color = Text1, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text("وصلتي", color = Text2, fontSize = 13.sp)
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(PinkBar)) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth((pct / 100).toFloat())
                    .clip(RoundedCornerShape(4.dp)).background(Accent)
            )
        }
        Spacer(Modifier.height(6.dp))
        run {
            val stateLine = when {
                unknown -> "المكسب غير محسوب"
                expenses == null -> "المصروف غير محسوب"
                expenses > 0.0 -> "مصروف الشهر " + money(expenses) + " (متخصوم)"
                else -> "مفيش مصروفات الشهر ده"
            }
            val line = if (reason != null && reason != stateLine) reason + " · " + stateLine else stateLine
            Text(
                line,
                color = if (reason != null || unknown || expenses == null) Peach else Text3,
                fontSize = 11.sp, lineHeight = 17.sp
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(if (unknown) "—" else "${pct.toInt()}٪ من الهدف ·", color = Text3, fontSize = 11.sp)
            Spacer(Modifier.weight(1f))
            if (!unknown) Text("باقي " + num((goal - sales).coerceAtLeast(0.0)), color = Text3, fontSize = 11.sp)
        }
    }
}
