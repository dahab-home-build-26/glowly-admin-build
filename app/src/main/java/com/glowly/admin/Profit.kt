package com.glowly.admin

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/**
 * صفحة المكسب: بتسحب الأوردرات من السيرفر كل مرة تتفتح (مفيش كاش قديم)،
 * وتحسب لكل أوردر: مكسب = المدفوع − product_cost − ship_paid، وفرق الشحن لوحده،
 * والأوردرات الناقصة التكلفة في خانة «غير محسوب» مش صفر.
 */
@Composable
fun ProfitScreen(
    store: SessionStore,
    orders: List<OrderRow>,
    costs: Map<String, Double>,
    onChanged: (List<OrderRow>) -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        loading = true
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { fetchOrders(store) }
            }.onSuccess { fresh -> onChanged(fresh); error = null }
                .onFailure { error = it.message }
            loading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    val live = orders.filter { !isCanceled(it) }
    val today = LocalDate.now()
    fun dateOf(o: OrderRow): LocalDate? =
        orderUpdated(o)?.atZoneSameInstant(ZoneId.systemDefault())?.toLocalDate()

    data class Bucket(
        val label: String,
        val orders: List<OrderRow>,
        val paid: Double,
        val productProfit: Double,
        val shipDiff: Double,
        val total: Double,
        val unknownCount: Int,
        val unknownPaid: Double
    )

    fun bucket(label: String, list: List<OrderRow>): Bucket {
        var paid = 0.0; var prod = 0.0; var ship = 0.0; var total = 0.0
        var unknown = 0; var unknownPaid = 0.0
        for (o in list) {
            val p = orderPaid(o)
            paid += p
            val pc = orderProductCost(o, costs)
            if (pc == null) {
                unknown++; unknownPaid += p
                continue
            }
            val sp = orderShipPaid(o) ?: 0.0
            prod += p - pc
            total += p - pc - sp
            orderShipDiff(o)?.let { ship += it }
        }
        return Bucket(label, list, paid, prod, ship, total, unknown, unknownPaid)
    }

    val weekStart = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val monthStart = today.withDayOfMonth(1)
    val yearStart = today.withDayOfYear(1)
    val lastMonthStart = monthStart.minusMonths(1)

    val buckets = listOf(
        bucket("النهاردة", live.filter { dateOf(it) == today }),
        bucket("الأسبوع", live.filter { dateOf(it)?.isAfter(weekStart.minusDays(1)) == true }),
        bucket("الشهر", live.filter { dateOf(it)?.isAfter(monthStart.minusDays(1)) == true }),
        bucket("السنة", live.filter { dateOf(it)?.isAfter(yearStart.minusDays(1)) == true }),
        bucket(
            "تقفيل الشهر اللي فات",
            live.filter {
                val d = dateOf(it)
                d != null && !d.isBefore(lastMonthStart) && d.isBefore(monthStart)
            }
        )
    )

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 110.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("رجوع", color = Text2, fontSize = 13.sp) }
                Spacer(Modifier.width(8.dp))
                Text("المكسب", color = Text1, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                TextButton(enabled = !loading, onClick = { refresh() }) {
                    Text(if (loading) "بيسحب…" else "حدّثي", color = Accent, fontSize = 12.5.sp)
                }
            }
            Text(
                "بيتسحب من السيرفر كل مرة — مفيش أرقام قديمة. " +
                    "المكسب = المدفوع − تكلفة المنتج − الشحن اللي اتدفع.",
                color = Text3, fontSize = 12.sp, lineHeight = 18.sp
            )
            error?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = StLateFg, fontSize = 12.5.sp, lineHeight = 18.sp)
            }
            Spacer(Modifier.height(12.dp))
        }

        buckets.forEach { b ->
            item {
                AppCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    Text(b.label, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(2.dp))
                    Text("${b.orders.size} أوردر · مدفوع ${num(b.paid)} ج.م", color = Text3, fontSize = 11.5.sp)
                    Spacer(Modifier.height(8.dp))
                    Line("مكسب المنتجات", b.productProfit)
                    Spacer(Modifier.height(4.dp))
                    Line("مكسب/خسارة الشحن", b.shipDiff)
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("الإجمالي", color = Text1, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        Text(
                            num(b.total) + " ج.م",
                            color = if (b.total >= 0) Accent else StLateFg,
                            fontSize = 15.sp, fontWeight = FontWeight.Bold
                        )
                    }
                    if (b.unknownCount > 0) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "غير محسوب: ${b.unknownCount} أوردر (مدفوع ${num(b.unknownPaid)} ج.م) — تكلفة المنتج ناقصة",
                            color = Text2, fontSize = 11.5.sp, lineHeight = 17.sp
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            Text(
                "لو رقم «غير محسوب» كبير، افتحي الأوردر وحطي تكلفة المنتج — الحساب بيتحدّث على طول.",
                color = Text3, fontSize = 11.5.sp, lineHeight = 17.sp
            )
        }
    }
}

@Composable
private fun Line(label: String, value: Double) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Text2, fontSize = 12.5.sp)
        Spacer(Modifier.weight(1f))
        Text(
            num(value) + " ج.م",
            color = if (value >= 0) Text1 else StLateFg,
            fontSize = 12.5.sp, fontWeight = FontWeight.Medium
        )
    }
}
