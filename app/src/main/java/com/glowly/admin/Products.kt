package com.glowly.admin

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class ProductRow(
    val id: String,
    val name: String,
    val price: Double,
    val stock: Int,
    val hidden: Boolean,
    val photo: String,
    val json: JSONObject,
    val category: String = ""
)

/** تصنيفات المتجر بالإنجليزي في الداتابيز — بتتعرض عربي (N-10). */
internal fun categoryAr(raw: String): String = when (raw.trim().lowercase()) {
    "boxes", "box" -> "علب"
    "customized", "custom" -> "مخصص"
    "bracelets", "bracelet" -> "إسوارات"
    "necklaces", "necklace" -> "سلاسل"
    "rings", "ring" -> "خواتم"
    "earrings", "earring" -> "حلقان"
    "bags", "bag" -> "شنط"
    "gifts", "gift" -> "هدايا"
    "wallets", "wallet" -> "محافظ"
    else -> raw.trim()
}

internal fun parseProducts(arr: JSONArray): List<ProductRow> {
    val out = mutableListOf<ProductRow>()
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val id = o.s("id")
        if (id.isBlank()) continue
        val name = o.s("title").ifBlank { o.s("name") }
        // photo_url (مصفوفة روابط مطلقة على Supabase) الأول، وبعده photo_src (مسار نسبي عند المتجر)
        val photo = listOf(o.s("photo_url"), o.s("photo_src"))
            .map { absoluteImage(it) }
            .firstOrNull { it.startsWith("http") } ?: ""
        out.add(
            ProductRow(
                id = id,
                name = name.ifBlank { "بدون اسم" },
                price = run {
                    val raw = if (o.has("price") && !o.isNull("price")) o.optDouble("price", 0.0) else 0.0
                    if (raw > 0) raw else {
                        val m = o.optJSONArray("materials")
                        if (m == null) 0.0 else (0 until m.length())
                            .mapNotNull { i -> m.optJSONObject(i)?.optDouble("price")?.takeIf { it > 0 } }
                            .minOrNull() ?: 0.0
                    }
                },
                stock = if (!o.has("stock_qty") || o.isNull("stock_qty")) -1 else o.optInt("stock_qty", -1),
                hidden = o.optBoolean("hidden", false),
                photo = photo,
                json = o,
                category = o.s("category")
            )
        )
    }
    return out
}

internal fun nowIso(): String {
    val f = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
    f.timeZone = TimeZone.getTimeZone("UTC")
    return f.format(Date())
}

