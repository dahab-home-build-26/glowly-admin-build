package com.glowly.admin

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.OffsetDateTime
import java.time.ZoneId

// ---------- مساعدات بيانات الطلب ----------

internal fun orderCreated(o: OrderRow): OffsetDateTime? {
    val raw = o.json.s("created_at")
    if (raw.isBlank()) return null
    return runCatching { OffsetDateTime.parse(raw) }.getOrNull()
}

/** تاريخ الأوردر الحقيقي: order_date ← booking_date فقط. مفيش رجوع لتاريخ التسجيل. */
internal fun orderRealRaw(o: OrderRow): String =
    o.json.s("order_date").ifBlank { o.json.s("booking_date") }

internal fun orderRealDate(o: OrderRow): OffsetDateTime? {
    val raw = orderRealRaw(o)
    if (raw.isBlank()) return null
    return runCatching { OffsetDateTime.parse(raw) }
        .recoverCatching {
            java.time.LocalDate.parse(raw.take(10)).atStartOfDay(ZoneId.systemDefault()).toOffsetDateTime()
        }
        .recoverCatching {
            java.time.LocalDateTime.parse(raw.take(19)).atZone(ZoneId.systemDefault()).toOffsetDateTime()
        }
        .getOrNull()
}

internal fun arDate(d: java.time.LocalDate, withYear: Boolean = true): String =
    d.format(
        java.time.format.DateTimeFormatter.ofPattern(
            if (withYear) "d MMMM yyyy" else "d MMMM",
            java.util.Locale.forLanguageTag("ar-EG-u-nu-latn")
        )
    )

/** «السبت ٣ يناير» — اسم اليوم بالعربي مع التاريخ. */
internal fun arDayDate(d: java.time.LocalDate, withYear: Boolean = false): String =
    d.format(
        java.time.format.DateTimeFormatter.ofPattern(
            if (withYear) "EEEE d MMMM yyyy" else "EEEE d MMMM",
            java.util.Locale.forLanguageTag("ar-EG-u-nu-latn")
        )
    )

internal fun orderDateShort(o: OrderRow): String {
    val d = orderRealDate(o) ?: return "غير مسجل"
    val ld = d.atZoneSameInstant(ZoneId.systemDefault()).toLocalDate()
    val now = java.time.LocalDate.now()
    return when {
        ld == now -> "النهاردة"
        ld == now.minusDays(1) -> "امبارح"
        ld.year != now.year -> arDate(ld, true)
        else -> arDate(ld, false)
    }
}

internal fun ageText(o: OrderRow): String {
    val t = orderCreated(o) ?: return ""
    val d = Duration.between(t, OffsetDateTime.now())
    val m = d.toMinutes()
    val hours = m / 60
    val days = m / 1440
    return when {
        m < 1 -> "دلوقتي"
        m < 60 -> "من $m دقيقة"
        hours == 1L -> "من ساعة"
        hours == 2L -> "من ساعتين"
        hours < 24 -> "من $hours ساعات"
        days == 1L -> "من يوم"
        days == 2L -> "من يومين"
        days <= 10 -> "من $days أيام"
        else -> "من $days يوم"
    }
}

internal fun itemsSummary(o: OrderRow): String {
    val raw = o.json.s("items_json").ifBlank { o.json.s("items") }
    if (raw.isBlank()) return ""
    return runCatching {
        if (raw.trimStart().startsWith("[")) {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val it = arr.optJSONObject(i) ?: return@mapNotNull null
                val n = it.s("name").ifBlank { it.s("title") }
                val q = it.optInt("qty", it.optInt("quantity", 1))
                if (n.isBlank()) null else if (q > 1) "$n ×$q" else n
            }.joinToString(" + ")
        } else raw
    }.getOrDefault(raw)
}

internal fun isGift(o: OrderRow): Boolean =
    o.json.optBoolean("gift", false) || o.json.optBoolean("is_gift", false)

internal fun isPaid(o: OrderRow): Boolean {
    val mode = o.json.s("pay_mode").lowercase()
    if (mode.contains("cod") || mode.contains("cash") || mode.contains("delivery")) return false
    if (mode.contains("paid") || mode.contains("transfer") || mode.contains("card")) return true
    val rest = o.json.optDouble("rest", 0.0)
    val upfront = o.json.optDouble("upfront", 0.0)
    if (rest > 0) return false
    return upfront > 0
}

