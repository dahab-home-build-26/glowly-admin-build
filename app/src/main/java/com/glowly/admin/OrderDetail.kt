package com.glowly.admin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Quickreply
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private data class LineItem(val name: String, val sub: String, val qty: Int, val price: Double, val photo: String)

private fun parseItems(o: OrderRow): List<LineItem> {
    val raw = o.json.s("items_json").ifBlank { o.json.s("items") }
    if (raw.isBlank()) return emptyList()
    return runCatching {
        if (!raw.trimStart().startsWith("[")) return emptyList()
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val it = arr.optJSONObject(i) ?: return@mapNotNull null
            LineItem(
                name = it.s("name").ifBlank { it.s("title") },
                sub = it.s("variant").ifBlank { it.s("color") },
                qty = it.optInt("qty", it.optInt("quantity", 1)),
                price = it.optDouble("price", 0.0),
                photo = it.s("photo").ifBlank { it.s("photo_src") }
            )
        }
    }.getOrDefault(emptyList())
}

private val STEPS = listOf("وصل", "اتأكد", "اتجهز", "اتشحن", "اتسلم")

private fun stepIndex(status: String): Int = when (status.lowercase()) {
    "new" -> 1
    "confirmed" -> 2
    "packed", "transfer" -> 3
    "shipped", "out_for_delivery" -> 4
    "delivered" -> 5
    else -> 1
}

private fun bottomAction(status: String): Pair<String, String>? = when (status.lowercase()) {
    "new" -> "تأكيد الطلب" to "confirmed"
    "confirmed" -> "بدأت التجهيز" to "packed"
    "packed", "transfer" -> "تم الشحن" to "shipped"
    "shipped", "out_for_delivery" -> "تم التسليم" to "delivered"
    else -> null
}

