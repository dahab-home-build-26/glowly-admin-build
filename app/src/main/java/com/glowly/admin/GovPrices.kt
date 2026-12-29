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
import androidx.compose.foundation.lazy.items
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

/**
 * أسعار المحافظات: المصدر الوحيد هو glowly_settings.shipping_zones بشكل [{"gov":"...","price":null}].
 * null = «مش متحدد» — مفيش أي سعر متخمّن، والسايت بيرجع لقيمته القديمة.
 */
@Composable
fun GovPricesScreen(store: SessionStore, orders: List<OrderRow>, onBack: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf<String?>(null) }
    var exists by remember { mutableStateOf(true) }

    fun reload() {
        loading = true
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val acc = store.access ?: throw RuntimeException("مفيش جلسة")
                    Supabase.setting(acc, "shipping_zones")
                }
            }.onSuccess { raw ->
                exists = raw != null
                val arr = runCatching { JSONArray(raw ?: "[]") }.getOrDefault(JSONArray())
                rows = (0 until arr.length()).mapNotNull { i ->
                    when (val v = arr.opt(i)) {
                        is JSONObject -> v
                        is String -> JSONObject().put("gov", v).put("price", JSONObject.NULL)
                        else -> null
                    }
                }
                error = null
            }.onFailure { error = it.message }
            loading = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    // بذر القايمة الجاهزة (٦٣ محافظة) زي ما هي من ملف الـassets — الكتابة بجلسة المستخدم
    fun seedFromAsset() {
        note = null
        saving = "seed"
        scope.launch {
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    val raw = ctx.assets.open("shipping_zones.json").bufferedReader().use { it.readText() }
                    val acc = store.access ?: throw RuntimeException("مفيش جلسة")
                    Supabase.putSettingJson(acc, "shipping_zones", raw)
                }
            }
            saving = null
            res.onSuccess { saved ->
                val n = runCatching { JSONArray(saved).length() }.getOrDefault(0)
                note = "اتبذرت $n محافظة من الملف — بنقراها تاني للتأكيد"
                reload()
            }.onFailure { note = it.message }
        }
    }

    val perGov = remember(orders) {
        orders.groupingBy { o ->
            o.json.s("governorate").ifBlank { o.json.s("city") }.trim()
        }.eachCount()
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 110.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("رجوع", color = Text2, fontSize = 13.sp) }
                Spacer(Modifier.width(8.dp))
                Text("أسعار المحافظات", color = Text1, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "المصدر: glowly_settings → shipping_zones (نفس اللي السايت هيقرا منه). " +
                    "السعر الفاضي = «مش متحدد» ومش بيتحسب صفر.",
                color = Text3, fontSize = 12.sp, lineHeight = 18.sp
            )
            if (!exists) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "المفتاح لسه مش موجود في الداتا — أول حفظ هو اللي هيعمله.",
                    color = Text2, fontSize = 12.sp, lineHeight = 18.sp
                )
            }
            note?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = Accent, fontSize = 12.5.sp, lineHeight = 18.sp)
            }
            error?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = StLateFg, fontSize = 12.5.sp, lineHeight = 18.sp)
            }
            Spacer(Modifier.height(10.dp))
            TextButton(enabled = saving != "seed", onClick = { seedFromAsset() }) {
                Text(
                    when {
                        saving == "seed" -> "بيبذر…"
                        rows.isEmpty() -> "حمّلي القايمة الجاهزة (٦٣ محافظة)"
                        else -> "إعادة تعيين للقايمة الجاهزة (٦٣ محافظة)"
                    },
                    color = if (rows.isEmpty()) Accent else Text2, fontSize = 12.5.sp
                )
            }
            Spacer(Modifier.height(6.dp))
            if (loading) Text("بنقرا الأسعار…", color = Text2, fontSize = 13.sp)
            if (!loading && rows.isEmpty()) {
                Text(
                    "مفيش محافظات متسجلة لسه — الأسماء والأسعار هتتضاف أول ما توصل القايمة.",
                    color = Text2, fontSize = 13.sp, lineHeight = 20.sp
                )
            }
        }

        items(rows) { row ->
            val gov = row.s("gov")
            val priceRaw = if (row.has("price") && !row.isNull("price")) row.optDouble("price", 0.0).let {
                if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString()
            } else ""
            var price by remember(gov, priceRaw) { mutableStateOf(priceRaw) }
            val n = perGov[gov.trim()] ?: 0
            AppCard(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(gov, color = Text1, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            if (n > 0) "$n أوردر" else "مفيش أوردرات",
                            color = Text3, fontSize = 11.5.sp
                        )
                    }
                    OutlinedTextField(
                        value = price,
                        onValueChange = { price = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("السعر") }, singleLine = true,
                        modifier = Modifier.width(110.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    TextButton(
                        enabled = saving != gov,
                        onClick = {
                            saving = gov
                            note = null
                            scope.launch {
                                val next = rows.map { r ->
                                    if (r.s("gov") == gov) {
                                        JSONObject().apply {
                                            put("gov", gov)
                                            if (price.isBlank()) put("price", JSONObject.NULL)
                                            else put("price", price.toDoubleOrNull() ?: 0.0)
                                        }
                                    } else r
                                }
                                val payload = JSONArray().apply { next.forEach { put(it) } }.toString()
                                val res = runCatching {
                                    withContext(Dispatchers.IO) {
                                        val acc = store.access ?: throw RuntimeException("مفيش جلسة")
                                        Supabase.putSettingJson(acc, "shipping_zones", payload)
                                    }
                                }
                                saving = null
                                res.onSuccess { saved ->
                                    // تأكيد: بنقرا اللي السيرفر حفظه فعلًا
                                    val back = runCatching {
                                        withContext(Dispatchers.IO) {
                                            val acc = store.access ?: throw RuntimeException("مفيش جلسة")
                                            Supabase.setting(acc, "shipping_zones")
                                        }
                                    }.getOrNull()
                                    val okRow = runCatching {
                                        JSONArray(back ?: "[]").let { a ->
                                            (0 until a.length()).mapNotNull { a.optJSONObject(it) }
                                                .firstOrNull { it.s("gov") == gov }
                                        }
                                    }.getOrNull()
                                    val savedPrice = if (okRow != null && okRow.has("price") && !okRow.isNull("price"))
                                        okRow.optDouble("price", 0.0) else null
                                    note = if (price.isBlank()) {
                                        if (savedPrice == null) "اتحفظ: $gov = مش متحدد" else "السيرفر رجّع سعر قديم — جربي تاني"
                                    } else {
                                        if (savedPrice != null && savedPrice == price.toDoubleOrNull())
                                            "اتحفظ: $gov = ${price} ج.م" else "السيرفر مرجّعش السعر — جربي تاني"
                                    }
                                    exists = back != null
                                }.onFailure { note = it.message }
                            }
                        }
                    ) { Text(if (saving == gov) "بيحفظ…" else "حفظ", color = Accent, fontSize = 12.5.sp) }
                }
            }
        }
    }
}