/** المدفوع فعليًا: الأوردر المتسلم = الإجمالي، وغيره = المقدم. (زي ميوز) */
internal fun orderPaid(o: OrderRow): Double {
    val total = o.total.toDoubleOrNull() ?: 0.0
    if (o.status.equals("delivered", true)) return total
    val j = o.json
    val up = when {
        j.has("paid_amount") && !j.isNull("paid_amount") -> j.optDouble("paid_amount", 0.0)
        j.has("deposit_amount") && !j.isNull("deposit_amount") -> j.optDouble("deposit_amount", 0.0)
        j.has("upfront") && !j.isNull("upfront") -> j.optDouble("upfront", 0.0)
        j.has("deposit") && !j.isNull("deposit") -> j.optDouble("deposit", 0.0)
        else -> 0.0
    }
    return if (up.isNaN()) 0.0 else up
}

data class OrderMoney(val revenue: Double, val cost: Double?, val margin: Double?)

/** cost=null يعني فيه صنف من غير تكلفة → الهامش غير محسوب (N-47) */
/** سلسلة الاسم: النوع بيتحدد من نص الأوردر — استانلس 140، نحاس 95، وغير كده 95 */
private fun nameNecklaceCost(o: OrderRow, costs: Map<String, Double>): Double {
    val text = listOf(
        o.json.s("custom_note"),
        o.json.s("notes"),
        o.json.s("note"),
        o.json.s("engraving_name"),
        o.json.optJSONObject("custom")?.toString().orEmpty()
    ).joinToString(" ")
    val stainless = listOf("استانلس", "ستانلس", "ستيل", "stainless").any { text.contains(it) }
    return if (stainless) (costs["name-necklace-stainless"] ?: 140.0)
    else (costs["name-necklace"] ?: 95.0)
}

internal fun orderMoney(o: OrderRow, costs: Map<String, Double>): OrderMoney {
    val revenue = orderPaid(o)
    val items = o.json.s("items_json").ifBlank { o.json.s("items") }
    val arr = runCatching { org.json.JSONArray(items) }.getOrNull()
        ?: return OrderMoney(revenue, null, null)
    var cost = 0.0
    var missing = false
    for (i in 0 until arr.length()) {
        val it = arr.optJSONObject(i) ?: continue
        val pid = it.s("id")
        val nm = it.s("name").ifBlank { it.s("title") }
        val qty = it.optInt("qty", it.optInt("quantity", 1))
        // التكلفة: بالـslug، وبعده بالاسم العربي زي ما هو، وبعده بحث جزئي (البريسليت مسجلين بالاسم)
        val isNameNecklace = pid == "name-necklace" || nm.contains("سلسلة اسم") || nm.contains("سلسلة الاسم")
        val c = if (isNameNecklace) nameNecklaceCost(o, costs) else costs[pid]
            ?: costs.entries.firstOrNull { (k, _) -> nm.isNotBlank() && k.trim() == nm.trim() }?.value
            ?: costs.entries.firstOrNull { (k, _) ->
                nm.isNotBlank() && k.length > 3 &&
                    (k.contains(nm.trim()) || nm.trim().contains(k.trim()))
            }?.value
        if (c == null) missing = true else cost += c * qty
    }
    return if (missing) OrderMoney(revenue, null, null) else OrderMoney(revenue, cost, revenue - cost)
}

internal fun isCanceled(o: OrderRow): Boolean =
    o.status.lowercase() in listOf("canceled", "cancelled", "cancel", "ملغي")

/** آخر تحديث للأوردر — ميوز بيحسب «النهاردة» و«الشهر» منه. */
internal fun orderUpdated(o: OrderRow): java.time.OffsetDateTime? {
    val raw = o.json.s("updated_at").ifBlank { o.json.s("created_at") }
    if (raw.isBlank()) return null
    return runCatching { java.time.OffsetDateTime.parse(raw) }
        .recoverCatching {
            java.time.LocalDateTime.parse(raw).atZone(java.time.ZoneId.systemDefault()).toOffsetDateTime()
        }
        .recoverCatching {
            java.time.LocalDate.parse(raw.take(10)).atStartOfDay(java.time.ZoneId.systemDefault()).toOffsetDateTime()
        }
        .getOrNull()
}

internal fun isLate(o: OrderRow): Boolean {
    if (o.status.lowercase() in listOf("delivered", "canceled", "cancelled", "cancel")) return false
    val t = orderCreated(o) ?: return false
    return Duration.between(t, OffsetDateTime.now()).toHours() >= 72
}

internal enum class OrderBucket(val key: String, val label: String) {
    LATE("late", "متأخر"),
    NEW("new", "جديد"),
    PREP("prep", "بيتجهز"),
    WAIT("wait", "مستني شحن"),
    SHIPPED("shipped", "اتشحن"),
    DONE("done", "اتسلم"),
    CANCELED("canceled", "ملغية"),
    OTHER("other", "حالات تانية")
}

