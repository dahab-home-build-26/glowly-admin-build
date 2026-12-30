package com.glowly.admin

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class Customer(
    val name: String,
    val phone: String,
    val orders: Int,
    val total: Double,
    val rest: Double,
    val lastOrder: String,
    val gifted: Boolean
)

internal fun buildCustomers(allOrders: List<OrderRow>): List<Customer> =
    allOrders.filter { !isCanceled(it) }.groupBy { it.phone.ifBlank { it.name } }.map { (_, list) ->
        val first = list.maxByOrNull { orderCreated(it)?.toInstant()?.toEpochMilli() ?: 0L } ?: list.first()
        Customer(
            name = first.name,
            phone = first.phone,
            orders = list.size,
            total = list.sumOf { it.total.toDoubleOrNull() ?: 0.0 },
            rest = list.sumOf { o ->
                val r = o.json.optDouble("rest", 0.0)
                if (r > 0) r else if (isPaid(o)) 0.0 else (o.total.toDoubleOrNull() ?: 0.0) - o.json.optDouble("upfront", 0.0)
            },
            lastOrder = ageText(first),
            gifted = list.any { isGift(it) }
        )
    }

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun CustomersScreen(
    store: SessionStore?,
    orders: List<OrderRow>,
    loading: Boolean,
    onOpen: (Customer) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var savedRows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var newOpen by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }

    // العميلات اللي اتضافوا من اللوحة نفسها (جدول glowly_customers)
    LaunchedEffect(reload) {
        val acc = store?.access
        if (acc.isNullOrBlank()) return@LaunchedEffect
        runCatching { withContext(Dispatchers.IO) { Supabase.customers(acc) } }
            .onSuccess { arr ->
                savedRows = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i) }
            }
    }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    var sort by remember { mutableStateOf("recent") }
    var sortOpen by remember { mutableStateOf(false) }

    val all = remember(orders, savedRows) {
        val derived = buildCustomers(orders)
        val known = derived.map { it.phone }.toSet()
        val extra = savedRows
            .filter { it.s("phone").isNotBlank() && it.s("phone") !in known }
            .map { row ->
                Customer(
                    name = row.s("name").ifBlank { "بدون اسم" },
                    phone = row.s("phone"),
                    orders = 0,
                    total = 0.0,
                    rest = 0.0,
                    lastOrder = "",
                    gifted = false
                )
            }
        derived + extra
    }
    val withRest = all.count { it.rest > 0.5 }

    val visible = all
        .filter { c ->
            (query.isBlank() || c.name.contains(query.trim(), true) || c.phone.contains(query.trim())) &&
                when (filter) {
                    "new" -> c.orders == 1
                    "repeat" -> c.orders >= 3
                    "rest" -> c.rest > 0.5
                    "gift" -> c.gifted
                    else -> true
                }
        }
        .let { list ->
            when (sort) {
                "top" -> list.sortedByDescending { it.total }
                "rest" -> list.sortedByDescending { it.rest }
                "name" -> list.sortedBy { it.name }
                else -> list
            }
        }

    if (newOpen) {
        NewCustomerSheet(store = store, onClose = { newOpen = false }, onSaved = { newOpen = false; reload++ })
        return
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp)) {
            item {
                Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("العملاء", color = Text1, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text("${all.size} عميلة · $withRest عليهم متبقي", color = Text2, fontSize = 13.sp)
                    }
                    Box {
                        CircleButton(Icons.Filled.Tune, onClick = { sortOpen = true })
                        DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                            listOf("recent" to "الأحدث طلبًا", "top" to "الأعلى شراءً", "rest" to "عليها متبقي", "name" to "بالاسم").forEach { (k, label) ->
                                DropdownMenuItem(
                                    text = { Text(label, color = if (sort == k) Accent else Text1) },
                                    onClick = { sort = k; sortOpen = false }
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
            item {
                Row(
                    Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp)).background(Surface)
                        .border(1.dp, Border, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Search, null, tint = Text3, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("دوري بالاسم أو رقم التليفون", color = Text3, fontSize = 14.sp)
                        BasicTextField(
                            value = query, onValueChange = { query = it }, singleLine = true,
                            textStyle = TextStyle(color = Text1, fontSize = 14.sp),
                            cursorBrush = SolidColor(Accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
            item {
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip("الكل ${all.size}", filter == "all") { filter = "all" }
                    FilterChip("جديدة ${all.count { it.orders == 1 }}", filter == "new") { filter = "new" }
                    FilterChip("بتطلب على طول ${all.count { it.orders >= 3 }}", filter == "repeat") { filter = "repeat" }
                    FilterChip("عليها متبقي $withRest", filter == "rest") { filter = "rest" }
                    FilterChip("طلبت هدية ${all.count { it.gifted }}", filter == "gift") { filter = "gift" }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }

            if (loading && all.isEmpty()) {
                items(5) { SkeletonBox(96.dp, Modifier.fillMaxWidth()); Spacer(Modifier.height(12.dp)) }
            } else if (visible.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(88.dp).clip(CircleShape).background(Surface2), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.PeopleOutline, null, tint = Text3, modifier = Modifier.size(40.dp))
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            if (all.isEmpty()) "لسه مفيش عملاء" else "مفيش نتائج",
                            color = Text1, fontSize = 17.sp, fontWeight = FontWeight.SemiBold
                        )
                        if (!all.isEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            SecondaryButton("إلغاء الفلاتر", onClick = { filter = "all"; query = "" }, height = 44.dp)
                        }
                    }
                }
            } else {
                items(visible) { c ->
                    CustomerCard(c, onOpen = { onOpen(c) })
                    Spacer(Modifier.height(12.dp))
                }
            }
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(Divider))
        Box(Modifier.fillMaxWidth().background(Bg).padding(start = 20.dp, top = 10.dp, bottom = 10.dp)) {
            Row(
                Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp)).background(Accent)
                    .clickable { newOpen = true }
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("عميلة جديدة", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** إضافة عميلة لجدول glowly_customers — نفس المكان اللي بتيجي منه العميلات. */
@Composable
internal fun NewCustomerSheet(store: SessionStore?, onClose: () -> Unit, onSaved: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var extra by remember { mutableStateOf("") }
    var gov by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onClose) { Text("رجوع", color = Text2, fontSize = 13.sp) }
            Spacer(Modifier.width(8.dp))
            Text("عميلة جديدة", color = Text1, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(10.dp))
        androidx.compose.material3.OutlinedTextField(name, { name = it }, label = { Text("الاسم") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        androidx.compose.material3.OutlinedTextField(phone, { phone = it.filter { c -> c.isDigit() || c == '+' } },
            label = { Text("التليفون") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        androidx.compose.material3.OutlinedTextField(extra, { extra = it }, label = { Text("رقم احتياطي") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        androidx.compose.material3.OutlinedTextField(gov, { gov = it }, label = { Text("المحافظة") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        androidx.compose.material3.OutlinedTextField(address, { address = it }, label = { Text("العنوان") },
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        androidx.compose.material3.OutlinedTextField(note, { note = it }, label = { Text("ملاحظة") },
            modifier = Modifier.fillMaxWidth())
        err?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = StLateFg, fontSize = 12.5.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            androidx.compose.material3.Button(
                enabled = !busy && name.isNotBlank() && phone.isNotBlank(),
                onClick = {
                    val acc = store?.access
                    if (acc.isNullOrBlank()) {
                        err = "مفيش جلسة — سجّلي دخول تاني"
                    } else {
                        busy = true
                        err = null
                        scope.launch {
                            val res = runCatching {
                                withContext(Dispatchers.IO) {
                                    val body = org.json.JSONObject().apply {
                                        put("name", name.trim())
                                        put("phone", phone.trim())
                                        put("extra_phones", org.json.JSONArray(listOf(extra.trim()).filter { it.isNotBlank() }))
                                        put("governorate", gov.trim())
                                        put("address", address.trim())
                                        put("note", note.trim())
                                        put("created_at", nowIso())
                                        put("updated_at", nowIso())
                                    }
                                    Supabase.insertCustomer(acc, body)
                                }
                            }
                            busy = false
                            res.onSuccess {
                                Toast.makeText(ctx, "اتضافت العميلة", Toast.LENGTH_SHORT).show()
                                onSaved()
                            }.onFailure { e -> err = e.message }
                        }
                    }
                }
            ) { Text(if (busy) "بيحفظ…" else "حفظ", color = Color.White) }
            TextButton(onClick = onClose) { Text("إلغاء", color = Text2) }
        }
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun CustomerCard(c: Customer, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    AppCard(Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(AccentSoft), contentAlignment = Alignment.Center) {
                Text(
                    c.name.trim().take(1),
                    color = Accent, fontSize = 18.sp, fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(c.name, color = Text1, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    c.phone, color = Text2, fontSize = 13.sp,
                    style = TextStyle(textDirection = TextDirection.Ltr)
                )
                Spacer(Modifier.height(6.dp))
                Text("${c.orders} طلبات · آخر طلب ${c.lastOrder}", color = Text2, fontSize = 13.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(money(c.total), color = Text1, fontSize = 16.sp, fontWeight = FontWeight.Bold, style = tnum)
                Spacer(Modifier.height(4.dp))
                if (c.rest > 0.5) StatusPill("متبقي ${money(c.rest)}", StLateFg, StLateBg, height = 24.dp)
                else if (c.orders >= 3) StatusPill("عميلة متكررة", Accent, AccentSoft, height = 24.dp)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(AccentSoft)
                            .clickable {
                                runCatching {
                                    ctx.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse(waLink(c.phone, waMessage("confirm", c.name, "", 0.0, "", "", ctx)))
                                        )
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.ChatBubbleOutline, null, tint = Accent, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Outlined.ChevronLeft, null, tint = Text3, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}
