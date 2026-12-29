package com.glowly.admin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * قايمة الشحن: الأوردرات المستنية الشحن، بكل بياناتها جاهزة للتسجيل على البريد،
 * ومكان رقم البوليصة. الوزن الافتراضي ١ كجم وبيتحفظ في custom.weight_kg.
 */
@Composable
fun ShipPrepScreen(
    store: SessionStore,
    orders: List<OrderRow>,
    onChanged: (List<OrderRow>) -> Unit,
    onBack: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf<String?>(null) }
    var busyId by remember { mutableStateOf<String?>(null) }

    val rows = orders.filter { it.status.lowercase() in listOf("shipped", "packed") }
        .sortedByDescending { orderCreated(it)?.toInstant()?.toEpochMilli() ?: 0L }

    fun customOf(o: OrderRow): JSONObject =
        o.json.optJSONObject("custom") ?: runCatching { JSONObject(o.json.s("custom")) }.getOrDefault(JSONObject())

    fun weightOf(o: OrderRow): String {
        val w = customOf(o).optDouble("weight_kg", 0.0)
        return if (w > 0) trimNum(w) else "1"
    }

    fun shipCostOf(o: OrderRow): String {
        val direct = o.json.optDouble("ship_cost", 0.0)
        return if (direct > 0) trimNum(direct) else ""
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 110.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("رجوع", color = Text2, fontSize = 13.sp) }
                Spacer(Modifier.width(8.dp))
                Text("قايمة الشحن (البريد)", color = Text1, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "الأوردرات اللي حالتها «اتشحن» أو «اتجهز». الوزن الافتراضي ١ كجم (أول كيلو في البريد) وتقدري تغيّريه لكل شحنة.",
                color = Text3, fontSize = 12.sp, lineHeight = 18.sp
            )
            note?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = Accent, fontSize = 12.5.sp, lineHeight = 18.sp)
            }
            Spacer(Modifier.height(10.dp))
            if (rows.isNotEmpty()) {
                TextButton(onClick = {
                    val text = buildString {
                        appendLine("الاسم\tالتليفون\tالعنوان\tالمحافظة\tالمحتوى\tالوزن\tسعر الشحن\tرقم البوليصة")
                        rows.forEach { o ->
                            appendLine(
                                listOf(
                                    o.name, o.phone,
                                    o.json.s("address").replace("\n", " "),
                                    o.json.s("governorate").ifBlank { o.json.s("city") },
                                    itemsSummary(o),
                                    weightOf(o) + " كجم",
                                    shipCostOf(o).ifBlank { "—" },
                                    o.json.s("tracking")
                                ).joinToString("\t")
                            )
                        }
                    }
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("قايمة الشحن", text))
                    note = "اتنسخت ${rows.size} شحنة — الصقيها في الإيميل"
                }) { Text("انسخي القايمة كلها", color = Accent, fontSize = 12.5.sp) }
            }
        }

        if (rows.isEmpty()) {
            item {
                Text(
                    "مفيش أوردرات مستنية شحن دلوقتي", color = Text2, fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().padding(top = 30.dp)
                )
            }
        }

        items(rows, key = { it.id }) { o ->
            var weight by remember(o.id) { mutableStateOf(weightOf(o)) }
            var tracking by remember(o.id) { mutableStateOf(o.json.s("tracking")) }
            AppCard(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(o.name, color = Text1, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(2.dp))
                        Text(o.phone + " · " + o.ref, color = Text3, fontSize = 11.5.sp)
                    }
                    Text(statusStyle(o.status).label, color = statusStyle(o.status).fg, fontSize = 11.5.sp)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    listOf(
                        o.json.s("governorate").ifBlank { o.json.s("city") },
                        o.json.s("address")
                    ).filter { it.isNotBlank() }.joinToString(" — "),
                    color = Text2, fontSize = 12.sp, lineHeight = 18.sp
                )
                Spacer(Modifier.height(4.dp))
                Text("المحتوى: " + itemsSummary(o), color = Text2, fontSize = 12.sp)
                Text(
                    "سعر الشحن: " + shipCostOf(o).ifBlank { "— (مش متسجل على الأوردر)" },
                    color = Text2, fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = weight, onValueChange = { weight = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("الوزن (كجم)") }, singleLine = true,
                        modifier = Modifier.width(120.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        value = tracking, onValueChange = { tracking = it },
                        label = { Text("رقم البوليصة") }, singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (o.json.s("tracking").isBlank()) "لسه ما اتسجلتش" else "متسجلة", color = Text3, fontSize = 11.5.sp)
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        enabled = busyId != o.id,
                        onClick = {
                            busyId = o.id
                            note = null
                            scope.launch {
                                val body = JSONObject()
                                body.put("tracking", tracking.trim())
                                body.put("courier", "البريد")
                                val c = customOf(o)
                                c.put("weight_kg", weight.toDoubleOrNull() ?: 1.0)
                                body.put("custom", c)
                                body.put("updated_at", nowIso())
                                val res = runCatching {
                                    withContext(Dispatchers.IO) {
                                        val acc = store.access ?: throw RuntimeException("مفيش جلسة")
                                        Supabase.patchOrder(acc, o.id, body)
                                    }
                                }
                                // تحقق من السيرفر قبل ما نقول إنه اتحفظ
                                val fresh = runCatching { withContext(Dispatchers.IO) { fetchOrders(store) } }.getOrNull()
                                if (fresh != null) onChanged(fresh)
                                val saved = fresh?.firstOrNull { it.id == o.id }
                                busyId = null
                                note = when {
                                    res.isFailure -> res.exceptionOrNull()?.message
                                    saved != null && saved.json.s("tracking") == tracking.trim() ->
                                        "اتحفظت ${o.ref} — بوليصة ${tracking.trim()}"
                                    else -> "السيرفر مرجّعش رقم البوليصة — جربي تاني"
                                }
                            }
                        }
                    ) { Text(if (busyId == o.id) "بيتحفظ…" else "حفظ البوليصة", color = Accent, fontSize = 12.5.sp) }
                }
            }
        }
    }
}

private fun trimNum(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