private fun copyText(ctx: Context, text: String, label: String) {
    runCatching {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(ctx, "اتنسخ", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun OrderDetailScreen(
    order: OrderRow,
    store: SessionStore? = null,
    costs: Map<String, Double> = emptyMap(),
    testDialog: String? = null,
    onBack: () -> Unit,
    onChanged: (String) -> Unit = {}
) {
    androidx.activity.compose.BackHandler { onBack() }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var showReplies by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    var status by remember(order.id) { mutableStateOf(order.status) }
    val o = order.copy(status = status)

    val created = orderRealDate(o)
    val dateRaw = orderRealRaw(o)
    val dateText = created?.let {
        val z = it.atZoneSameInstant(java.time.ZoneId.systemDefault())
        if (dateRaw.contains("T")) {
            val f = java.time.format.DateTimeFormatter.ofPattern(
                "EEEE d MMMM yyyy · h:mm a", java.util.Locale.forLanguageTag("ar-EG-u-nu-latn")
            )
            z.format(f)
        } else arDayDate(z.toLocalDate(), true)
    } ?: ""

    val address = o.json.s("address")
    val notes = o.json.s("note").ifBlank {
        o.json.s("notes").ifBlank { o.json.s("note_internal") }
    }
    var courier by remember(order.id) {
        mutableStateOf(o.json.s("courier").ifBlank { o.json.s("shipping_company") })
    }
    var tracking by remember(order.id) {
        mutableStateOf(o.json.s("tracking").ifBlank { o.json.s("waybill") })
    }
    val shipCost = o.json.optDouble("ship_cost", 0.0)
    val total = o.total.toDoubleOrNull() ?: 0.0
    val upfront = orderPaid(o)
    val rest = runCatching {
        if (o.json.has("rest") && !o.json.isNull("rest")) o.json.optDouble("rest", 0.0)
        else if (isPaid(o)) 0.0 else total - upfront
    }.getOrDefault(if (isPaid(o)) 0.0 else total - upfront)
    val items = remember(o.id) { parseItems(o) }
    // حقول جديدة — قراءة آمنة: لو العمود مش موجود الشاشة بتكمل عادي
    val customerPhoto = runCatching {
        val arr = o.json.optJSONArray("customer_photo_urls")
        val first = if (arr != null && arr.length() > 0) arr.optString(0, "") else ""
        first.ifBlank { o.json.s("eye_photo_url") }
            .ifBlank { o.json.s("customer_photo") }
    }.getOrDefault("")
    val eyePhoto = runCatching { o.json.s("eye_photo_url") }.getOrDefault("")
    val extraPhones = runCatching {
        val a = o.json.optJSONArray("extra_phones")
        if (a == null) emptyList() else (0 until a.length()).mapNotNull { i ->
            a.optString(i, "").takeIf { it.isNotBlank() }
        }
    }.getOrDefault(emptyList())
    val engravingName = runCatching { o.json.s("engraving_name") }.getOrDefault("")
    val customNote = runCatching { o.json.s("custom_note") }.getOrDefault("")
    val productType = runCatching {
        val direct = o.json.s("product_type")
        if (direct.isNotBlank()) direct
        else items.firstOrNull { it.sub.isNotBlank() }?.sub ?: ""
    }.getOrDefault("")
    val bookingDate = runCatching {
        val raw = o.json.s("booking_date").ifBlank { o.json.s("created_at") }
        val day = runCatching { java.time.LocalDate.parse(raw.take(10)) }.getOrNull()
        day?.format(
            java.time.format.DateTimeFormatter.ofPattern(
                "d MMMM yyyy", java.util.Locale.forLanguageTag("ar-EG-u-nu-latn")
            )
        ) ?: raw.take(10)
    }.getOrDefault("")
    val custom = runCatching {
        o.json.optJSONObject("customization")
            ?: o.json.s("customization").takeIf { it.isNotBlank() }?.let { JSONObject(it) }
    }.getOrNull()
    val manualProfit = runCatching {
        if (o.json.has("manual_profit") && !o.json.isNull("manual_profit")) o.json.optDouble("manual_profit") else null
    }.getOrNull()
    val transferPhoto = runCatching {
        fun abs(u: String): String =
            if (u.isBlank() || u.startsWith("http")) u else "https://glowly-store.pages.dev/" + u.trimStart('/')
        val direct = o.json.s("review_screenshot_url")
        if (direct.isNotBlank()) abs(direct) else {
            val f = o.json.optJSONArray("files")
            val list = if (f == null) emptyList() else (0 until f.length()).mapNotNull { i ->
                val v = f.opt(i)
                when (v) {
                    is String -> v
                    is JSONObject -> v.s("url").ifBlank { v.s("path") }
                    else -> ""
                }
            }
            abs(list.firstOrNull { it.isNotBlank() } ?: "")
        }
    }.getOrDefault("")
    var customerPhotoUrl by remember(order.id) { mutableStateOf("") }
    var eyePhotoUrl by remember(order.id) { mutableStateOf("") }
    var transferUrl by remember(order.id) { mutableStateOf("") }
    var designUrl by remember(order.id) { mutableStateOf("") }
    var designBusy by remember { mutableStateOf(false) }
    var designErr by remember { mutableStateOf("") }
    var editLog by remember(order.id) { mutableStateOf<List<Triple<String, String, String>>>(emptyList()) }

    LaunchedEffect(order.id) {
        val acc = store?.access
        if (!acc.isNullOrBlank()) {
            runCatching { withContext(Dispatchers.IO) { Supabase.orderEdits(acc, order.id) } }
                .onSuccess { arr ->
                    editLog = (0 until arr.length()).mapNotNull { i ->
                        val e = arr.optJSONObject(i) ?: return@mapNotNull null
                        Triple(e.s("field"), e.s("old_value"), e.s("new_value"))
                    }
                }
        }
    }
    LaunchedEffect(order.id, store?.access) {
        val acc = store?.access
        suspend fun sign(path: String): String {
            if (path.isBlank() || acc.isNullOrBlank()) return ""
            return withContext(Dispatchers.IO) {
                // الأساسي: bucket صور الأوردر. القديم بس لو المسار جاي منه فعلًا.
                val fresh = runCatching { Supabase.signedUrl(acc, path, OrderPhotos.BUCKET) }.getOrNull()
                if (!fresh.isNullOrBlank()) return@withContext fresh
                val legacy = runCatching { Supabase.signedUrl(acc, path, "glowly-customer-photos") }.getOrNull()
                legacy.orEmpty()
            }
        }
        suspend fun resolve(raw: String): String {
            val u = raw.trim()
            if (u.isBlank()) return ""
            val marker = "/glowly-customer-photos/"
            val i = u.indexOf(marker)
            val path = when {
                i >= 0 -> u.substring(i + marker.length)
                u.startsWith("http") -> return u   // رابط عام جاهز — يتعرض زي ما هو
                else -> u.trimStart('/').removePrefix("glowly-customer-photos/")
            }
            return sign(path)
        }
        fun publicUrl(path: String): String =
            if (path.isBlank()) "" else "${Supabase.URL}/storage/v1/object/public/${OrderPhotos.BUCKET}/" + path.trimStart('/')
        val transferRaw = transferPhoto
        val eyeRaw = eyePhoto
        customerPhotoUrl = resolve(customerPhoto).ifBlank { publicUrl(customerPhoto) }
        // خانة العين بتاخد eye_photo_url بس — مفيش اسكرين شات واتساب مكانها
        eyePhotoUrl = resolve(eyeRaw).ifBlank { publicUrl(eyeRaw) }
        transferUrl = resolve(transferRaw).ifBlank { publicUrl(transferRaw) }
        designUrl = resolve(o.json.s("design_url")).ifBlank { publicUrl(o.json.s("design_url")) }
    }
    var expFrom by remember(order.id) { mutableStateOf(o.json.s("expected_from").take(10)) }
    var expTo by remember(order.id) { mutableStateOf(o.json.s("expected_to").take(10)) }
    fun fmtDay(raw: String): String {
        if (raw.isBlank()) return ""
        val d = runCatching { java.time.LocalDate.parse(raw.take(10)) }.getOrNull() ?: return raw.take(10)
        return arDayDate(d)
    }
    val expFromText = fmtDay(expFrom)
    val expToText = fmtDay(expTo)
    var expOpen by remember { mutableStateOf(false) }
    var expSaving by remember { mutableStateOf(false) }
    var photoOpen by remember { mutableStateOf(false) }
    var transferOpen by remember { mutableStateOf(false) }
    var proofBusy by remember { mutableStateOf(false) }
    var eyeBusy by remember { mutableStateOf(false) }
    var proofErr by remember { mutableStateOf("") }
    var eyeErr by remember { mutableStateOf("") }

    fun uploadPhoto(kind: String, uri: Uri) {
        val acc = store?.access
        if (acc.isNullOrBlank()) {
            val msg = "مفيش جلسة مسجّلة — سجّلي دخول تاني"
            if (kind == "proof") proofErr = msg else if (kind == "eye") eyeErr = msg else designErr = msg
            return
        }
        if (kind == "proof") { proofBusy = true; proofErr = "" } else if (kind == "eye") { eyeBusy = true; eyeErr = "" } else { designBusy = true; designErr = "" }
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = OrderPhotos.compress(ctx, uri)
                    val path = OrderPhotos.path(o.id, kind)
                    Supabase.uploadObject(acc, OrderPhotos.BUCKET, path, bytes, "image/jpeg")
                    val col = when (kind) {
                        "proof" -> "review_screenshot_url"
                        "eye" -> "eye_photo_url"
                        else -> "design_url"
                    }
                    Supabase.patchOrder(acc, o.id, JSONObject().put(col, path))
                    // تحقق: نقرا الأوردر من السيرفر ونرجّع القيمة اللي اتحفظت فعلًا
                    val fresh = runCatching { fetchOrders(store!!) }.getOrNull()
                    val savedPath = fresh?.firstOrNull { it.id == o.id }?.json?.s(col).orEmpty()
                    val shown = Supabase.signedUrl(acc, savedPath, OrderPhotos.BUCKET)
                        ?: "${Supabase.URL}/storage/v1/object/public/${OrderPhotos.BUCKET}/" + savedPath.trimStart('/')
                    if (savedPath.isBlank()) throw RuntimeException("الصورة اترفعت بس العمود $col فاضي — الحفظ مش واصل")
                    shown
                }
            }
            if (kind == "proof") proofBusy = false else if (kind == "eye") eyeBusy = false else designBusy = false
            res.fold(
                onSuccess = { url ->
                    if (kind == "proof") transferUrl = url else if (kind == "eye") eyePhotoUrl = url else designUrl = url
                    Toast.makeText(ctx, "الصورة اترفعت", Toast.LENGTH_SHORT).show()
                    onChanged(o.id)
                },
                onFailure = { e ->
                    val msg = e.message ?: "الرفع فشل"
                    if (kind == "proof") proofErr = msg else if (kind == "eye") eyeErr = msg else designErr = msg
                }
            )
        }
    }

    val pickProof = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u != null) uploadPhoto("proof", u)
    }
    val pickDesign = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u != null) uploadPhoto("design", u)
    }
    val pickEye = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u != null) uploadPhoto("eye", u)
    }
    val platform = platformAr(o.source).ifBlank {
        platformAr(o.json.s("source_channel")).ifBlank { "غير مسجّل" }
    }
    val governorate = governorateOf(o.json.s("city"), o.json.s("address"))

    fun waUrl(): String {
        val kind = waKindFor(status)
        val text = if (kind == null) "" else waMessage(
            kind, o.name, o.ref, o.total.toDoubleOrNull() ?: 0.0, courier, tracking, ctx
        )
        return if (text.isBlank()) "https://wa.me/${waNumber(o.phone)}" else waLink(o.phone, text)
    }

    var menuOpen by remember { mutableStateOf(false) }
    var cancelOpen by remember { mutableStateOf(testDialog == "cancel") }
    var cancelBusy by remember { mutableStateOf(false) }
    var cancelErr by remember { mutableStateOf("") }
    var shipOpen by remember { mutableStateOf(testDialog == "ship") }
    var shipBusy by remember { mutableStateOf(false) }
    var shipErr by remember { mutableStateOf("") }
    var editOpen by remember { mutableStateOf(false) }
    var cropOpen by remember { mutableStateOf(false) }
    var editedRow by remember(order.id) { mutableStateOf<OrderRow?>(null) }

    fun patchStatus(to: String, onDone: () -> Unit) {
        val acc = store?.access
        if (acc.isNullOrBlank()) { cancelErr = "مفيش جلسة مسجّلة — سجّلي دخول تاني"; return }
        cancelBusy = true
        cancelErr = ""
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    Supabase.patchOrder(acc, o.id, JSONObject().put("status", to).put("updated_at", nowIso()))
                }
            }
            cancelBusy = false
            res.fold(
                onSuccess = { onDone() },
                onFailure = { e ->
                    Cache.enqueue(ctx, o.id, JSONObject().put("status", to).put("updated_at", nowIso()))
                    cancelErr = (e.message ?: "الحفظ فشل") + " — اتسجل محليًا وهيتبعت لما النت يرجع"
                }
            )
        }
    }

    Column(Modifier.fillMaxSize().background(Bg)) {
        if (photoOpen) {
            androidx.compose.ui.window.Dialog(onDismissRequest = { photoOpen = false }) {
                Box(
                    Modifier.fillMaxWidth().heightIn(max = 620.dp).clip(RoundedCornerShape(24.dp)).background(Surface)
                ) {
                    coil.compose.AsyncImage(
                        model = customerPhotoUrl,
                        contentDescription = "صورة العميلة",
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().padding(8.dp)
                    )
                }
            }
        }
        if (transferOpen) {
            androidx.compose.ui.window.Dialog(onDismissRequest = { transferOpen = false }) {
                Box(
                    Modifier.fillMaxWidth().heightIn(max = 620.dp).clip(RoundedCornerShape(24.dp)).background(Surface)
                ) {
                    coil.compose.AsyncImage(
                        model = transferUrl,
                        contentDescription = "صورة التحويل",
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().padding(8.dp)
                    )
                }
            }
        }
        if (cropOpen) {
            val src = eyePhotoUrl.ifBlank { customerPhotoUrl }
            if (src.isBlank()) {
                cropOpen = false
                Toast.makeText(ctx, "ارفعي صورة العين الأول", Toast.LENGTH_SHORT).show()
            } else {
                EyeCropDialog(
                    orderId = o.id,
                    sourceUrl = src,
                    store = store,
                    onSaved = { onChanged(o.ref) },
                    onClose = { cropOpen = false }
                )
            }
        }

        if (editOpen) {
            OrderEditDialog(
                order = editedRow ?: o,
                store = store,
                costs = costs,
                onSaved = { fresh ->
                    editedRow = fresh
                    onChanged(fresh.ref)
                },
                onClose = { editOpen = false }
            )
        }

        if (cancelOpen) {
            androidx.compose.ui.window.Dialog(onDismissRequest = { if (!cancelBusy) cancelOpen = false }) {
                CancelOrderBody(
                    busy = cancelBusy,
                    error = cancelErr,
                    onDismiss = { cancelOpen = false },
                    onConfirm = {
                        patchStatus("cancelled") {
                            cancelOpen = false
                            Toast.makeText(ctx, "الأوردر اتلغى", Toast.LENGTH_SHORT).show()
                            onChanged("cancelled")
                        }
                    }
                )
            }
        }
        if (shipOpen) {
            androidx.compose.ui.window.Dialog(onDismissRequest = { if (!shipBusy) shipOpen = false }) {
                ShipDetailsBody(
                    initialCourier = courier,
                    initialTracking = tracking,
                    busy = shipBusy,
                    error = shipErr,
                    onDismiss = { shipOpen = false },
                    onSave = { c, t ->
                        val acc = store?.access
                        if (acc.isNullOrBlank()) {
                            shipErr = "مفيش جلسة مسجّلة — سجّلي دخول تاني"
                        } else {
                            shipBusy = true; shipErr = ""
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    runCatching {
                                        Supabase.patchOrder(
                                            acc, o.id,
                                            JSONObject()
                                                .put("shipping_company", c)
                                                .put("waybill", t)
                                                .put("updated_at", nowIso())
                                        )
                                    }
                                }
                                shipBusy = false
                                res.fold(
                                    onSuccess = {
                                        courier = c; tracking = t
                                        shipOpen = false
                                        Toast.makeText(ctx, "اتحفظ", Toast.LENGTH_SHORT).show()
                                        onChanged(status)
                                    },
                                    onFailure = { e -> shipErr = e.message ?: "الحفظ فشل" }
                                )
                            }
                        }
                    }
                )
            }
        }
        if (expOpen) {
            var f by remember { mutableStateOf(expFrom) }
            var t by remember { mutableStateOf(expTo) }
            androidx.compose.ui.window.Dialog(onDismissRequest = { if (!expSaving) expOpen = false }) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Surface).padding(18.dp)
                ) {
                    Text("ميعاد الاستلام", color = Text1, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(14.dp))
                    androidx.compose.material3.OutlinedTextField(
                        value = f, onValueChange = { f = it.take(10) },
                        label = { Text("من يوم (2026-12-28)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    androidx.compose.material3.OutlinedTextField(
                        value = t, onValueChange = { t = it.take(10) },
                        label = { Text("لـ يوم (2026-12-30)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton(
                            if (expSaving) "بيتحفظ…" else "احفظ",
                            onClick = {
                                if (store == null || expSaving) return@PrimaryButton
                                expSaving = true
                                scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) {
                                            val acc = store.access ?: throw RuntimeException("مفيش جلسة")
                                            val body = JSONObject()
                                            body.put("expected_from", if (f.isBlank()) JSONObject.NULL else f.trim())
                                            body.put("expected_to", if (t.isBlank()) JSONObject.NULL else t.trim())
                                            body.put("updated_at", nowIso())
                                            Supabase.patchOrder(acc, o.id, body)
                                        }
                                        expFrom = f.trim(); expTo = t.trim()
                                        expOpen = false
                                    } catch (e: Exception) {
                                        Toast.makeText(ctx, e.message ?: "الحفظ فشل", Toast.LENGTH_LONG).show()
                                    } finally {
                                        expSaving = false
                                    }
                                }
                            },
                            enabled = !expSaving,
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryButton("إلغاء", onClick = { expOpen = false }, height = 48.dp, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 92.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircleButton(Icons.Filled.ArrowBack, onClick = onBack, size = 48.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("طلب #${o.ref.replace("GLW-", "")}", color = Text1, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        if (dateText.isNotBlank()) Text(dateText, color = Text2, fontSize = 13.sp)
                    }
                    Box {
                        CircleButton(Icons.Filled.MoreVert, onClick = { menuOpen = true })
                        androidx.compose.material3.DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false }
                        ) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("اقص صورة العين", color = Text1, fontSize = 14.sp) },
                                onClick = { menuOpen = false; cropOpen = true }
                            )
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("تعديل الأوردر", color = Text1, fontSize = 14.sp) },
                                onClick = { menuOpen = false; editOpen = true }
                            )
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("شركة الشحن والبوليصة", color = Text1, fontSize = 14.sp) },
                                onClick = { menuOpen = false; shipErr = ""; shipOpen = true }
                            )
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("إلغاء الأوردر", color = StLateFg, fontSize = 14.sp) },
                                onClick = { menuOpen = false; cancelErr = ""; cancelOpen = true }
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(statusStyle(status).label, statusStyle(status).fg, statusStyle(status).bg, height = 36.dp)
                        Spacer(Modifier.weight(1f))
                        if (isGift(o)) StatusPill("طلب هدية", Peach, PeachSoft, height = 36.dp)
                        Spacer(Modifier.width(6.dp))
                        if (isPaid(o)) StatusPill("مدفوع", StDoneFg, StDoneBg, height = 36.dp)
                        else StatusPill("عند الاستلام", Peach, PeachSoft, height = 36.dp)
                    }
                    Spacer(Modifier.height(12.dp))
                    val act = bottomAction(status)
                    Text(
                        if (act != null) "الخطوة الجاية: ${act.first}" else "الطلب خلص",
                        color = Text1, fontSize = 17.sp, fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(16.dp))
                    StepTrack(stepIndex(status))
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Divider))
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth()) {
                        AmountCol("الإجمالي", money(total), Modifier.weight(1f), Text1)
                        AmountCol("المدفوع", money(upfront), Modifier.weight(1f), Text1)
                        AmountCol("المتبقي", money(rest), Modifier.weight(1f), if (rest > 0 && (status.lowercase() == "delivered" || isLate(o))) StLateFg else Text1)
                    }
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Divider))
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("مكسب الأوردر", color = Text2, fontSize = 13.sp)
                        Spacer(Modifier.weight(1f))
                        val profit = profitOf(o, costs).orderProfit
                        if (profit != null) {
                            Text(money(profit), color = Accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        } else {
                            Text("غير محسوب", color = Muted, fontSize = 14.sp)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
            item { Spacer(Modifier.height(20.dp)) }
            item { SectionTitle("بيانات العميلة") }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(52.dp).clip(CircleShape).background(AccentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            val letter = o.name.trim().take(1)
                            if (letter.isNotBlank()) {
                                Text(letter, color = Accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Outlined.Person, null, tint = Accent, modifier = Modifier.size(26.dp))
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(o.name, color = Text1, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                o.phone,
                                color = Text2, fontSize = 14.sp,
                                style = androidx.compose.ui.text.TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
                            )
                            extraPhones.forEach { p ->
                                Text(
                                    p, color = Text2, fontSize = 13.sp,
                                    style = androidx.compose.ui.text.TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    InfoLine("المحافظة", governorate.ifBlank { "غير محددة" })
                    if (address.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                Text("العنوان", color = Text2, fontSize = 13.sp)
                                Spacer(Modifier.height(4.dp))
                                Text(address, color = Text1, fontSize = 14.5.sp, lineHeight = 23.sp)
                            }
                            CircleButton(
                                Icons.Outlined.ContentCopy,
                                onClick = { copyText(ctx, address, "العنوان") },
                                size = 40.dp,
                                tint = Text2
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    if (customerPhotoUrl.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("صورة العميلة", color = Text2, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            coil.compose.AsyncImage(
                                model = customerPhotoUrl,
                                contentDescription = "صورة العميلة",
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(14.dp))
                                    .clickable { photoOpen = true }
                            )
                        }
                    }
                    InfoLine("المنصة", platform.ifBlank { "غير محددة" })
                    InfoLine("تاريخ الأوردر", dateText.ifBlank { "غير مسجل" })
                    InfoLine("نوع المنتج", productType.ifBlank { "غير محدد" })
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SecondaryButton(
                            "اتصال",
                            onClick = {
                                runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${o.phone}"))) }
                            },
                            icon = Icons.Outlined.Phone,
                            height = 44.dp,
                            modifier = Modifier.weight(1f)
                        )
                        PrimaryButton(
                            "واتساب",
                            onClick = {
                                runCatching {
                                    ctx.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse(
                                                waUrl()
                                            )
                                        )
                                    )
                                }
                            },
                            height = 44.dp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
            item { SectionTitle("ميعاد الاستلام") }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("من يوم", color = Text2, fontSize = 13.sp)
                            Spacer(Modifier.height(4.dp))
                            Text(expFromText.ifBlank { "غير محدد" }, color = Text1, fontSize = 15.sp)
                            Spacer(Modifier.height(12.dp))
                            Text("لـ يوم", color = Text2, fontSize = 13.sp)
                            Spacer(Modifier.height(4.dp))
                            Text(expToText.ifBlank { "غير محدد" }, color = Text1, fontSize = 15.sp)
                        }
                        CircleButton(
                            if (expFrom.isBlank() && expTo.isBlank()) Icons.Outlined.Add else Icons.Outlined.Edit,
                            onClick = { expOpen = true },
                            size = 44.dp,
                            tint = Accent
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
            item { SectionTitle("صور الأوردر") }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                PhotoUploadCard(
                    title = "صورة التحويل",
                    url = transferUrl,
                    busy = proofBusy,
                    error = proofErr,
                    onPick = { pickProof.launch("image/*") },
                    onView = { transferOpen = true }
                )
            }
            item { Spacer(Modifier.height(12.dp)) }
            item {
                PhotoUploadCard(
                    title = "صورة العين",
                    url = eyePhotoUrl,
                    busy = eyeBusy,
                    error = eyeErr,
                    onPick = { pickEye.launch("image/*") },
                    onView = { photoOpen = true }
                )
            }

            item { Spacer(Modifier.height(12.dp)) }
            item {
                PhotoUploadCard(
                    title = "صورة التصميم",
                    url = designUrl,
                    busy = designBusy,
                    error = designErr,
                    onPick = { pickDesign.launch("image/*") },
                    onView = { }
                )
            }

            if (editLog.isNotEmpty()) {
                item { Spacer(Modifier.height(20.dp)) }
                item { SectionTitle("سجل التعديلات") }
                item { Spacer(Modifier.height(8.dp)) }
                editLog.forEach { (f, oldV, newV) ->
                    item {
                        AppCard(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                            Text(f, color = Text1, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                (if (oldV.isBlank()) "—" else oldV) + "  ←  " + (if (newV.isBlank()) "—" else newV),
                                color = Text2, fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            run {
                // أسطر صغيرة: كل سطر بيظهر بس لو ليه قيمة، ومفيش بلوك خالص لو مفيش أي قيمة
                val cv = { k: String -> runCatching { custom?.s(k) ?: "" }.getOrDefault("") }
                val lines = buildList {
                    if (cv("colors").isNotBlank()) add("اللون" to cv("colors"))
                    if (engravingName.isNotBlank()) add("الاسم المحفور" to engravingName)
                    if (cv("date").isNotBlank()) add("التاريخ المحفور" to cv("date"))
                    if (cv("mode").isNotBlank()) add("نوع الحفر" to cv("mode"))
                    if (cv("engraving").isNotBlank()) add("الحفر" to cv("engraving"))
                    if (cv("engraving_text").isNotBlank()) add("نص الحفر" to cv("engraving_text"))
                    if (cv("name").isNotBlank()) add("الاسم المطلوب" to cv("name"))
                }
                if (lines.isNotEmpty()) {
                    item { Spacer(Modifier.height(20.dp)) }
                    item { SectionTitle("تفاصيل التخصيص") }
                    item { Spacer(Modifier.height(8.dp)) }
                    item {
                        AppCard(Modifier.fillMaxWidth()) {
                            lines.forEachIndexed { i, (label, value) ->
                                if (i > 0) Spacer(Modifier.height(6.dp))
                                InfoLine(label, value)
                            }
                        }
                    }
                }
                if (customNote.isNotBlank()) {
                    item { Spacer(Modifier.height(16.dp)) }
                    item { SectionTitle("ملاحظة العميلة") }
                    item { Spacer(Modifier.height(8.dp)) }
                    item {
                        var all by remember { mutableStateOf(false) }
                        AppCard(Modifier.fillMaxWidth()) {
                            Text(
                                customNote,
                                color = Text1, fontSize = 13.sp, lineHeight = 20.sp,
                                maxLines = if (all) Int.MAX_VALUE else 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (customNote.length > 90) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    if (all) "أقل" else "اقرئي الكل",
                                    color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable { all = !all }
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
            item {
                val b = profitOf(o, costs)
                AppCard(Modifier.fillMaxWidth()) {
                    Text("المكسب", color = Text1, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    if (b.costMissing) {
                        Text("غير محسوب — تكلفة المنتج ناقصة", color = Text2, fontSize = 12.5.sp)
                    } else {
                        ProfitLine("مبيعات البنود", b.itemsSale)
                        Spacer(Modifier.height(3.dp))
                        ProfitLine("تكلفة المنتجات", b.productCost?.let { -it })
                        Spacer(Modifier.height(3.dp))
                        ProfitLine("مكسب المنتجات", b.productProfit, bold = true)
                        Spacer(Modifier.height(6.dp))
                        if (b.shipProfit != null) {
                            ProfitLine("مكسب الشحن", b.shipProfit)
                        } else if (b.shipMissing) {
                            Text(
                                "الشحن اللي اتدفع للبريد مش متسجل — مكسب الشحن مش محسوب",
                                color = Text3, fontSize = 11.5.sp, lineHeight = 16.sp
                            )
                        }
                        b.realized?.let {
                            Spacer(Modifier.height(3.dp))
                            ProfitLine("مكسب محقق (من المدفوع)", it)
                        }
                        b.expected?.let {
                            Spacer(Modifier.height(3.dp))
                            ProfitLine(if (shipIsEstimate(o)) "مكسب متوقع (الشحن تقديري)" else "مكسب متوقع", it)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth()) {
                            Text("إجمالي المكسب", color = Text1, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.weight(1f))
                            val tp = b.orderProfit ?: 0.0
                            Text(
                                num(tp) + " ج.م",
                                color = if (tp >= 0) Accent else StLateFg,
                                fontSize = 14.sp, fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    items.forEachIndexed { i, it ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val rowPhoto = customerPhotoUrl.ifBlank { it.photo }
                            Box(
                                Modifier.size(76.dp).clip(RoundedCornerShape(14.dp)).background(Surface2),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.Image, null, tint = Text3, modifier = Modifier.size(22.dp))
                                if (rowPhoto.isNotBlank()) {
                                    AsyncImage(
                                        model = rowPhoto, contentDescription = null, contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(it.name, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (it.sub.isNotBlank()) Text(it.sub, color = Text2, fontSize = 13.sp)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                StatusPill("×${it.qty}", Text2, Surface2, height = 24.dp)
                                Spacer(Modifier.height(4.dp))
                                Text(money(it.price), color = Text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, style = tnum)
                            }
                        }
                        if (i < items.size - 1) {
                            Spacer(Modifier.height(12.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(Divider))
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                    if (items.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Divider))
                        Spacer(Modifier.height(12.dp))
                    }
                    // الإجمالي في قاعدة البيانات هو المبلغ النهائي (القطع + الشحن).
                    // مجموع القطع = الإجمالي ناقص الشحن، عشان الحساب يقفل.
                    val itemsSum = items.sumOf { it.price * it.qty }
                    val subtotal = when {
                        shipCost > 0 -> total - shipCost
                        itemsSum > 0 -> itemsSum
                        else -> total
                    }
                    TotalLine("مجموع القطع", money(subtotal))
                    if (shipCost > 0) TotalLine("الشحن", money(shipCost))

                }
            }

            item { Spacer(Modifier.height(20.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    if (tracking.isBlank()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).clip(CircleShape).background(Surface2), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.LocalShipping, null, tint = Text2, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text("لسه ما اتشحنش", color = Text1, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            SecondaryButton("اختيار شركة الشحن", onClick = { shipErr = ""; shipOpen = true }, height = 40.dp)
                        }
                    } else {
                        InfoLine("شركة الشحن", courier.ifBlank { "غير محدد" })
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("رقم البوليصة", color = Text2, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text(
                                tracking, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                                style = androidx.compose.ui.text.TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
                            )
                            Spacer(Modifier.width(8.dp))
                            CircleButton(Icons.Outlined.ContentCopy, onClick = { copyText(ctx, tracking, "رقم البوليصة") }, size = 36.dp, tint = Text2)
                        }
                        if (shipCost > 0) {
                            Spacer(Modifier.height(8.dp))
                            InfoLine("تكلفة الشحن", money(shipCost))
                        }
                    }
                }
            }

            if (notes.isNotBlank()) {
                item { Spacer(Modifier.height(20.dp)) }
                item {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(PeachSoft)
                            .border(1.dp, Color(0xFFF3C79B), RoundedCornerShape(20.dp)).padding(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Outlined.StickyNote2, null, tint = Peach, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(notes, color = Text1, fontSize = 15.sp, lineHeight = 24.sp)
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
            item {
                Collapsible("ردود جاهزة", "3", Icons.Outlined.Quickreply, showReplies) { showReplies = !showReplies }
                if (showReplies) {
                    Spacer(Modifier.height(8.dp))
                    listOf(
                        "أهلاً بيكي في جلوي 🌿 استلمنا طلبك وهنأكده حالًا.",
                        "طلبك اتشحن، وهيوصلك خلال ٢–٤ أيام.",
                        "شكرًا ليكي 🤍 لو حابة أي تعديل قوليلنا."
                    ).forEach { reply ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Bg).padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(reply, color = Text1, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Text("نسخ", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { copyText(ctx, reply, "رد") })
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }

        val act = bottomAction(status)
        Row(
            Modifier
                .fillMaxWidth()
                .background(Surface)
                .border(1.dp, Divider)
                .navigationBarsPadding()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (act != null) {
                PrimaryButton(
                    if (busy) "بيتحفظ…" else act.first,
                    onClick = {
                        if (store == null || busy) return@PrimaryButton
                        busy = true
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    val acc = store.access ?: throw RuntimeException("مفيش جلسة")
                                    Supabase.patchOrder(
                                        acc, o.id,
                                        JSONObject().put("status", act.second).put("updated_at", nowIso())
                                    )
                                }
                                status = act.second
                                onChanged(act.second)
                            } catch (e: Exception) {
                                Toast.makeText(ctx, e.message ?: "الحفظ فشل", Toast.LENGTH_LONG).show()
                            } finally {
                                busy = false
                            }
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(12.dp))
            }
            Box(
                Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(AccentSoft)
                    .clickable {
                        runCatching {
                            ctx.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse(
                                                waUrl()
                                            )
                                        )
                                    )
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.ChatBubbleOutline, null, tint = Accent, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun StepTrack(current: Int) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            STEPS.forEachIndexed { i, _ ->
                val done = i + 1 < current
                val active = i + 1 == current
                Box(
                    Modifier
                        .size(if (active) 14.dp else 10.dp)
                        .clip(CircleShape)
                        .background(if (done) Accent else if (active) Peach else Border)
                )
                if (i < STEPS.lastIndex) {
                    Box(
                        Modifier.weight(1f).height(2.dp)
                            .background(if (i + 1 < current) Accent else Border)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            STEPS.forEachIndexed { i, label ->
                Text(
                    label,
                    color = if (i + 1 == current) Text1 else Text2,
                    fontSize = 11.sp,
                    fontWeight = if (i + 1 == current) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun AmountCol(label: String, value: String, modifier: Modifier = Modifier, color: Color) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold, style = tnum)
        Spacer(Modifier.height(2.dp))
        Text(label, color = Text2, fontSize = 12.sp)
    }
}

@Composable
private fun TotalLine(label: String, value: String, strong: Boolean = false, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (strong) Text1 else Text2, fontSize = if (strong) 16.sp else 14.sp,
            fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
        if (trailing != null) {
            trailing()
            Spacer(Modifier.width(8.dp))
        }
        Text(value, color = Text1, fontSize = if (strong) 18.sp else 14.sp,
            fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium, style = tnum)
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Text2, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun Collapsible(
    title: String,
    count: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    open: Boolean,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp)).background(Surface)
            .border(1.dp, Divider, RoundedCornerShape(16.dp)).clickable { onClick() }.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Text2, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(title, color = Text1, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(count, color = Text3, fontSize = 14.sp)
        Icon(Icons.Outlined.ExpandMore, null, tint = Text3, modifier = Modifier.size(22.dp))
    }
}


/** كارت صورة: معاينة + رفع/تغيير + حالة الرفع والخطأ (بكود الخطأ). */
@Composable
private fun PhotoUploadCard(
    title: String,
    url: String,
    busy: Boolean,
    error: String,
    onPick: () -> Unit,
    onView: () -> Unit
) {
    var failed by remember(url) { mutableStateOf(false) }
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Box(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Accent.copy(alpha = 0.14f))
                    .clickable(enabled = !busy) { onPick() }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    when {
                        busy -> "بيترفع…"
                        url.isBlank() -> "ارفعي صورة"
                        else -> "تغيير الصورة"
                    },
                    color = Accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        if (url.isNotBlank() && !failed) {
            coil.compose.AsyncImage(
                model = url,
                contentDescription = title,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                onState = { st -> if (st is coil.compose.AsyncImagePainter.State.Error) failed = true },
                modifier = Modifier.fillMaxWidth().height(180.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onView() }
            )
            Spacer(Modifier.height(8.dp))
            Text("اضغطي على الصورة لعرضها بالحجم الكبير", color = Text2, fontSize = 12.sp)
        } else {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Surface2)
                    .border(1.dp, Border, RoundedCornerShape(16.dp))
                    .clickable(enabled = !busy) { onPick() },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.Image, contentDescription = null, tint = Text3, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(if (failed) "الصورة مش ظاهرة — ارفعيها تاني" else "لسه مفيش صورة — اضغطي للرفع", color = Text3, fontSize = 12.5.sp)
                }
            }
        }
        if (error.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(error, color = StLateFg, fontSize = 12.sp, lineHeight = 18.sp)
        }
    }
}

/** جسم نافذة الإلغاء — مستقل عشان يتصوّر ويتفحص لوحده. */
@Composable
internal fun CancelOrderBody(
    busy: Boolean,
    error: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Surface).padding(18.dp)) {
        Text("تلغي الأوردر؟", color = Text1, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            "هيتحوّل لـ«ملغية» ويختفي من قوايم الشغل ويظهر في تاب «ملغية». الصف مش بيتمسح، وتقدري ترجّعيه بعدين.",
            color = Text2, fontSize = 13.sp, lineHeight = 20.sp
        )
        if (error.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(error, color = StLateFg, fontSize = 12.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("رجوع", onDismiss, Modifier.weight(1f), height = 46.dp)
            PrimaryButton(
                if (busy) "بيلغي…" else "أيوة، الغيه",
                onConfirm,
                Modifier.weight(1f), enabled = !busy, height = 46.dp
            )
        }
    }
}

/** جسم نافذة شركة الشحن والبوليصة — مستقل عشان يتصوّر ويتفحص لوحده. */
@Composable
internal fun ShipDetailsBody(
    initialCourier: String,
    initialTracking: String,
    busy: Boolean,
    error: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var c by remember { mutableStateOf(initialCourier) }
    var t by remember { mutableStateOf(initialTracking) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Surface).padding(18.dp)) {
        Text("شركة الشحن والبوليصة", color = Text1, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = c, onValueChange = { c = it },
            label = { Text("شركة الشحن", color = Text2, fontSize = 12.sp) },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            colors = TextFieldDefaults.colors(
                focusedTextColor = Text1, unfocusedTextColor = Text1,
                focusedContainerColor = Surface, unfocusedContainerColor = Surface,
                cursorColor = Accent, focusedIndicatorColor = Accent, unfocusedIndicatorColor = Border
            )
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = t, onValueChange = { t = it },
            label = { Text("رقم البوليصة", color = Text2, fontSize = 12.sp) },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            colors = TextFieldDefaults.colors(
                focusedTextColor = Text1, unfocusedTextColor = Text1,
                focusedContainerColor = Surface, unfocusedContainerColor = Surface,
                cursorColor = Accent, focusedIndicatorColor = Accent, unfocusedIndicatorColor = Border
            )
        )
        if (error.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(error, color = StLateFg, fontSize = 12.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("إلغاء", onDismiss, Modifier.weight(1f), height = 46.dp)
            PrimaryButton(
                if (busy) "بيتحفظ…" else "حفظ",
                { onSave(c.trim(), t.trim()) },
                Modifier.weight(1f), enabled = !busy, height = 46.dp
            )
        }
    }
}

/** سطر مكسب في شاشة الأوردر — نفس شكل صفحة المكسب. */
@Composable
private fun ProfitLine(label: String, value: Double?, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label, color = if (bold) Text1 else Text2, fontSize = 12.5.sp,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal
        )
        Spacer(Modifier.weight(1f))
        if (value == null) {
            Text("—", color = Text3, fontSize = 12.sp)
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