internal fun bucketOf(o: OrderRow): OrderBucket? {
    if (isCanceled(o)) return OrderBucket.CANCELED
    if (isLate(o)) return OrderBucket.LATE
    return when (o.status.trim().lowercase()) {
        "new", "جديد" -> OrderBucket.NEW
        "confirmed", "confirmed_order", "prepared", "preparing", "processing", "مؤكد", "بيتجهز" -> OrderBucket.PREP
        "packed", "packaging", "transfer", "ready", "ready_to_ship", "مستني شحن" -> OrderBucket.WAIT
        "shipped", "courier", "with_courier", "out_for_delivery", "in_transit", "اتشحن" -> OrderBucket.SHIPPED
        "delivered", "done", "completed", "اتسلم" -> OrderBucket.DONE
        "canceled", "cancelled", "cancel", "ملغي", "ملغية" -> OrderBucket.CANCELED
        else -> OrderBucket.OTHER
    }
}

/** قالب واتساب حسب حالة الأوردر — الحالة الغامضة بترجع null (واتساب من غير نص جاهز). */
internal fun waKindFor(status: String): String? = when (status.trim().lowercase()) {
    // التجهيز والتحزيم لسه قبل الشحن → رسالة التأكيد
    "new", "جديد", "confirmed", "confirmed_order", "prepared", "preparing", "processing",
    "packed", "packaging", "ready", "ready_to_ship", "مؤكد", "بيتجهز", "مستني شحن" -> "confirm"
    // الشحن يبدأ من «اتشحن» بس
    "shipped", "courier", "with_courier", "out_for_delivery", "in_transit", "transfer", "اتشحن" -> "ship"
    "delivered", "done", "completed", "اتسلم" -> "deliver"
    else -> null
}

/** مكسب الأوردر: manual_profit ← (الإجمالي − تكلفة البنود − الشحن) ← غير محسوب. */
private fun customNum(o: OrderRow, key: String): Double? = runCatching {
    val c = o.json.optJSONObject("custom") ?: o.json.s("custom").takeIf { it.isNotBlank() }?.let { org.json.JSONObject(it) }
    if (c == null || !c.has(key) || c.isNull(key)) null else c.optDouble(key)
}.getOrNull()

/** تكلفة المنتج: عمود product_cost، وبعده custom.product_cost، وبعده جدول التكاليف */
internal fun orderProductCost(o: OrderRow, costs: Map<String, Double>): Double? =
    runCatching { if (o.json.has("product_cost") && !o.json.isNull("product_cost")) o.json.optDouble("product_cost") else null }
        .getOrNull() ?: customNum(o, "product_cost") ?: orderMoney(o, costs).cost

/** الشحن اللي اتدفع للبريد فعليًا: عمود ship_paid، وبعده custom.ship_paid */
internal fun orderShipPaid(o: OrderRow): Double? =
    runCatching { if (o.json.has("ship_paid") && !o.json.isNull("ship_paid")) o.json.optDouble("ship_paid") else null }
        .getOrNull() ?: customNum(o, "ship_paid")

/** الشحن اللي اتحسب على العميلة (ship_cost / ship_charged) */
internal fun orderShipCharged(o: OrderRow): Double? =
    runCatching { if (o.json.has("ship_cost") && !o.json.isNull("ship_cost")) o.json.optDouble("ship_cost") else null }
        .getOrNull() ?: customNum(o, "ship_charged")

/** فرق الشحن = اللي اتحسب على العميلة − اللي اتدفع للبريد (موجب = مكسب) */
internal fun orderShipDiff(o: OrderRow): Double? {
    val charged = orderShipCharged(o) ?: return null
    val paid = orderShipPaid(o) ?: return null
    return charged - paid
}

/** الشحن اللي اتدفع مش متسجل؟ نستخدم ship_cost كتقدير ونعلّمه */
internal fun shipIsEstimate(o: OrderRow): Boolean = orderShipPaid(o) == null && orderShipCharged(o) != null

private fun shipFor(o: OrderRow): Double = orderShipPaid(o) ?: orderShipCharged(o) ?: 0.0

/** مجموع سعر البنود (من غير شحن) — ده أساس مكسب المنتج */
internal fun orderItemsTotal(o: OrderRow): Double? {
    val itemsRaw = o.json.s("items_json").ifBlank { o.json.s("items") }
    val arr = runCatching { org.json.JSONArray(itemsRaw) }.getOrNull() ?: return null
    var sum = 0.0
    var any = false
    for (i in 0 until arr.length()) {
        val it = arr.optJSONObject(i) ?: continue
        val price = it.optDouble("price", 0.0)
        val qty = it.optInt("qty", it.optInt("quantity", 1))
        if (price > 0) { sum += price * qty; any = true }
    }
    return if (any) sum else null
}

