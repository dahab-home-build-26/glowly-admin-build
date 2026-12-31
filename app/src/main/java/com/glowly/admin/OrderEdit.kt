package com.glowly.admin

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * تعديل كامل للأوردر: UPDATE على glowly_orders، وبعدها بنقرا الأوردر من السيرفر
 * وبنرجّع الصف الجديد للشاشة. لو الحفظ فشل بيظهر الخطأ بكوده — مفيش تحديث وهمي.
 */
@Composable
fun OrderEditDialog(
    order: OrderRow,
    store: SessionStore?,
    costs: Map<String, Double> = emptyMap(),
    onSaved: (OrderRow) -> Unit,
    onClose: () -> Unit
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember(order.id) { mutableStateOf(order.name) }
    var phone by remember(order.id) { mutableStateOf(order.phone) }
    var address by remember(order.id) { mutableStateOf(order.json.s("address")) }
    var gov by remember(order.id) {
        mutableStateOf(order.json.s("governorate").ifBlank { order.json.s("city") })
    }
    var total by remember(order.id) { mutableStateOf(order.total) }
    var upfront by remember(order.id) { mutableStateOf(num(orderPaid(order))) }
    var rest by remember(order.id) {
        val r = if (order.json.has("rest") && !order.json.isNull("rest")) order.json.optDouble("rest", 0.0) else 0.0
        mutableStateOf(if (r > 0) num(r) else num((order.total.toDoubleOrNull() ?: 0.0) - orderPaid(order)))
    }
    var courier by remember(order.id) { mutableStateOf(order.json.s("courier")) }
    var tracking by remember(order.id) { mutableStateOf(order.json.s("tracking")) }
    var notes by remember(order.id) {
        mutableStateOf(
            order.json.s("notes").ifBlank {
                order.json.s("note").ifBlank { order.json.s("note_internal") }
            }
        )
    }
    var customNote by remember(order.id) { mutableStateOf(order.json.s("custom_note")) }
    var productCost by remember(order.id) {
        mutableStateOf(orderProductCost(order, costs)?.let { if (it > 0) num(it) else "" } ?: "")
    }
    var shipPaid by remember(order.id) {
        mutableStateOf(orderShipPaid(order)?.let { num(it) } ?: "")
    }
    var shipCharged by remember(order.id) {
        mutableStateOf(orderShipCharged(order)?.let { num(it) } ?: "")
    }
    // مكسب الأوردر: خانة يدوية بحتة — منار بتكتب الرقم بنفسها (موجب أو سالب) وبيتحفظ زي ما هو.
    var manualProfit by remember(order.id) {
        mutableStateOf(manualProfitOf(order)?.let { num(it) } ?: "")
    }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text("تعديل الأوردر ${order.ref}", color = Text1, fontSize = 16.sp) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, label = { Text("الاسم") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(phone, { phone = it.filter { ch -> ch.isDigit() || ch == '+' } },
                    label = { Text("التليفون") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(address, { address = it }, label = { Text("العنوان") },
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(gov, { gov = it }, label = { Text("المحافظة") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth()) {
                    OutlinedTextField(total, { total = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("المبلغ") }, singleLine = true, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(6.dp))
                    OutlinedTextField(upfront, { upfront = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("الديبوزت") }, singleLine = true, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(6.dp))
                    OutlinedTextField(rest, { rest = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("المتبقي") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth()) {
                    OutlinedTextField(courier, { courier = it }, label = { Text("الشركة") },
                        singleLine = true, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(6.dp))
                    OutlinedTextField(tracking, { tracking = it }, label = { Text("رقم الشحنة") },
                        singleLine = true, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(notes, { notes = it }, label = { Text("الملاحظات") },
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(customNote, { customNote = it }, label = { Text("ملاحظة التخصيص") },
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Text("التكاليف والمكسب", color = Text1, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    productCost, { productCost = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("تكلفة المنتج (دفعتيها للمورد)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        shipPaid, { shipPaid = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("شحن دفعتيها") }, singleLine = true, modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    OutlinedTextField(
                        shipCharged, { shipCharged = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("شحن على العميلة") }, singleLine = true, modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    manualProfit,
                    { v -> manualProfit = v.filter { ch -> ch.isDigit() || ch == '.' || ch == '-' || ch == '+' } },
                    label = { Text("مكسب الأوردر (بإيدك)") },
                    placeholder = { Text("مثال: 50 أو -20") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "الرقم ده بيتحفظ زي ما كتبتيه — مفيش أي حسبة أوتوماتيك. سيبيه فاضي لو لسه مش معروف.",
                    color = Muted, fontSize = 11.5.sp, lineHeight = 16.sp
                )
                err?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = StLateFg, fontSize = 12.sp, lineHeight = 18.sp)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && name.isNotBlank(), onClick = {
                busy = true
                err = null
                scope.launch {
                    val body = JSONObject().apply {
                        put("name", name.trim())
                        put("phone", phone.trim())
                        put("address", address.trim())
                        put("governorate", gov.trim())
                        put("total", total.toDoubleOrNull() ?: 0.0)
                        put("upfront", upfront.toDoubleOrNull() ?: 0.0)
                        put("rest", rest.toDoubleOrNull() ?: 0.0)
                        put("courier", courier.trim())
                        put("tracking", tracking.trim())
                        put("notes", notes.trim())
                        put("custom_note", customNote.trim())
                        put("updated_at", nowIso())
                        productCost.toDoubleOrNull()?.let { put("product_cost", it) }
                        shipPaid.toDoubleOrNull()?.let { put("ship_paid", it) }
                        shipCharged.toDoubleOrNull()?.let { put("ship_cost", it) }
                        put("manual_profit", manualProfit.trim().toDoubleOrNull() ?: JSONObject.NULL)
                    }
                    val res = runCatching {
                        withContext(Dispatchers.IO) {
                            val acc = store?.access ?: throw RuntimeException("مفيش جلسة — سجّلي دخول تاني")
                            try {
                                Supabase.patchOrder(acc, order.id, body)
                                // سجل التعديلات: بنسجّل اللي اتغيّر فعلًا بس
                                runCatching {
                                    Supabase.addOrderEdit(acc, order.id, "الإجمالي", order.json.s("total"), (total.toDoubleOrNull() ?: 0.0).toString())
                                    Supabase.addOrderEdit(acc, order.id, "المدفوع", order.json.s("upfront"), (upfront.toDoubleOrNull() ?: 0.0).toString())
                                    Supabase.addOrderEdit(acc, order.id, "الباقي", order.json.s("rest"), (rest.toDoubleOrNull() ?: 0.0).toString())
                                    Supabase.addOrderEdit(acc, order.id, "ملاحظة", order.json.s("notes"), notes.trim())
                                }
                            } catch (e: Exception) {
                                val m = (e.message ?: "")
                                if (m.contains("42703") || m.contains("column")) {
                                    // العمود مش موجود — نحفظ التكاليف جوه custom (jsonb) بدل ما الحفظ يفشل
                                    val c = order.json.optJSONObject("custom")
                                        ?: runCatching { JSONObject(order.json.s("custom")) }.getOrDefault(JSONObject())
                                    productCost.toDoubleOrNull()?.let { c.put("product_cost", it) }
                                    shipPaid.toDoubleOrNull()?.let { c.put("ship_paid", it) }
                                    shipCharged.toDoubleOrNull()?.let { c.put("ship_charged", it) }
                                    val b2 = JSONObject().apply {
                                        put("custom", c)
                                        put("updated_at", nowIso())
                                    }
                                    Supabase.patchOrder(acc, order.id, b2)
                                } else throw e
                            }
                            // تعلّم تكلفة المنتج: لو الأوردر لمنتج واحد، نحفظها كافتراضي للمرات الجاية
                            val cost = productCost.toDoubleOrNull()
                            if (cost != null && cost > 0) {
                                val itemsRaw = order.json.s("items_json").ifBlank { order.json.s("items") }
                                val arr = runCatching { org.json.JSONArray(itemsRaw) }.getOrNull()
                                val pid = if (arr != null && arr.length() == 1) arr.optJSONObject(0)?.s("id") else ""
                                if (!pid.isNullOrBlank()) runCatching { Supabase.setCost(acc, pid, cost) }
                            }
                        }
                    }
                    busy = false
                    res.onFailure {
                        // أوف لاين: بنسجل التعديل في الطابور المحلي بدل ما يضيع
                        Cache.enqueue(ctx, order.id, body)
                        err = (it.message ?: "الحفظ فشل") + "\nاتسجل محليًا وهيتبعت أول ما النت يرجع."
                    }
                    if (res.isSuccess) {
                        // قراءة من السيرفر بعد الحفظ — الشاشة تتحدث من الداتا مش من الفورم
                        val fresh = runCatching {
                            withContext(Dispatchers.IO) { fetchOrders(store!!) }
                        }.getOrNull()
                        val row = fresh?.firstOrNull { it.id == order.id }
                        if (row != null) {
                            onSaved(row)
                            onClose()
                        } else {
                            err = "اتحفظ، بس مش قادر أقرا الأوردر تاني — اسحبي للتحديث"
                        }
                    }
                }
            }) { Text(if (busy) "بيحفظ…" else "حفظ", color = Accent, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = { if (!busy) onClose() }) { Text("إلغاء", color = Text2) } }
    )
}
