package com.glowly.admin

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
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
import org.json.JSONArray
import org.json.JSONObject

/** أوردر جديد: بيكتب في نفس جدول المتجر، وبيقرا الصف اللي رجع قبل ما يظهر في القايمة. */
@Composable
fun NewOrderScreen(
    store: SessionStore,
    products: List<ProductRow>,
    costs: Map<String, Double>,
    onCreated: () -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var gov by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var product by remember { mutableStateOf<ProductRow?>(null) }
    var qty by remember { mutableStateOf("1") }
    var price by remember { mutableStateOf("") }
    var shipping by remember { mutableStateOf("") }
    var deposit by remember { mutableStateOf("") }
    var payFull by remember { mutableStateOf(true) }
    var notes by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf<String?>(null) }
    var prodOpen by remember { mutableStateOf(false) }
    var govOpen by remember { mutableStateOf(false) }
    var govs by remember { mutableStateOf<List<Pair<String, Double?>>>(emptyList()) }

    LaunchedEffect(Unit) {
        runCatching {
            withContext(Dispatchers.IO) {
                val acc = store.access ?: throw RuntimeException("مفيش جلسة")
                Supabase.setting(acc, "shipping_zones")
            }
        }.onSuccess { raw ->
            val arr = runCatching { JSONArray(raw ?: "[]") }.getOrDefault(JSONArray())
            govs = (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                o.s("gov") to (if (o.has("price") && !o.isNull("price")) o.optDouble("price") else null)
            }
        }
    }

    fun save() {
        busy = true
        err = null
        scope.launch {
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    val acc = store.access ?: throw RuntimeException("مفيش جلسة — سجّلي دخول تاني")
                    val p = product
                    val items = JSONArray().apply {
                        if (p != null) {
                            put(JSONObject().apply {
                                put("id", p.id)
                                put("name", p.name)
                                put("qty", qty.toIntOrNull() ?: 1)
                                put("price", price.toDoubleOrNull() ?: p.price)
                            })
                        }
                    }
                    val total = (price.toDoubleOrNull() ?: p?.price ?: 0.0) * (qty.toIntOrNull() ?: 1) +
                        (shipping.toDoubleOrNull() ?: 0.0)
                    val paid = if (payFull) total else (deposit.toDoubleOrNull() ?: 0.0)
                    val ref = "GLW-" + (1000 + (Math.random() * 9000).toInt())
                    val body = JSONObject().apply {
                        put("ref", ref)
                        put("name", name.trim())
                        put("phone", phone.trim())
                        put("governorate", gov)
                        put("address", address.trim())
                        put("items_json", items.toString())
                        put("total", total)
                        put("upfront", paid)
                        put("ship_cost", shipping.toDoubleOrNull() ?: JSONObject.NULL)
                        put("status", "new")
                        put("notes", notes.trim())
                        put("created_at", nowIso())
                        put("updated_at", nowIso())
                        if (p != null) costs[p.id]?.let { put("product_cost", it) }
                    }
                    Supabase.insertOrder(acc, body)
                }
            }
            busy = false
            res.onSuccess { row ->
                done = "اتعمل أوردر " + row.s("ref")
                onCreated()
            }.onFailure { err = it.message }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("رجوع", color = Text2, fontSize = 13.sp) }
            Spacer(Modifier.width(8.dp))
            Text("أوردر جديد", color = Text1, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(name, { name = it }, label = { Text("اسم العميلة") }, singleLine = true,
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(phone, { phone = it.filter { c -> c.isDigit() || c == '+' } },
            label = { Text("التليفون") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Column {
            OutlinedTextField(gov, { }, label = { Text("المحافظة") }, readOnly = true, singleLine = true,
                modifier = Modifier.fillMaxWidth().clickable { govOpen = true })
            DropdownMenu(expanded = govOpen, onDismissRequest = { govOpen = false }) {
                govs.forEach { (g, pr) ->
                    DropdownMenuItem(text = { Text(if (pr != null) "$g — $pr ج.م" else g, color = Text1) }, onClick = {
                        gov = g
                        if (pr != null) shipping = pr.toInt().toString()
                        govOpen = false
                    })
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(address, { address = it }, label = { Text("العنوان") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Column {
            OutlinedTextField(
                product?.name ?: "", { }, label = { Text("المنتج") }, readOnly = true, singleLine = true,
                modifier = Modifier.fillMaxWidth().clickable { prodOpen = true }
            )
            DropdownMenu(expanded = prodOpen, onDismissRequest = { prodOpen = false }) {
                products.forEach { p ->
                    DropdownMenuItem(text = { Text(p.name, color = Text1) }, onClick = {
                        product = p
                        if (p.price > 0) price = p.price.toInt().toString()
                        prodOpen = false
                    })
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            OutlinedTextField(qty, { qty = it.filter { c -> c.isDigit() } }, label = { Text("العدد") },
                singleLine = true, modifier = Modifier.width(90.dp))
            Spacer(Modifier.width(6.dp))
            OutlinedTextField(price, { price = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("سعر المنتج") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            OutlinedTextField(shipping, { shipping = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("الشحن") }, singleLine = true, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(6.dp))
            OutlinedTextField(deposit, { deposit = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("الديبوزت") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Switch(checked = payFull, onCheckedChange = { payFull = it })
            Spacer(Modifier.width(8.dp))
            Text(if (payFull) "دفع كامل" else "ديبوزت والباقي عند الاستلام", color = Text2, fontSize = 13.sp)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(notes, { notes = it }, label = { Text("ملاحظات") }, modifier = Modifier.fillMaxWidth())
        err?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = StLateFg, fontSize = 12.5.sp, lineHeight = 18.sp)
        }
        done?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            androidx.compose.material3.Button(
                enabled = !busy && name.isNotBlank() && phone.isNotBlank(),
                onClick = { save() }
            ) { Text(if (busy) "بيحفظ…" else "حفظ الأوردر", color = androidx.compose.ui.graphics.Color.White) }
            TextButton(onClick = onBack) { Text("إلغاء", color = Text2) }
        }
        Spacer(Modifier.height(40.dp))
    }
}
