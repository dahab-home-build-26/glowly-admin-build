package com.glowly.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.ZoneId

/** يوم الأوردر للإحصاء: order_date ← booking_date ← created_at (الإحصاء محتاج يوم لكل أوردر). */
private fun dayOf(o: OrderRow): LocalDate? =
    (orderRealDate(o) ?: orderCreated(o))?.atZoneSameInstant(ZoneId.systemDefault())?.toLocalDate()

/** ملخص اليوم — نفس أقسام ميوز، كل الأرقام من الأوردرات الحقيقية. */
@Composable
fun SummaryScreen(
    orders: List<OrderRow>,
    costs: Map<String, Double> = emptyMap(),
    onBack: () -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val today = LocalDate.now()
    val live = remember(orders) { orders.filter { !isCanceled(it) } }

    val todayOrders = remember(live) { live.filter { dayOf(it) == today } }
    val salesToday = remember(todayOrders) { todayOrders.sumOf { it.total.toDoubleOrNull() ?: 0.0 } }
    val earnedToday = remember(todayOrders, costs) {
        var sum = 0.0
        var any = false
        todayOrders.forEach { o ->
            val m = orderMoney(o, costs).margin
            if (m != null) { sum += m; any = true }
        }
        if (any) sum else 0.0
    }
    val marginKnown = remember(todayOrders, costs) {
        todayOrders.any { orderMoney(it, costs).margin != null }
    }
    val delivered = remember(live) { live.count { it.status.lowercase() == "delivered" } }
    val newCount = remember(live) { live.count { it.status.lowercase() == "new" } }

    val week = remember(live) {
        (6 downTo 0).map { back ->
            val d = today.minusDays(back.toLong())
            d to live.filter { dayOf(it) == d }.sumOf { orderPaid(it) }
        }
    }
    val weekMax = week.maxOfOrNull { it.second }?.coerceAtLeast(1.0) ?: 1.0
    val weekSum = week.sumOf { it.second }

    val best = remember(live) {
        val map = mutableMapOf<String, Pair<Int, Double>>()
        live.forEach { o ->
            val arr = runCatching {
                org.json.JSONArray(o.json.s("items_json").ifBlank { o.json.s("items") })
            }.getOrNull() ?: return@forEach
            for (i in 0 until arr.length()) {
                val it = arr.optJSONObject(i) ?: continue
                val name = it.s("name").ifBlank { it.s("title") }
                if (name.isBlank()) continue
                val qty = it.optInt("qty", it.optInt("quantity", 1))
                val price = it.optDouble("price", 0.0)
                val prev = map[name] ?: (0 to 0.0)
                map[name] = (prev.first + qty) to (prev.second + qty * price)
            }
        }
        map.entries.sortedByDescending { it.value.first }.take(3).map { it.key to it.value }
    }

    val collectedToday = remember(todayOrders) { todayOrders.sumOf { orderPaid(it) } }
    val remaining = remember(live) {
        live.filter { it.status.lowercase() !in listOf("delivered", "canceled", "cancelled") }
            .sumOf { ((it.total.toDoubleOrNull() ?: 0.0) - orderPaid(it)).coerceAtLeast(0.0) }
    }
    val avg = if (live.isEmpty()) 0.0 else live.sumOf { it.total.toDoubleOrNull() ?: 0.0 } / live.size
    val canceled = remember(orders) { orders.count { isCanceled(it) } }
    val customers = remember(live) { buildCustomers(live) }
    val topCustomers = remember(customers) { customers.sortedByDescending { it.orders }.take(3) }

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
                        Text("ملخص اليوم", color = Text1, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(todayDateLine(), color = Text2, fontSize = 13.sp)
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
            if (live.isEmpty()) {
                item {
                    AppCard(Modifier.fillMaxWidth()) {
                        Text(
                            "لسه مفيش أوردرات كفاية — الأرقام دي هتبدأ تظهر مع أول أوردر حقيقي",
                            color = Text1, fontSize = 14.sp, lineHeight = 21.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "مش هعرض أصفار مضللة قبل ما يكون فيه داتا فعلية",
                            color = Text2, fontSize = 12.5.sp
                        )
                    }
                }
                item { Spacer(Modifier.height(20.dp)) }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    BigStat("مبيعات النهاردة", if (live.isEmpty()) "—" else money(salesToday), Modifier.weight(1f))
                    BigStat("كسبتي", when { live.isEmpty() -> "—"; !marginKnown -> "غير محسوب"; else -> money(earnedToday) }, Modifier.weight(1f))
                }
            }
            item { Spacer(Modifier.height(11.dp)) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    BigStat("أوردرات خلصت", "$delivered", Modifier.weight(1f))
                    BigStat("أوردرات جديدة", "$newCount", Modifier.weight(1f))
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
            item { SectionTitle("آخر 7 أيام", trailing = { Text(money(weekSum), color = Accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold) }) }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().height(120.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        week.forEach { (d, v) ->
                            Column(
                                Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom
                            ) {
                                Box(
                                    Modifier.fillMaxWidth().height((8 + 84 * (v / weekMax)).dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (d == today) Accent else PinkBar)
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    arDate(d, false).split(" ").lastOrNull() ?: "",
                                    color = Text3, fontSize = 9.5.sp
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
            item { SectionTitle("أكتر حاجة اتباعت") }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    if (best.isEmpty()) {
                        Text("لسه مفيش مبيعات، أول أوردر هيبدأ الأرقام", color = Text2, fontSize = 13.sp)
                    } else {
                        best.forEachIndexed { i, (name, v) ->
                            if (i > 0) Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(name, color = Text1, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                    Text("${v.first} قطعة · ${money(v.second)}", color = Text2, fontSize = 12.sp)
                                }
                                Text("×${v.first}", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
            item { SectionTitle("التحصيل") }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    StatRow("اتحصل النهاردة", money(collectedToday))
                    StatRow("متبقي عند الاستلام", money(remaining))
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
            item { SectionTitle("أرقام تانية") }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    StatRow("متوسط قيمة الطلب", if (live.isEmpty()) "—" else money(avg))
                    StatRow("أوردرات ملغية", "$canceled")
                    StatRow("عميلات", "${customers.size}")
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
            item { SectionTitle("أنشط عميلات") }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    if (topCustomers.isEmpty()) {
                        Text("لسه مفيش عميلات طلبوا", color = Text2, fontSize = 13.sp)
                    } else {
                        topCustomers.forEach { c ->
                            StatRow("${c.name} · ${c.orders} أوردر", money(c.total))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BigStat(label: String, value: String, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(24.dp)).background(Surface).padding(14.dp)
    ) {
        Column {
            Text(label, color = Text2, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            Text(value, color = Text1, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}