/** مكسب المنتج = سعر بيع البنود − تكلفة المنتجات (مفيش شحن هنا خالص) */
internal fun orderProductProfit(o: OrderRow, costs: Map<String, Double>): Double? {
    val pc = orderProductCost(o, costs) ?: return null
    val sale = orderItemsTotal(o) ?: o.total.toDoubleOrNull() ?: return null
    return sale - pc
}

/** نتيجة الشحن — بتتحسب بس لما الشحن يتدفع فعلًا (ship_paid) */
internal fun orderShipResult(o: OrderRow): Double? {
    val charged = orderShipCharged(o) ?: return null
    val paid = orderShipPaid(o) ?: return null
    return charged - paid
}

/** الإجمالي = مكسب المنتج + نتيجة الشحن (لو الشحن اتحسب) */
internal fun orderTotalProfit(o: OrderRow, costs: Map<String, Double>): Double? {
    val prod = orderProductProfit(o, costs) ?: return null
    return prod + (orderShipResult(o) ?: 0.0)
}

internal fun orderProfitRealized(o: OrderRow, costs: Map<String, Double>): Double? {
    val pc = orderProductCost(o, costs) ?: return null
    val paid = orderPaid(o)
    if (paid <= 0 && !o.status.equals("delivered", true)) return null
    return paid - pc - shipFor(o)
}

/** مكسب متوقع = إجمالي الأوردر − التكلفة − الشحن */
internal fun orderProfitExpected(o: OrderRow, costs: Map<String, Double>): Double? {
    val pc = orderProductCost(o, costs) ?: return null
    val total = o.total.toDoubleOrNull() ?: 0.0
    if (total <= 0) return null
    return total - pc - shipFor(o)
}

/**
 * مصدر واحد لكل أرقام المكسب في اللوحة. أي شاشة بتعرض مكسب بتقرا من هنا.
 * المكسب = إجمالي الأوردر − تكلفة المنتج − الشحن المدفوع − المصاريف (المصاريف على مستوى الفترة مش الأوردر).
 */
internal data class ProfitBreakdown(
    val itemsSale: Double?,     // مبيعات البنود (من غير شحن)
    val productCost: Double?,   // تكلفة المنتجات
    val productProfit: Double?, // مبيعات البنود − التكلفة
    val shipCharged: Double?,   // الشحن المتحصل على العميلة
    val shipPaid: Double?,      // الشحن اللي اتدفع للبريد
    val shipProfit: Double?,    // المتحصل − المدفوع
    val orderTotal: Double,     // إجمالي الأوردر زي ما هو متسجل
    val orderProfit: Double?,   // مكسب المنتج + مكسب الشحن
    val realized: Double?,      // المدفوع − التكلفة − الشحن المدفوع
    val expected: Double?,      // الإجمالي − التكلفة − الشحن المدفوع
    val costMissing: Boolean,
    val shipMissing: Boolean
)

internal fun profitOf(o: OrderRow, costs: Map<String, Double>): ProfitBreakdown {
    val cost = orderProductCost(o, costs)
    val charged = orderShipCharged(o)
    val shipPaid = orderShipPaid(o)
    val total = o.total.toDoubleOrNull() ?: 0.0
    val sale = orderItemsTotal(o)
        ?: if (charged != null && total > 0) total - charged else total.takeIf { it > 0 }
    val productProfit = if (cost != null && sale != null) sale - cost else null
    val shipProfit = if (charged != null && shipPaid != null) charged - shipPaid else null
    val orderProfit = productProfit?.let { it + (shipProfit ?: 0.0) }
    val paidMoney = orderPaid(o)
    // المحقق بيتحسب لما فلوس تتحرك فعلًا: العميلة دفعت، أو دفعنا للبريد، أو الأوردر اتسلم.
    // أوردر لسه ما دفعش ومفيش عليه شحن مدفوع = لسه مفيش فلوس اتحركت، مش صفر.
    val realized = when {
        cost == null -> null
        paidMoney > 0 || shipPaid != null || o.status.equals("delivered", true) ->
            paidMoney - cost - (shipPaid ?: 0.0)
        else -> null
    }
    val expected = if (cost == null || total <= 0) null else total - cost - (shipPaid ?: 0.0)
    return ProfitBreakdown(
        itemsSale = sale,
        productCost = cost,
        productProfit = productProfit,
        shipCharged = charged,
        shipPaid = shipPaid,
        shipProfit = shipProfit,
        orderTotal = total,
        orderProfit = orderProfit,
        realized = realized,
        expected = expected,
        costMissing = cost == null,
        shipMissing = charged != null && shipPaid == null
    )
}

