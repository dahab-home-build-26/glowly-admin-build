package com.glowly.admin

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** بند في الأوردر الجديد: التكلفة بتتحفظ جوه البند نفسه (الجدول مفيهوش عمود تكلفة للبند). */
private data class DraftItem(val pid: String, val name: String, val qty: Int, val price: Double, val cost: Double?)

private val SOURCES = listOf(
    "whatsapp" to "واتساب",
    "tiktok" to "تيك توك",
    "messenger" to "ماسنجر",
    "instagram" to "إنستجرام"
)

private fun parsePhones(raw: String): List<String> =
    raw.split(',', '،', ';', '\n', ' ').map { it.trim() }.filter { it.isNotBlank() }

private fun newRef(): String =
    "GLW-" + (System.currentTimeMillis() % 1000000L).toString().padStart(6, '0')

/** أوردر جديد: بيكتب في نفس جدول المتجر، وبيقرا الصف اللي رجع قبل ما يظهر في القايمة. */
@Composable
fun NewOrderScreen(
    store: SessionStore,
    products: List<ProductRow>,
    costs: Map<String, Double>,
    onCreated: () -> Unit,
    onBack: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var extraPhones by remember { mutableStateOf("") }
    var gov by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("whatsapp") }
    var notes by remember { mutableStateOf("") }
    var internalNote by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<DraftItem>>(emptyList()) }
    var pickProduct by remember { mutableStateOf<ProductRow?>(null) }
    var qty by remember { mutableStateOf("1") }
    var price by remember { mutableStateOf("") }
    var itemCost by remember { mutableStateOf("") }
    var shipping by remember { mutableStateOf("") }
    var deposit by remember { mutableStateOf("") }
    var payFull by remember { mutableStateOf(true) }
    var eyeUri by remember { mutableStateOf<Uri?>(null) }
    var proofUri by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf<String?>(null) }
    var prodOpen by remember { mutableStateOf(false) }
    var govOpen by remember { mutableStateOf(false) }
    var srcOpen by remember { mutableStateOf(false) }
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

    val pickEye = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u != null) eyeUri = u
    }
    val pickProof = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u != null) proofUri = u
    }

    val itemsTotal = items.sumOf { it.price * it.qty }
    val shipVal = shipping.toDoubleOrNull() ?: 0.0
    val total = itemsTotal + shipVal
    val paid = if (payFull) total else (deposit.toDoubleOrNull() ?: 0.0)
    // الملاحظة الداخلية بتتشال لو نفس المعلومة مكتوبة في ملاحظات العميلة
    val internalKept = internalNote.trim().let { t ->
        if (t.isBlank()) "" else if (notes.contains(t, ignoreCase = true)) "" else t
    }
    val internalDropped = internalNote.isNotBlank() && internalKept.isBlank()

    fun addItem() {
        val p = pickProduct ?: return
        val q = qty.toIntOrNull() ?: 1
        val pr = price.toDoubleOrNull() ?: p.price
        items = items + DraftItem(p.id, p.name, q, pr, itemCost.toDoubleOrNull())
        pickProduct = null
        qty = "1"
        price = ""
        itemCost = ""
    }

    fun save() {
        busy = true
        err = null
        done = null
        scope.launch {
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    val acc = store.access ?: throw RuntimeException("مفيش جلسة — سجّلي دخول تاني")
                    val arr = JSONArray()
                    items.forEach { d ->
                        arr.put(JSONObject().apply {
                            put("id", d.pid)
                            put("name", d.name)
                            put("qty", d.qty)
                            put("price", d.price)
                            d.cost?.let { c -> put("cost", c) }
                        })
                    }
                    val known = items.mapNotNull { d -> d.cost?.let { it * d.qty } }
                    val productCost = if (known.isEmpty()) null else known.sum()
                    val ref = newRef()
                    val body = JSONObject().apply {
                        put("ref", ref)
                        put("name", name.trim())
                        put("phone", phone.trim())
                        put("extra_phones", JSONArray(parsePhones(extraPhones)))
                        put("governorate", gov)
                        put("shipping_zone", gov)
                        put("address", address.trim())
                        put("items_json", arr.toString())
                        put("total", total)
                        put("ship_cost", if (shipping.isBlank()) JSONObject.NULL else shipVal)
                        put("pay_mode", if (payFull) "full" else "deposit")
                        put("deposit_amount", if (payFull) JSONObject.NULL else (deposit.toDoubleOrNull() ?: 0.0))
                        put("paid_amount", paid)
                        put("upfront", paid)
                        put("rest", total - paid)
                        put("source_channel", source)
                        put("status", "new")
                        put("notes", notes.trim())
                        if (internalKept.isNotBlank()) put("note_internal", internalKept)
                        put("order_date", java.time.LocalDate.now().toString())
                        put("created_at", nowIso())
                        put("updated_at", nowIso())
                        productCost?.let { put("product_cost", it) }
                    }
                    val row = Supabase.insertOrder(acc, body)
                    val id = row.s("id")
                    // الصور بعد ما الأوردر اتسجل: بنرفع وبنأكد إن العمود اتحفظ فعلًا
                    var warn = ""
                    listOf("eye" to eyeUri, "proof" to proofUri).forEach { pair ->
                        val uri = pair.second ?: return@forEach
                        runCatching {
                            val bytes = OrderPhotos.compress(ctx, uri)
                            val path = OrderPhotos.path(id, pair.first)
                            Supabase.uploadObject(acc, OrderPhotos.BUCKET, path, bytes, "image/jpeg")
                            val col = if (pair.first == "eye") "eye_photo_url" else "review_screenshot_url"
                            Supabase.patchOrder(acc, id, JSONObject().put(col, path))
                        }.onFailure { e -> warn = e.message ?: "رفع الصورة فشل" }
                    }
                    row to warn
                }
            }
            busy = false
            res.onSuccess { out ->
                val row = out.first
                val warn = out.second
                done = "اتسجل أوردر " + row.s("ref") +
                    if (warn.isBlank()) "" else " — بس الصورة مش اترفعت: $warn"
                items = emptyList()
                name = ""
                phone = ""
                extraPhones = ""
                address = ""
                notes = ""
                internalNote = ""
                deposit = ""
                eyeUri = null
                proofUri = null
                Toast.makeText(ctx, "الأوردر اتسجل", Toast.LENGTH_SHORT).show()
                onCreated()
            }.onFailure { e -> err = e.message }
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
        OutlinedTextField(extraPhones, { extraPhones = it },
            label = { Text("أرقام احتياطية (بفاصلة أو سطر جديد)") },
            modifier = Modifier.fillMaxWidth(), minLines = 1, maxLines = 3)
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

        Spacer(Modifier.height(16.dp))
        Text("المنتجات", color = Text1, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Column {
            OutlinedTextField(
                pickProduct?.name ?: "", { }, label = { Text("المنتج من الكتالوج") }, readOnly = true, singleLine = true,
                modifier = Modifier.fillMaxWidth().clickable { prodOpen = true }
            )
            DropdownMenu(expanded = prodOpen, onDismissRequest = { prodOpen = false }) {
                products.forEach { p ->
                    DropdownMenuItem(text = { Text(p.name, color = Text1) }, onClick = {
                        pickProduct = p
                        if (p.price > 0) price = p.price.toInt().toString()
                        itemCost = costs[p.id]?.toInt()?.toString() ?: ""
                        prodOpen = false
                    })
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            OutlinedTextField(qty, { qty = it.filter { c -> c.isDigit() } }, label = { Text("العدد") },
                singleLine = true, modifier = Modifier.width(80.dp))
            Spacer(Modifier.width(6.dp))
            OutlinedTextField(price, { price = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("سعر البيع") }, singleLine = true, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(6.dp))
            OutlinedTextField(itemCost, { itemCost = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("التكلفة") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(6.dp))
        TextButton(onClick = { addItem() }, enabled = pickProduct != null) { Text("ضيف للطلب", color = Accent) }
        items.forEachIndexed { idx, d ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "• ${d.name} × ${d.qty} — ${d.price.toInt()} ج.م" +
                        (d.cost?.let { " (تكلفة ${it.toInt()})" } ?: ""),
                    color = Text1, fontSize = 13.sp, modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { items = items.filterIndexed { i, _ -> i != idx } }) {
                    Text("شيل", color = StLateFg, fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            OutlinedTextField(shipping, { shipping = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("الشحن") }, singleLine = true, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(6.dp))
            OutlinedTextField(deposit, { deposit = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("الديبوزت") }, singleLine = true, modifier = Modifier.weight(1f),
                enabled = !payFull)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = payFull, onCheckedChange = { payFull = it })
            Spacer(Modifier.width(8.dp))
            Text(if (payFull) "دفع كامل" else "ديبوزت والباقي عند الاستلام", color = Text2, fontSize = 13.sp)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "المنتجات ${itemsTotal.toInt()} + شحن ${shipVal.toInt()} = ${total.toInt()} ج.م" +
                if (payFull) "" else " — مدفوع ${paid.toInt()}، الباقي ${(total - paid).toInt()}",
            color = Text1, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
        )

        Spacer(Modifier.height(14.dp))
        Column {
            OutlinedTextField(SOURCES.firstOrNull { it.first == source }?.second ?: source, { },
                label = { Text("المصدر") }, readOnly = true, singleLine = true,
                modifier = Modifier.fillMaxWidth().clickable { srcOpen = true })
            DropdownMenu(expanded = srcOpen, onDismissRequest = { srcOpen = false }) {
                SOURCES.forEach { (token, label) ->
                    DropdownMenuItem(text = { Text(label, color = Text1) }, onClick = {
                        source = token
                        srcOpen = false
                    })
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(notes, { notes = it }, label = { Text("ملاحظات") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(internalNote, { internalNote = it }, label = { Text("ملاحظات داخلية (مش بتظهر للعميلة)") },
            modifier = Modifier.fillMaxWidth())
        if (internalDropped) {
            Spacer(Modifier.height(4.dp))
            Text("الملاحظة الداخلية مكررة في ملاحظات العميلة — مش هتتخزن", color = Text2, fontSize = 11.5.sp)
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(onClick = { pickEye.launch("image/*") }) {
                Text(if (eyeUri == null) "رفع صورة العيون" else "صورة العيون اتاختارت ✓", color = Accent, fontSize = 13.sp)
            }
            TextButton(onClick = { pickProof.launch("image/*") }) {
                Text(if (proofUri == null) "رفع صورة التحويل" else "صورة التحويل اتاختارت ✓", color = Accent, fontSize = 13.sp)
            }
        }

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
            Button(
                enabled = !busy && name.isNotBlank() && phone.isNotBlank(),
                onClick = { save() }
            ) { Text(if (busy) "بيحفظ…" else "حفظ الأوردر", color = Color.White) }
            TextButton(onClick = onBack) { Text("إلغاء", color = Text2) }
        }
        Spacer(Modifier.height(40.dp))
    }
}
