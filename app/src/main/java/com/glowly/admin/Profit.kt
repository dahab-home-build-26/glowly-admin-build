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
 * صفحة المكسب. كل رقم فيها جاي من profitOf() — نفس الدالة اللي شاشة الأوردر بتستخدمها.
 * المكسب = إجمالي الأوردر − تكلفة المنتج − الشحن اللي اتدفع − مصاريف الفترة.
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
    var expenses by remember { mutableStateOf<List<Pair<String, Double>>>(emptyList()) }

    val today = LocalDate.now()
    val yearStart = today.withDayOfYear(1)

    fun refresh() {
        loading = true
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val fresh = fetchOrders(store)
                    val acc = store.access
                    val exp = if (acc.isNullOrBlank()) emptyList() else Supabase.expensesList(acc, yearStart.toString())
                    fresh to exp
                }
            }.onSuccess { (fresh, exp) ->
                onChanged(fresh)
                expenses = exp
                error = null
            }.onFailure { error = it.message }
            loading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    val ctx = androidx.compose.ui.platform.LocalContext.current
    val resetAt = Prefs.profitResetAt(ctx)
    val live = orders.filter { !isCanceled(it) && inProfitCycle(it, resetAt) }
    fun dateOf(o: OrderRow): LocalDate? =
        orderUpdated(o)?.atZoneSameInstant(ZoneId.systemDefault())?.toLocalDate()

    data class Period(val label: String, val from: LocalDate, val to: LocalDate)

    data class Bucket(
        val label: String,
        val orders: List<OrderRow>,
        val ordersTotal: Double,
        val itemsSale: Double,
        val productCost: Double,
        val productProfit: Double,
        val shipCharged: Double,
        val shipPaid: Double,
        val shipProfit: Double,
        val orderProfit: Double,
        val realized: Double,
        val expected: Double,
        val paidCollected: Double,
        val stillDue: Double,
        val unknownRealizedCount: Int,
        val expenses: Double,
        val net: Double,
        val unknownCostCount: Int,
        val unknownCostTotal: Double,
        val shipUnknownCount: Int,
        val manualMissingCount: Int
    )

    fun bucket(p: Period): Bucket {
        val list = live.filter { o ->
            val d = dateOf(o)
            d != null && !d.isBefore(p.from) && !d.isAfter(p.to)
        }
        var ordersTotal = 0.0
        var sale = 0.0
        var cost = 0.0
        var prodProfit = 0.0
        var charged = 0.0
        var paidShip = 0.0
        var shipProfit = 0.0
        var orderProfit = 0.0
        var manualMissing = 0
        var unknown = 0
        var unknownTotal = 0.0
        var shipUnknown = 0
        var realized = 0.0
        var expected = 0.0
        var collected = 0.0
        var stillDue = 0.0
        var unknownRealized = 0
        for (o in list) {
            val b = profitOf(o, costs)
            ordersTotal += b.orderTotal
            b.itemsSale?.let { sale += it }
            b.shipCharged?.let { charged += it }
            b.shipPaid?.let { paidShip += it }
            b.shipProfit?.let { shipProfit += it }
            if (b.costMissing) {
                unknown++
                unknownTotal += b.orderTotal
                unknownRealized++
            } else {
                b.productCost?.let { cost += it }
                b.productProfit?.let { prodProfit += it }
            }
            // المكسب اللي بيتعرض = الرقم اللي منار كتبته بإيدها. مش متسجل ≠ صفر.
            val manual = manualProfitOf(o)
            if (manual != null) orderProfit += manual else manualMissing++
            val got = orderPaid(o)
            collected += got
            stillDue += (b.orderTotal - got).coerceAtLeast(0.0)
            // المحقق = فلوس اتقبضت فعلًا ناقص التكلفة والشحن المدفوع
            b.realized?.let { realized += it }
            // المتوقع = لو الباقي كله اتقبض
            b.expected?.let { expected += it }
        }
        val exp = expenses.filter { (day, _) ->
            val d = runCatching { LocalDate.parse(day.take(10)) }.getOrNull()
            d != null && !d.isBefore(p.from) && !d.isAfter(p.to)
        }.sumOf { it.second }
        return Bucket(
            label = p.label,
            orders = list,
            ordersTotal = ordersTotal,
            itemsSale = sale,
            productCost = cost,
            productProfit = prodProfit,
            shipCharged = charged,
            shipPaid = paidShip,
            shipProfit = shipProfit,
            orderProfit = orderProfit,
            realized = realized,
            expected = expected,
            paidCollected = collected,
            stillDue = stillDue,
            unknownRealizedCount = unknownRealized,
            expenses = exp,
            net = realized - exp,
            unknownCostCount = unknown,
            unknownCostTotal = unknownTotal,
            shipUnknownCount = shipUnknown,
            manualMissingCount = manualMissing
        )
    }

    val weekStart = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val monthStart = today.withDayOfMonth(1)
    val lastMonthStart = monthStart.minusMonths(1)

    val buckets = listOf(
        bucket(Period("النهاردة", today, today)),
        bucket(Period("الأسبوع", weekStart, today)),
        bucket(Period("الشهر", monthStart, today)),
        bucket(Period("السنة", yearStart, today)),
        bucket(Period("الشهر اللي فات", lastMonthStart, monthStart.minusDays(1)))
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
                "المكسب هنا هو الرقم اللي بتكتبيه بإيدك في كل أوردر — مفيش أي حسبة أوتوماتيك. " +
                    "الأوردر اللي لسه من غير رقم بيظهر «مش متسجل» ومش بيتحسب في المجموع.",
                color = Text3, fontSize = 12.sp, lineHeight = 18.sp
            )
            if (resetAt > 0L) {
                val fromDay = java.time.Instant.ofEpochMilli(resetAt)
                    .atZone(ZoneId.systemDefault()).toLocalDate()
                Spacer(Modifier.height(6.dp))
                Text(
                    "الأرقام محسوبة من ${arDayDate(fromDay)} — بعد آخر تصفير لعداد المكسب. اللي قبل كده متقفل على رقمه.",
                    color = Text3, fontSize = 11.5.sp, lineHeight = 17.sp
                )
            }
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
                    Text("${b.orders.size} أوردر · إجمالي ${num(b.ordersTotal)} ج.م", color = Text3, fontSize = 11.5.sp)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "اتقبض ${num(b.paidCollected)} · لسه عند الاستلام ${num(b.stillDue)} ج.م",
                        color = Text3, fontSize = 11.5.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    // التلاتة اللي منار طلبتهم: مكسب المنتج لوحده، والشحن لوحده، والنهائي
                    SignedLine("تفصيل محسوب: مكسب المنتج", b.productProfit)
                    Spacer(Modifier.height(4.dp))
                    if (b.shipUnknownCount > 0 && b.shipProfit == 0.0) {
                        SignedLine("تفصيل محسوب: مكسب / خسارة الشحن", null, note = "لسه متحسبش")
                    } else {
                        SignedLine("تفصيل محسوب: مكسب / خسارة الشحن", b.shipProfit)
                    }
                    Spacer(Modifier.height(8.dp))
                    val anyManual = b.orders.size > b.manualMissingCount
                    SignedLine(
                        "المكسب النهائي (بإيدك)",
                        if (anyManual) b.orderProfit else null,
                        bold = true,
                        note = "مش متسجل"
                    )
                    if (b.manualMissingCount > 0) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "${b.manualMissingCount} أوردر من ${b.orders.size} لسه من غير مكسب متسجل — مش محسوبين في المجموع",
                            color = Text3, fontSize = 11.5.sp, lineHeight = 17.sp
                        )
                    }
                    if (b.expenses > 0) {
                        Spacer(Modifier.height(4.dp))
                        Line("المصاريف", -b.expenses)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("الفلوس", color = Text3, fontSize = 11.sp)
                    Spacer(Modifier.height(4.dp))
                    Line("اتقبض", b.paidCollected)
                    Spacer(Modifier.height(3.dp))
                    Line("لسه عند الاستلام", b.stillDue)
                    Spacer(Modifier.height(3.dp))
                    Line("مكسب محقق (اتقبض − تكلفة − شحن مدفوع)", b.realized)
                    Spacer(Modifier.height(3.dp))
                    Line("مكسب متوقع (لو الباقي اتقبض)", b.expected)
                    if (b.expenses > 0) {
                        Spacer(Modifier.height(3.dp))
                        Line("صافي بعد المصاريف", b.net)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("التفصيل", color = Text3, fontSize = 11.sp)
                    Spacer(Modifier.height(4.dp))
                    Line("مبيعات البنود", b.itemsSale)
                    Spacer(Modifier.height(3.dp))
                    Line("تكلفة المنتجات", -b.productCost)
                    Spacer(Modifier.height(3.dp))
                    Line("الشحن المتحصل", b.shipCharged)
                    Spacer(Modifier.height(3.dp))
                    Line("الشحن المدفوع", -b.shipPaid)
                    if (b.unknownCostCount > 0) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "غير محسوب: ${b.unknownCostCount} أوردر (إجمالي ${num(b.unknownCostTotal)} ج.م) — تكلفة المنتج ناقصة",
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
private fun Line(label: String, value: Double?, bold: Boolean = false, note: String = "") {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label, color = if (bold) Text1 else Text2, fontSize = 12.5.sp,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal
        )
        Spacer(Modifier.weight(1f))
        if (value == null) {
            Text(note.ifBlank { "—" }, color = Text3, fontSize = 12.sp)
        } else {
            Text(
                num(value) + " ج.م",
                color = if (value >= 0) Text1 else StLateFg,
                fontSize = 12.5.sp,
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Medium
            )
        }
    }
}

/** سطر مكسب بإشارة واضحة: + ٨٠ / − ٢٠ / — */
@Composable
private fun SignedLine(label: String, value: Double?, bold: Boolean = false, note: String = "") {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label, color = if (bold) Text1 else Text2,
            fontSize = if (bold) 14.sp else 13.sp,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal
        )
        Spacer(Modifier.weight(1f))
        when {
            value == null -> Text(note.ifBlank { "—" }, color = Text3, fontSize = 12.sp)
            else -> Text(
                (if (value >= 0) "+ " else "− ") + num(kotlin.math.abs(value)) + " ج.م",
                color = if (value >= 0) Accent else StLateFg,
                fontSize = if (bold) 15.sp else 13.5.sp,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold
            )
        }
    }
}