internal suspend fun fetchProducts(store: SessionStore): List<ProductRow> = withContext(Dispatchers.IO) {
    val acc = store.access ?: throw RuntimeException("مفيش جلسة")
    try {
        parseProducts(Supabase.products(acc))
    } catch (e: Exception) {
        val rt = store.refresh ?: throw e
        val pair = Supabase.refresh(rt)
        store.access = pair.first
        store.refresh = pair.second
        parseProducts(Supabase.products(pair.first))
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ProductsScreen(
    store: SessionStore,
    initial: List<ProductRow>? = null,
    costs: Map<String, Double> = emptyMap(),
    categories: List<Pair<String, String>> = emptyList(),
    initialFilter: String? = null
) {
    var products by remember { mutableStateOf(initial ?: emptyList<ProductRow>()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(initial == null) }
    var editing by remember { mutableStateOf<ProductRow?>(null) }
    var saving by remember { mutableStateOf(false) }
    var saveNote by remember { mutableStateOf<String?>(null) }
    var addOpen by remember { mutableStateOf(false) }
    var addBusy by remember { mutableStateOf(false) }
    var addErr by remember { mutableStateOf<String?>(null) }

    suspend fun load() {
        try {
            val list = withContext(Dispatchers.IO) {
                val acc = store.access ?: throw RuntimeException("مفيش جلسة")
                try {
                    parseProducts(Supabase.products(acc))
                } catch (e: Exception) {
                    val rt = store.refresh ?: throw e
                    val pair = Supabase.refresh(rt)
                    store.access = pair.first
                    store.refresh = pair.second
                    parseProducts(Supabase.products(pair.first))
                }
            }
            products = list
            error = null
        } catch (e: Exception) {
            error = e.message
        }
        loading = false
    }

    LaunchedEffect(Unit) {
        if (initial != null) return@LaunchedEffect
        // تحميل عند الحاجة فقط (N-46) — مفيش بولينج كل ٣٠ ثانية.
        load()
    }

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(initialFilter ?: "all") }
    var sort by remember { mutableStateOf("new") }
    var sortOpen by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var busyId by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    val hiddenCount = products.count { it.hidden }
    val noPriceCount = products.count { it.price <= 0.0 }
    val noCostCount = products.count { costs[it.id] == null }
    val lowCount = products.count { it.stock in 0..3 }

    val sorted = when (sort) {
        "name" -> products.sortedBy { it.name }
        "priceLow" -> products.sortedBy { if (it.price > 0) it.price else Double.MAX_VALUE }
        "priceHigh" -> products.sortedByDescending { it.price }
        "stockLow" -> products.sortedBy { if (it.stock < 0) Int.MAX_VALUE else it.stock }
        else -> products
    }

    val visible = sorted.filter { p ->
        val q = query.trim()
        (q.isBlank() || p.name.contains(q, true) || p.id.contains(q, true)) &&
            when (filter) {
                "shown" -> !p.hidden
                "hidden" -> p.hidden
                "low" -> p.stock in 0..3
                "noprice" -> p.price <= 0.0
                "nocost" -> costs[p.id] == null
                else -> true
            }
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 104.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("المنتجات", color = Text1, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text(
                            when {
                                loading -> "بنجيب المنتجات…"
                                error != null -> "مشكلة في الاتصال"
                                else -> "${products.size} منتج · $hiddenCount مخفي"
                            },
                            color = Text2, fontSize = 13.sp
                        )
                    }
                    Box {
                        CircleButton(Icons.Filled.Tune, onClick = { sortOpen = true })
                        DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                            listOf(
                                "new" to "الأحدث",
                                "name" to "الاسم (أ–ي)",
                                "priceLow" to "السعر: الأقل الأول",
                                "priceHigh" to "السعر: الأعلى الأول",
                                "stockLow" to "المخزون: الأقل الأول"
                            ).forEach { (key, label) ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            (if (sort == key) "✓ " else "") + label,
                                            color = if (sort == key) Accent else Text1,
                                            fontSize = 14.sp
                                        )
                                    },
                                    onClick = { sort = key; sortOpen = false }
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
            item {
                Row(
                    Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp))
                        .background(Surface).border(1.dp, Border, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Search, null, tint = Text3, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("دوري بالاسم أو الكود", color = Text3, fontSize = 14.sp)
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(color = Text1, fontSize = 14.sp),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(Accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty()) {
                        Icon(Icons.Filled.Close, null, tint = Text3, modifier = Modifier.size(20.dp).clickable { query = "" })
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
            item {
                Box(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip("الكل ${products.size}", filter == "all") { filter = "all" }
                    FilterChip("ظاهر ${products.size - hiddenCount}", filter == "shown") { filter = "shown" }
                    FilterChip("مخفي $hiddenCount", filter == "hidden") { filter = "hidden" }
                    FilterChip("قرب يخلص $lowCount", filter == "low") { filter = "low" }
                    FilterChip("من غير سعر $noPriceCount", filter == "noprice") { filter = "noprice" }
                    if (noCostCount > 0) {
                        FilterChip("من غير تكلفة $noCostCount", filter == "nocost") { filter = "nocost" }
                    }
                }
                Box(
                    Modifier.align(Alignment.CenterStart).width(24.dp).fillMaxHeight()
                        .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Bg, Bg.copy(alpha = 0f))))
                )
                }
            }

            if (noPriceCount > 0 && filter != "noprice") {
                item { Spacer(Modifier.height(12.dp)) }
                item {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PeachSoft)
                            .clickable { filter = "noprice" }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.WarningAmber, null, tint = Peach, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "$noPriceCount منتجات من غير سعر ومش هتتباع",
                            color = Text1, fontSize = 14.sp, fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }

            if (loading && products.isEmpty()) {
                items(5) { SkeletonBox(92.dp, Modifier.fillMaxWidth()) ; Spacer(Modifier.height(12.dp)) }
            } else if (visible.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(88.dp).clip(CircleShape).background(Surface2), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Inventory2, null, tint = Text3, modifier = Modifier.size(40.dp))
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            if (products.isEmpty()) "لسه مفيش منتجات" else "مفيش منتجات في الفلتر ده",
                            color = Text1, fontSize = 17.sp, fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(16.dp))
                        if (products.isEmpty()) {
                            SecondaryButton("ضيفي أول منتج", onClick = { addOpen = true; addErr = null }, height = 44.dp)
                        } else {
                            SecondaryButton("إلغاء الفلاتر", onClick = { filter = "all"; query = "" }, height = 44.dp)
                        }
                    }
                }
            } else {
                items(visible.chunked(2)) { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                        pair.forEach { p ->
                            ProductGridCard(
                                p = p,
                                modifier = Modifier.weight(1f),
                                onClick = { editing = p }
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(13.dp))
                }
                item {
                    item@ run {
                        val vis = products.count { !it.hidden }
                        Text(
                            "$vis ظاهرين في السايت · ${products.size - vis} مخفيين",
                            color = Text2, fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }
        }
    }
    Box(
        Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 90.dp)
            .size(56.dp).clip(CircleShape).background(Accent)
            .clickable { adding = true },
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(28.dp))
    }
    }
    LaunchedEffect(adding) { if (adding) Nav.detailOpen.value = true }
    if (adding) {
        AddProductScreen(
            store = store,
            categories = categories,
            onBack = { adding = false; Nav.detailOpen.value = false },
            onSaved = { row ->
                products = listOf(row) + products
                adding = false
                Nav.detailOpen.value = false
                Toast.makeText(ctx, "اتضاف " + row.name, Toast.LENGTH_SHORT).show()
            }
        )
        return
    }
    if (addOpen) {
        AddProductDialog(
            categories = categories,
            busy = addBusy,
            error = addErr,
            onDismiss = { if (!addBusy) addOpen = false },
            onCreate = { id, title, price, cat, note ->
                addBusy = true
                addErr = null
                MainScope().launch {
                    val res = runCatching {
                        withContext(Dispatchers.IO) {
                            val acc = store.access ?: throw RuntimeException("مفيش جلسة")
                            Supabase.insertProduct(acc, JSONObject().apply {
                                put("id", id)
                                put("title", title)
                                put("price", if (price.isBlank()) JSONObject.NULL else price.toDouble())
                                put("category", if (cat.isBlank()) JSONObject.NULL else cat)
                                put("note", note)
                                put("hidden", false)
                                put("updated_at", nowIso())
                            })
                        }
                    }
                    addBusy = false
                    res.onSuccess { row ->
                        val added = parseProducts(org.json.JSONArray().put(row)).firstOrNull()
                        if (added != null) products = listOf(added) + products
                        saveNote = "اتضاف: $title"
                        addOpen = false
                    }.onFailure { addErr = it.message }
                }
            }
        )
    }

    val cur = editing
    LaunchedEffect(cur) { Nav.detailOpen.value = cur != null }
    DisposableEffect(Unit) { onDispose { Nav.detailOpen.value = false } }
    if (cur != null) {
        ProductEditScreen(
            cost = costs[cur.id],
            categories = categories,
            product = cur,
            store = store,
            onBack = { editing = null },
            onSaved = { updated -> products = products.map { if (it.id == updated.id) it.copy(name = updated.name, price = updated.price, stock = updated.stock, hidden = updated.hidden) else it } }
        )
        return
    }
    if (cur != null) {
        var priceText by remember(cur.id) {
            mutableStateOf(if (cur.price > 0) cur.price.toInt().toString() else "")
        }
        var stockText by remember(cur.id) {
            mutableStateOf(if (cur.stock >= 0) cur.stock.toString() else "")
        }
        var hidden by remember(cur.id) { mutableStateOf(cur.hidden) }

        AlertDialog(
            onDismissRequest = { if (!saving) editing = null },
            title = { Text(cur.name, color = Text1, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("السعر (ج.م)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = stockText,
                        onValueChange = { stockText = it.filter { c -> c.isDigit() } },
                        label = { Text("المخزون") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = hidden, onCheckedChange = { hidden = it })
                        Spacer(Modifier.width(8.dp))
                        Text("مخفي من المتجر", color = Text2, fontSize = 15.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !saving,
                    onClick = {
                        saving = true
                        saveNote = null
                        MainScope().launch {
                            try {
                                val body = JSONObject()
                                body.put("price", if (priceText.isBlank()) JSONObject.NULL else priceText.toDouble())
                                if (stockText.isNotBlank()) body.put("stock_qty", stockText.toInt())
                                body.put("hidden", hidden)
                                body.put("updated_at", nowIso())
                                withContext(Dispatchers.IO) {
                                    val acc = store.access ?: throw RuntimeException("مفيش جلسة")
                                    Supabase.patchProduct(acc, cur.id, body)
                                }
                                saveNote = "تم الحفظ — المتجر هيحدّث خلال ثواني"
                                editing = null
                                load()
                            } catch (e: Exception) {
                                saveNote = "مش قادر أحفظ: " + (e.message ?: "")
                            } finally {
                                saving = false
                            }
                        }
                    }
                ) { Text(if (saving) "بيحفظ…" else "احفظ", color = Text1, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { editing = null }) { Text("إلغاء", color = Text2) }
            }
        )
    }
}

@Composable
private fun ProductGridCard(p: ProductRow, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val badge = when {
        p.hidden -> "مخفي"
        p.price <= 0.0 -> "من غير سعر"
        p.photo.isBlank() -> "من غير صورة"
        else -> ""
    }
    Box(
        modifier
            .clip(RoundedCornerShape(28.dp))
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color.White, Color(0xFFFFF8F3))))
            .border(1.dp, Border, RoundedCornerShape(28.dp))
            .clickable(onClick = onClick)
    ) {
        Column {
            Box(Modifier.fillMaxWidth().height(128.dp)) {
                if (p.photo.isNotBlank()) {
                    AsyncImage(
                        model = p.photo, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        Modifier.fillMaxSize().background(
                            androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFF8E4DF), Color(0xFFEBC4BB)))
                        ),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Outlined.PhotoCamera, null, tint = Accent, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.height(5.dp))
                        Text("من غير صورة", color = Text2, fontSize = 11.5.sp)
                    }
                }
            }
            Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 11.dp, bottom = 13.dp)) {
                Text(
                    p.name, color = Text1, fontSize = 13.5.sp, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                if (p.price > 0.0) {
                    Text(money(p.price), color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                } else {
                    Text("من غير سعر", color = Text3, fontSize = 13.sp)
                }
                Spacer(Modifier.height(6.dp))
                // زرار ظاهر للتعديل — مش الكارت بس
                Box(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                        .background(AccentSoft)
                        .clickable(onClick = onClick)
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) { Text("تعديل المنتج", color = Accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        if (badge.isNotBlank()) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.92f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(badge, color = Text2, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** إضافة منتج جديد — بيكتب في نفس جدول المتجر وبيتأكد من الصف اللي رجع. */
@Composable
private fun AddProductDialog(
    categories: List<Pair<String, String>>,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onCreate: (String, String, String, String, String) -> Unit
) {
    var id by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var catOpen by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("منتج جديد", color = Text1, fontSize = 16.sp) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    id, { id = it.trim().replace(" ", "-") },
                    label = { Text("المعرّف (إنجليزي، زي gold-ring)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(title, { title = it }, label = { Text("اسم المنتج") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    price, { price = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("السعر (ج.م)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Box {
                    OutlinedTextField(
                        cat, { cat = it }, label = { Text("القسم") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().clickable { catOpen = true }
                    )
                    DropdownMenu(expanded = catOpen, onDismissRequest = { catOpen = false }) {
                        categories.forEach { (cid, cname) ->
                            DropdownMenuItem(text = { Text(cname, color = Text1) }, onClick = {
                                cat = cid; catOpen = false
                            })
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(note, { note = it }, label = { Text("الوصف") },
                    modifier = Modifier.fillMaxWidth())
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = StLateFg, fontSize = 12.sp, lineHeight = 18.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && id.isNotBlank() && title.isNotBlank(),
                onClick = { onCreate(id, title.trim(), price, cat, note) }
            ) { Text(if (busy) "بيحفظ…" else "إضافة", color = Accent, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = { if (!busy) onDismiss() }) { Text("إلغاء", color = Text2) } }
    )
}
