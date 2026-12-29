package com.glowly.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** ترميز طرق الدفع زي ما بييجي في الأوردرات. */
internal fun payModeAr(raw: String): String = when (raw.trim().lowercase()) {
    "cod", "cash", "cash_on_delivery" -> "عند الاستلام"
    "transfer", "instapay", "bank", "bank_transfer" -> "تحويل بنكي"
    "vodafone", "vodafone_cash", "wallet" -> "محفظة إلكترونية"
    "card", "visa", "mastercard" -> "بطاقة"
    "paid", "full" -> "مدفوع بالكامل"
    else -> raw.trim()
}

@Composable
fun PaymentsScreen(orders: List<OrderRow>, onBack: () -> Unit) {
    androidx.activity.compose.BackHandler { onBack() }
    val live = remember(orders) { orders.filter { !isCanceled(it) } }
    val byMode = remember(live) {
        live.map { o ->
            val mode = payModeAr(o.json.s("pay_mode"))
            (mode.ifBlank { "غير محدد" }) to o
        }.groupBy { it.first }
            .map { (mode, rows) ->
                Triple(mode, rows.size, rows.sumOf { it.second.total.toDoubleOrNull() ?: 0.0 })
            }
            .sortedByDescending { it.second }
    }
    val paid = remember(live) { live.count { isPaid(it) } }
    val collected = remember(live) { live.sumOf { orderPaid(it) } }
    val due = remember(live) { live.sumOf { (it.total.toDoubleOrNull() ?: 0.0) - orderPaid(it) }.coerceAtLeast(0.0) }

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
                        Text("طرق الدفع", color = Text1, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("من الأوردرات الحقيقية", color = Text2, fontSize = 13.sp)
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    StatRow("اتحصل فعلًا", money(collected))
                    StatRow("متبقي عند الاستلام", money(due))
                    StatRow("أوردرات مدفوعة بالكامل", "$paid من ${live.size}")
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
            item { SectionTitle("الطرق المستخدمة · ${byMode.size}") }
            item { Spacer(Modifier.height(8.dp)) }
            if (byMode.isEmpty()) {
                item {
                    Text(
                        "مفيش أوردرات مسجلة بطريقة دفع لحد الآن",
                        color = Text2, fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                items(byMode) { (mode, count, sum) ->
                    AppCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).clip(CircleShape).background(AccentSoft), contentAlignment = Alignment.Center) {
                                Text("%", color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(mode, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text("$count أوردر · إجمالي ${money(sum)}", color = Text2, fontSize = 12.5.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
            item {
                Text(
                    "طرق الدفع بتتسجل من السايت مع كل أوردر. التطبيق بيقراها ويعرضها — مفيش تغيير لطرق الدفع أو لحساب الأوردر من هنا.",
                    color = Text2, fontSize = 12.sp, lineHeight = 20.sp,
                    modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}
