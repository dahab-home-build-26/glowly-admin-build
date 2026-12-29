package com.glowly.admin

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private fun couponKindAr(kind: String): String = if (kind == "percent") "نسبة" else "مبلغ"

private fun couponValueText(c: JSONObject): String {
    val v = c.optDouble("value", 0.0)
    return if (c.s("kind") == "percent") "${num(v)}%" else "${money(v)} ج.م"
}

private fun couponState(c: JSONObject): Triple<String, Color, Color> {
    val active = c.optBoolean("active", true)
    val exp = c.s("expires_at").take(10)
    val expired = exp.isNotBlank() && runCatching { java.time.LocalDate.parse(exp) }
        .getOrNull()?.isBefore(java.time.LocalDate.now()) == true
    return when {
        !active -> Triple("متوقف", Text2, Surface2)
        expired -> Triple("منتهي", StLateFg, StLateBg)
        else -> Triple("نشط", StDoneFg, StDoneBg)
    }
}

@Composable
fun CouponsScreen(store: SessionStore?, onBack: () -> Unit, initial: List<JSONObject>? = null) {
    androidx.activity.compose.BackHandler { onBack() }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf(initial ?: emptyList()) }
    var loading by remember { mutableStateOf(initial == null) }
    var error by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var listError by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    suspend fun load() {
        loading = true
        error = null
        try {
            val arr = withContext(Dispatchers.IO) {
                val acc = store?.access ?: throw RuntimeException("مفيش جلسة")
                Supabase.coupons(acc)
            }
            list = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
        } catch (e: Exception) {
            error = e.message
        }
        loading = false
    }

    LaunchedEffect(Unit) { if (initial == null) load() }

    Column(Modifier.fillMaxSize().background(Bg)) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 100.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircleButton(Icons.Filled.ArrowBack, onClick = onBack, size = 48.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("الكوبونات والعروض", color = Text1, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("${list.count { couponState(it).first == "نشط" }} كود نشط · ${list.size} إجمالي", color = Text2, fontSize = 13.sp)
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
            if (listError != null) {
                item {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StLateBg)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            listError!!, color = StLateFg, fontSize = 12.5.sp, lineHeight = 18.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "تمام", color = StLateFg, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { listError = null }
                        )
                    }
                }
                item { Spacer(Modifier.height(10.dp)) }
            }
            when {
                loading -> item { Text("بنجيب الأكواد…", color = Text2, fontSize = 13.sp) }
                error != null -> item { Text("مش قادرين نجيب الأكواد: $error", color = StLateFg, fontSize = 13.sp) }
                list.isEmpty() -> item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("لسه مفيش أكواد خصم", color = Text1, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text("زودي أول كود من الزر تحت", color = Text2, fontSize = 13.sp)
                    }
                }
                else -> items(list) { c ->
                    val (stateText, fg, bg) = couponState(c)
                    AppCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.s("code"), color = Text1, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "${couponKindAr(c.s("kind"))} · ${couponValueText(c)}" +
                                        if (c.s("min_order").isNotBlank()) " · أقل أوردر ${money(c.optDouble("min_order", 0.0))}" else "",
                                    color = Text2, fontSize = 12.5.sp
                                )
                                Text(
                                    "استخدم ${c.optInt("used_count", 0)}" +
                                        if (c.s("max_uses").isNotBlank()) " من ${c.optInt("max_uses", 0)}" else "",
                                    color = Text3, fontSize = 11.5.sp
                                )
                            }
                            StatusPill(stateText, fg, bg, height = 24.dp)
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = c.optBoolean("active", true),
                                enabled = busyId != c.s("id"),
                                onCheckedChange = { want ->
                                    val id = c.s("id")
                                    busyId = id
                                    scope.launch {
                                        try {
                                            withContext(Dispatchers.IO) {
                                                val acc = store?.access ?: throw RuntimeException("مفيش جلسة")
                                                Supabase.patchCoupon(acc, id, JSONObject().put("active", want))
                                            }
                                            list = list.map {
                                                if (it.s("id") == id) JSONObject(it.toString()).put("active", want) else it
                                            }
                                        } catch (e: Exception) {
                                            listError = e.message ?: "فشل تحديث الكود"
                                        } finally {
                                            busyId = null
                                        }
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White, checkedTrackColor = Accent,
                                    uncheckedThumbColor = Color.White, uncheckedTrackColor = Border
                                )
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(Bg).padding(16.dp)) {
            PrimaryButton("كود جديد", onClick = { adding = true }, modifier = Modifier.fillMaxWidth())
        }
    }

    if (adding) {
        CouponForm(
            saving = saving,
            errorText = saveError,
            onDismiss = { if (!saving) { adding = false; saveError = null } },
            onSave = { body ->
                if (saving) return@CouponForm
                saving = true
                saveError = null
                scope.launch {
                    try {
                        val created = withContext(Dispatchers.IO) {
                            val acc = store?.access ?: throw RuntimeException("مفيش جلسة مسجّلة — سجّلي الدخول الأول")
                            Supabase.insertCoupon(acc, body)
                        }
                        // مش بنضيف للقايمة غير لما السيرفر يرجع الصف فعلًا
                        list = listOf(created) + list
                        adding = false
                        listError = null
                    } catch (e: Exception) {
                        saveError = e.message ?: "فشل الحفظ — من غير تفاصيل من السيرفر"
                    } finally {
                        saving = false
                    }
                }
            }
        )
    }
}