/** مراحل ما بعد الشحن — الأوردر فيها يعتبر خرج من قائمة الشغل اليومي. */
internal fun isPostShip(o: OrderRow): Boolean = tabKeyOf(o) in listOf("shipped", "courier", "delivered")

/** الأوردر لسه في مرحلة قبل الشحن (جديد / مؤكد / اتجهز). */
internal fun isPreShip(o: OrderRow): Boolean = tabKeyOf(o) in listOf("new", "confirmed", "prepared")

/**
 * دورة عداد المكسب: الأوردر بيتعد في العداد الجديد لو اتحدّث بعد آخر تصفير.
 * التصفير بيحصل لما آخر أوردر قبل الشحن يتأكد شحنه — واللي اتشحن قبله بيقفل على الرقم اللي كان.
 */
internal fun inProfitCycle(o: OrderRow, resetAt: Long): Boolean {
    if (resetAt <= 0L) return true
    val at = orderUpdated(o)?.toInstant()?.toEpochMilli() ?: 0L
    return at >= resetAt
}

/**
 * مكسب الأوردر = الرقم اللي منار كتبته بإيديها في manual_profit، بالموجب أو بالسالب، زي ما هو.
 * مفيش أي حسبة أوتوماتيك هنا: لو الخانة فاضية النتيجة null («غير محسوب»).
 */
internal fun orderProfit(o: OrderRow, costs: Map<String, Double>): Double? = manualProfitOf(o)

/** الرقم اليدوي زي ما اتخزن بالظبط — null يعني الخانة فاضية. */
internal fun manualProfitOf(o: OrderRow): Double? = runCatching {
    if (o.json.has("manual_profit") && !o.json.isNull("manual_profit")) o.json.optDouble("manual_profit") else null
}.getOrNull()

/**
 * تاب الأوردر — مصدر واحد للحالة الحالية: كل أوردر بيظهر في تاب واحد بس،
 * والعدادات فوق بتتحسب من نفس الدالة فبتطابق اللي ظاهر.
 */
internal fun tabKeyOf(o: OrderRow): String {
    if (isCanceled(o)) return "cancelled"
    return when (o.status.trim().lowercase()) {
        "new", "جديد" -> "new"
        "confirmed", "confirmed_order", "prepared", "preparing", "processing", "مؤكد", "بيتجهز" -> "confirmed"
        "packed", "packaging", "ready", "ready_to_ship", "transfer", "مستني شحن", "انجهز للشحن" -> "prepared"
        "shipped", "in_transit", "اتشحن" -> "shipped"
        "courier", "with_courier", "out_for_delivery", "مع المندوب" -> "courier"
        "delivered", "done", "completed", "اتسلم" -> "delivered"
        else -> "other"
    }
}

private data class NextStep(val label: String, val toStatus: String)

private fun nextStepOf(o: OrderRow): NextStep? = when (o.status.lowercase()) {
    "new" -> NextStep("تأكيد الطلب", "confirmed")
    "confirmed" -> NextStep("ابدئي التجهيز", "packed")
    "packed", "transfer" -> NextStep("اشحنيه", "shipped")
    else -> null
}

// ---------- الشاشة ----------