@Composable
private fun CouponForm(
    saving: Boolean = false,
    errorText: String? = null,
    onDismiss: () -> Unit,
    onSave: (JSONObject) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("percent") }
    var value by remember { mutableStateOf("") }
    var minOrder by remember { mutableStateOf("") }
    var maxUses by remember { mutableStateOf("") }
    var expires by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Surface).padding(18.dp)
        ) {
            Text("كود خصم جديد", color = Text1, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            PromoField("الكود (حروف كبيرة)", code) { code = it.uppercase() }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip("نسبة %", kind == "percent") { kind = "percent" }
                FilterChip("مبلغ ثابت", kind == "fixed") { kind = "fixed" }
            }
            Spacer(Modifier.height(10.dp))
            PromoField("القيمة", value, KeyboardType.Decimal) { v -> value = v.filter { it.isDigit() || it == '.' } }
            Spacer(Modifier.height(10.dp))
            PromoField("أقل قيمة أوردر (اختياري)", minOrder, KeyboardType.Decimal) { v -> minOrder = v.filter { it.isDigit() || it == '.' } }
            Spacer(Modifier.height(10.dp))
            PromoField("أقصى عدد استخدامات (اختياري)", maxUses, KeyboardType.Number) { v -> maxUses = v.filter { it.isDigit() } }
            Spacer(Modifier.height(10.dp))
            PromoField("ينتهي في (2027-01-31)", expires) { expires = it.take(10) }
            if (err != null) {
                Spacer(Modifier.height(8.dp))
                Text(err!!, color = StLateFg, fontSize = 12.5.sp)
            }
            if (errorText != null) {
                Spacer(Modifier.height(8.dp))
                Text(errorText, color = StLateFg, fontSize = 12.sp, lineHeight = 18.sp)
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(if (saving) "بيحفظ…" else "حفظ", enabled = !saving, onClick = {
                    val v = value.toDoubleOrNull()
                    if (code.isBlank()) { err = "الكود مطلوب"; return@PrimaryButton }
                    if (v == null || v <= 0) { err = "اكتبي قيمة أكبر من صفر"; return@PrimaryButton }
                    if (kind == "percent" && v > 100) { err = "النسبة لازم تكون 100 أو أقل"; return@PrimaryButton }
                    val body = JSONObject()
                    body.put("code", code.trim().uppercase())
                    body.put("kind", kind)
                    body.put("value", v)
                    body.put("min_order", minOrder.toDoubleOrNull() ?: JSONObject.NULL)
                    body.put("max_uses", maxUses.toIntOrNull() ?: JSONObject.NULL)
                    body.put("expires_at", if (expires.isBlank()) JSONObject.NULL else expires.trim())
                    body.put("active", true)
                    onSave(body)
                }, modifier = Modifier.weight(1f))
                SecondaryButton("إلغاء", onClick = onDismiss, height = 48.dp, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PromoField(
    label: String, value: String,
    keyboard: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, color = Text2, fontSize = 12.sp)
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp))
                .background(Surface).border(1.dp, Border, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = true,
                textStyle = TextStyle(color = Text1, fontSize = 14.sp),
                cursorBrush = SolidColor(Accent),
                keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// ==================== التقييمات ====================

@Composable
fun ReviewsScreen(store: SessionStore?, onBack: () -> Unit, initial: List<JSONObject>? = null) {
    androidx.activity.compose.BackHandler { onBack() }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf(initial ?: emptyList()) }
    var loading by remember { mutableStateOf(initial == null) }
    var filter by remember { mutableStateOf("pending") }
    var busyId by remember { mutableStateOf<String?>(null) }
    var listError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (initial != null) return@LaunchedEffect
        try {
            val arr = withContext(Dispatchers.IO) {
                val acc = store?.access ?: throw RuntimeException("مفيش جلسة")
                Supabase.reviews(acc)
            }
            list = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
        } catch (_: Exception) {
        }
        loading = false
    }

    val shown = list.filter { if (filter == "pending") !it.optBoolean("approved", false) else it.optBoolean("approved", false) }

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
                        Text("التقييمات", color = Text1, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "${list.count { !it.optBoolean("approved", false) }} مستنية موافقة · " +
                                "${list.count { it.optBoolean("approved", false) }} معتمدة",
                            color = Text2, fontSize = 13.sp
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip("مستنية موافقة", filter == "pending") { filter = "pending" }
                    FilterChip("معتمدة", filter == "approved") { filter = "approved" }
                }
            }
            if (listError != null) {
                item {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StLateBg)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            listError!!, color = StLateFg, fontSize = 12.5.sp, lineHeight = 18.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "تمام", color = StLateFg, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { listError = null }
                        )
                    }
                }
                item { Spacer(Modifier.height(10.dp)) }
            }
            item { Spacer(Modifier.height(12.dp)) }
            if (loading) {
                item { Text("بنجيب التقييمات…", color = Text2, fontSize = 13.sp) }
            } else if (shown.isEmpty()) {
                item {
                    Text(
                        if (filter == "pending") "مفيش تقييمات مستنية موافقة" else "مفيش تقييمات معتمدة لسه",
                        color = Text2, fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                items(shown) { r ->
                    val id = r.s("id")
                    AppCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "★".repeat(r.optInt("rating", 0)) + "☆".repeat(5 - r.optInt("rating", 0)),
                                color = Accent, fontSize = 14.sp
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                runCatching {
                                    arDate(java.time.LocalDate.parse(r.s("created_at").take(10)))
                                }.getOrDefault(r.s("created_at").take(10)),
                                color = Text3, fontSize = 11.sp
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(r.s("customer_name").ifBlank { "عميلة" }, color = Text1, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        if (r.s("body").isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(r.s("body"), color = Text2, fontSize = 13.sp, lineHeight = 20.sp)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val approved = r.optBoolean("approved", false)
                            StatusPill(if (approved) "معتمد" else "مستني", if (approved) StDoneFg else Text2, if (approved) StDoneBg else Surface2, height = 24.dp)
                            Spacer(Modifier.weight(1f))
                            SecondaryButton(
                                if (approved) "إلغاء الاعتماد" else "اعتماد",
                                onClick = {
                                    if (busyId == id) return@SecondaryButton
                                    busyId = id
                                    scope.launch {
                                        try {
                                            withContext(Dispatchers.IO) {
                                                val acc = store?.access ?: throw RuntimeException("مفيش جلسة")
                                                Supabase.patchReview(acc, id, JSONObject().put("approved", !approved))
                                            }
                                            list = list.map {
                                                if (it.s("id") == id) JSONObject(it.toString()).put("approved", !approved) else it
                                            }
                                        } catch (e: Exception) {
                                            listError = e.message ?: "فشل تحديث التقييم"
                                        } finally {
                                            busyId = null
                                        }
                                    }
                                },
                                height = 40.dp
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}