@OptIn(androidx.compose.material.ExperimentalMaterialApi::class)
@Composable
fun OrdersScreen(
    store: SessionStore,
    orders: List<OrderRow>,
    loading: Boolean,
    error: String?,
    costs: Map<String, Double> = emptyMap(),
    products: List<ProductRow> = emptyList(),
    onRefresh: () -> Unit = {},
    onChanged: (List<OrderRow>) -> Unit
) {
    var open by remember { mutableStateOf<OrderRow?>(null) }
    val pendingRef by Nav.openRef.collectAsState()
    var busyId by remember { mutableStateOf<String?>(null) }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf<String?>(null) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var moveOpen by remember { mutableStateOf(false) }
    var moveErr by remember { mutableStateOf<String?>(null) }
    var moving by remember { mutableStateOf(false) }
    var moveNote by remember { mutableStateOf<String?>(null) }
    var workshopBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var pendingCount by remember { mutableStateOf(Cache.pendingCount(ctx)) }
    var newOpen by remember { mutableStateOf(false) }

    if (newOpen) {
        NewOrderScreen(
            store = store,
            products = products,
            costs = costs,
            onCreated = { onRefresh() },
            onBack = { newOpen = false }
        )
        return
    }

    LaunchedEffect(pendingRef, orders) {
        val ref = pendingRef
        if (ref != null && orders.isNotEmpty()) {
            orders.firstOrNull { it.ref == ref }?.let { open = it }
            Nav.openRef.value = null
        }
    }

    val current = open
    LaunchedEffect(current) { Nav.detailOpen.value = current != null }
    DisposableEffect(Unit) { onDispose { Nav.detailOpen.value = false } }
    if (current != null) {
        OrderDetailScreen(
            order = current,
            store = store,
            costs = costs,
            onBack = { open = null },
            onChanged = { newStatus ->
                onChanged(orders.map { if (it.id == current.id) it.copy(status = newStatus) else it })
                open = current.copy(status = newStatus)
            }
        )
        return
    }

    // تصفير عداد المكسب: لما الشحنات كلها تبقى اتشحنت، وأول تأكيد شحن يحصل بعد كده يبدأ دورة جديدة.
    val prevStatus = remember { mutableMapOf<String, String>() }
    LaunchedEffect(orders) {
        var shipConfirmed = false
        orders.forEach { o ->
            val before = prevStatus[o.id]
            if (before != null && before != o.status && isPostShip(o)) shipConfirmed = true
            prevStatus[o.id] = o.status
        }
        val nothingLeft = orders.none { !isCanceled(it) && isPreShip(it) }
        if (shipConfirmed && nothingLeft) Prefs.setProfitResetAt(ctx, System.currentTimeMillis())
    }

    val statuses = listOf(
        "new" to "جديد",
        "confirmed" to "مؤكد",
        "prepared" to "اتجهز للشحن",
        "shipped" to "اتشحن",
        "courier" to "مع المندوب",
        "delivered" to "اتسلم",
        "cancelled" to "ملغي",
        "other" to "حالات تانية"
    )
    // نفس تصنيف التاب (bucketOf) — مفيش قايمة حالات تانية
    fun matches(o: OrderRow, key: String): Boolean = tabKeyOf(o) == key

    val active = orders.filter { !isCanceled(it) && !it.status.equals("delivered", true) }
    val count = { k: String -> orders.count { matches(it, k) } }
    val waitingShip = count("confirmed") + count("prepared")

    var pulling by remember { mutableStateOf(false) }
    LaunchedEffect(loading) { if (!loading) pulling = false }
    val pullState = rememberPullRefreshState(
        refreshing = pulling,
        onRefresh = { pulling = true; onRefresh() }
    )

    Box(Modifier.fillMaxSize().pullRefresh(pullState)) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("الأوردرات", color = Text1, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${todayDateLine()} · ${nowClock()}",
                            color = Text2, fontSize = 12.sp, maxLines = 1, softWrap = false
                        )
                    }
                    Box(
                        Modifier.clip(RoundedCornerShape(999.dp)).background(Surface)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("${active.size} طلب شغال", color = Text2, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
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
                        Modifier.size(40.dp).background(Surface, CircleShape)
                            .border(1.dp, AccentSoft, CircleShape)
                            .clickable { searchOpen = !searchOpen },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(MuseIcons.search, "بحث", tint = Text2, modifier = Modifier.size(20.dp))
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }

            item {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
                        .background(
                            androidx.compose.ui.graphics.Brush.linearGradient(
                                listOf(Color(0xFFF8E4DF), Color(0xFFF0CFC8), Color(0xFFEBC4BB))
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(104.dp).background(
                            androidx.compose.ui.graphics.Brush.radialGradient(
                                listOf(Color(0xFFE3BE7E), Color(0xFFC79A5B)),
                                center = androidx.compose.ui.geometry.Offset(120f, 90f), radius = 300f
                            ),
                            CircleShape
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$waitingShip", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.SemiBold)
                            Text("مستنية شحن", color = Color.White.copy(alpha = 0.92f), fontSize = 10.sp)
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            HeroStat(count("new"), "جديد", Modifier.weight(1f)) { filter = "new" }
                            HeroStat(count("prepared"), "اتجهز", Modifier.weight(1f)) { filter = "prepared" }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            HeroStat(count("shipped"), "اتشحن", Modifier.weight(1f)) { filter = "shipped" }
                            HeroStat(count("courier"), "مع المندوب", Modifier.weight(1f)) { filter = "courier" }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(14.dp)) }

            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        selecting = !selecting
                        if (!selecting) selected = emptySet()
                        moveNote = null
                    }) {
                        Text(if (selecting) "إلغاء التحديد" else "تحديد", color = Accent, fontSize = 13.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    moveNote?.let { Text(it, color = Text2, fontSize = 12.sp) }
                    if (pendingCount > 0) {
                        TextButton(onClick = {
                            scope.launch {
                                val res = withContext(Dispatchers.IO) { Cache.flush(ctx, store.access) }
                                pendingCount = Cache.pendingCount(ctx)
                                moveNote = if (res.second == 0) "اتزامن ${res.first} تعديل" else "اتزامن ${res.first} وفشل ${res.second}"
                                onRefresh()
                            }
                        }) { Text("$pendingCount مستنية مزامنة", color = StLateFg, fontSize = 12.sp) }
                    }
                    TextButton(onClick = { newOpen = true }) { Text("+ أوردر", color = Accent, fontSize = 12.5.sp) }
                    TextButton(enabled = !workshopBusy, onClick = {
                        val list = if (selected.isNotEmpty()) orders.filter { selected.contains(it.id) } else orders
                        if (list.isEmpty()) return@TextButton
                        workshopBusy = true
                        scope.launch {
                            val urls = withContext(Dispatchers.IO) {
                                list.associate { o ->
                                    val raw = o.json.s("eye_photo_url")
                                    val acc = store.access.orEmpty()
                                    val url = when {
                                        raw.isBlank() -> ""
                                        raw.startsWith("http") -> raw
                                        else -> runCatching { Supabase.signedUrl(acc, raw, OrderPhotos.BUCKET) }.getOrNull()
                                            ?: runCatching { Supabase.signedUrl(acc, raw, "glowly-customer-photos") }.getOrNull()
                                            ?: ""
                                    }
                                    o.id to url
                                }
                            }
                            val res = runCatching {
                                withContext(Dispatchers.IO) { Workshop.build(ctx, list, urls) }
                            }
                            workshopBusy = false
                            res.onSuccess { file ->
                                moveNote = "ملف الورشة جاهز: ${list.size} أوردر"
                                runCatching { Workshop.share(ctx, file) }
                            }.onFailure { moveNote = it.message }
                        }
                    }) { Text(if (workshopBusy) "بيجهّز…" else "ملف الورشة", color = Accent, fontSize = 12.5.sp) }
                }
            }

            item {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OrderChip("الكل", filter == null || filter == "all") { filter = "all" }
                    statuses.forEach { (k, label) ->
                        OrderChip(label, filter == k) { filter = k }
                    }
                }
            }

            statuses.forEach { (key, label) ->
                if (filter == null || filter == "all" || filter == key) {
                    val rows = orders.filter { matches(it, key) }
                        .sortedByDescending { orderCreated(it)?.toInstant()?.toEpochMilli() ?: 0L }
                    if (rows.isNotEmpty()) {
                        item {
                            Row(
                                Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 20.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(label, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f))
                                Box(
                                    Modifier.clip(RoundedCornerShape(999.dp)).background(Surface)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("${rows.size}", color = Text2, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                        items(rows, key = { it.id }) { o ->
                            OrderRowCard(
                                o,
                                profit = profitOf(o, costs).realized,
                                selected = if (selecting) selected.contains(o.id) else null
                            ) {
                                if (selecting) {
                                    selected = if (selected.contains(o.id)) selected - o.id else selected + o.id
                                } else open = o
                            }
                        }
                    }
                }
            }

            if (orders.isEmpty()) {
                item {
                    if (error != null) {
                        Spacer(Modifier.height(24.dp))
                        AppCard(Modifier.fillMaxWidth()) {
                            Text("مش قادرين نجيب الأوردرات", color = Text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(6.dp))
                            Text("النت قطع أو السيرفر مش رادّ — القايمة مش معروضة عشان ما تبقاش ناقصة.", color = Text2, fontSize = 12.5.sp, lineHeight = 19.sp)
                            Spacer(Modifier.height(12.dp))
                            Box(
                                Modifier.clip(RoundedCornerShape(999.dp)).background(Accent)
                                    .clickable { onChanged(orders) }
                                    .padding(horizontal = 18.dp, vertical = 9.dp)
                            ) { Text("جربي تاني", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    } else {
                        Text(
                            "لسه مفيش أوردرات", color = Text2, fontSize = 14.sp,
                            modifier = Modifier.fillMaxWidth().padding(top = 40.dp), textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
        if (selecting) {
            Box(
                Modifier.align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 14.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Surface)
                    .border(1.dp, Border, RoundedCornerShape(24.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${selected.size} محدد", color = Text1, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = {
                        val visible = statuses.flatMap { (k, _) ->
                            orders.filter { matches(it, k) }.map { it.id }
                        }.toSet()
                        selected = if (selected.size == visible.size) emptySet() else visible
                    }) { Text("تحديد الكل", color = Text2, fontSize = 12.sp) }
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.clip(RoundedCornerShape(999.dp))
                            .background(if (selected.isEmpty() || moving) Faint else Accent)
                            .clickable(enabled = selected.isNotEmpty() && !moving) { moveOpen = true }
                            .padding(horizontal = 16.dp, vertical = 9.dp)
                    ) { Text(if (moving) "بننقل…" else "انقل إلى", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }

        PullRefreshIndicator(pulling, pullState, Modifier.align(Alignment.TopCenter), contentColor = Accent)
    }

    if (moveOpen) {
        val targets = listOf(
            "shipped" to "الشحن",
            "packed" to "اتجهز للشحن",
            "out_for_delivery" to "مع المندوب",
            "transfer" to "التحويل وصل",
            "confirmed" to "مؤكد"
        )
        AlertDialog(
            onDismissRequest = { moveOpen = false },
            title = { Text("انقل ${selected.size} أوردر إلى", color = Text1, fontSize = 16.sp) },
            text = {
                Column {
                    targets.forEach { (k, label) ->
                        TextButton(onClick = {
                            moveOpen = false
                            moving = true
                            moveErr = null
                            val ids = selected.toList()
                            scope.launch {
                                val acc = store.access
                                var ok = 0
                                var failMsg: String? = null
                                withContext(Dispatchers.IO) {
                                    ids.forEach { id ->
                                        runCatching {
                                            if (acc.isNullOrEmpty()) throw RuntimeException("مفيش جلسة")
                                            Supabase.patchOrder(acc, id, JSONObject()
                                                .put("status", k)
                                                .put("status_note", "نقلتهم اللوحة في ${nowClock()}")
                                                .put("updated_at", nowIso()))
                                        }.onSuccess { ok++ }.onFailure { if (failMsg == null) failMsg = it.message }
                                    }
                                }
                                // التحقق من السيرفر: بنقرا الأوردرات تاني بدل ما نفترض إنها اتحفظت
                                val fresh = runCatching { withContext(Dispatchers.IO) { fetchOrders(store) } }.getOrNull()
                                if (fresh != null) onChanged(fresh)
                                moving = false
                                moveNote = if (failMsg == null) "اتنقل $ok أوردر" else "نجح $ok وفشل ${ids.size - ok}: $failMsg"
                                moveErr = failMsg
                                if (failMsg == null) selected = emptySet()
                            }
                        }) { Text(label, color = Text1, fontSize = 14.sp) }
                    }
                    moveErr?.let { Text(it, color = StLateFg, fontSize = 12.sp, lineHeight = 18.sp) }
                }
            },
            confirmButton = { TextButton(onClick = { moveOpen = false }) { Text("إلغاء", color = Text2) } }
        )
    }
}

@Composable
private fun OrderChip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(999.dp))
            .background(if (on) Accent else Surface)
            .border(1.dp, if (on) Accent else Border, RoundedCornerShape(999.dp))
            .clickable { onClick() }
            .padding(horizontal = 15.dp, vertical = 8.dp)
    ) {
        Text(
            label, color = if (on) Color.White else Text2, fontSize = 12.sp,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun HeroStat(value: Int, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(Surface.copy(alpha = 0.65f))
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("$value", color = Text1, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(label, color = Text2, fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
private fun OrderRowCard(o: OrderRow, profit: Double? = null, selected: Boolean? = null, onOpen: () -> Unit) {
    AppCard(
        Modifier.fillMaxWidth().padding(top = 10.dp),
        shape = RoundedCornerShape(28.dp),
        padding = 0.dp,
        onClick = onOpen
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected != null) {
                Box(
                    Modifier.size(22.dp)
                        .background(if (selected) Accent else Color.Transparent, CircleShape)
                        .border(1.5.dp, if (selected) Accent else Faint, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
            }
            Box(Modifier.size(36.dp).background(Surface2, CircleShape), contentAlignment = Alignment.Center) {
                Text(firstLetter(o.name), color = Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(o.name, color = Text1, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                Text(
                    itemsSummary(o) + " · " + o.ref,
                    color = Text3, fontSize = 11.5.sp, maxLines = 1
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.Start) {
                Text(
                    if (o.total.isBlank()) "—" else num(o.total.toDoubleOrNull() ?: 0.0),
                    color = Text1, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold
                )
                Text(orderDateShort(o).ifBlank { ageText(o) }, color = Text3, fontSize = 10.5.sp)
                if (profit != null) {
                    Text(
                        "مكسب " + num(profit),
                        color = if (profit >= 0) Accent else StLateFg,
                        fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
