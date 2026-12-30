package com.glowly.admin

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton

@Composable
fun ProductEditScreen(
    product: ProductRow,
    store: SessionStore?,
    cost: Double? = null,
    categories: List<Pair<String, String>> = emptyList(),
    onBack: () -> Unit,
    onSaved: (ProductRow) -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember(product.id) { mutableStateOf(product.name) }
    var priceText by remember(product.id) { mutableStateOf(if (product.price > 0) trimNum(product.price) else "") }
    var oldPriceText by remember(product.id) { mutableStateOf(product.json.s("old_price")) }
    var trackStock by remember(product.id) { mutableStateOf(product.stock >= 0) }
    var stock by remember(product.id) { mutableStateOf(if (product.stock >= 0) product.stock else 0) }
    var lowAlert by remember(product.id) { mutableStateOf(product.json.optInt("low_stock_alert", 3)) }
    var desc by remember(product.id) { mutableStateOf(product.json.s("note")) }
    var costText by remember(product.id) { mutableStateOf(cost?.let { trimNum(it) } ?: "") }
    var category by remember(product.id) { mutableStateOf(product.category) }
    var catMenu by remember { mutableStateOf(false) }
    // N-58: مبنبعتش تكلفة إلا لو المستخدم عدّلها فعلًا
    var costDirty by remember(product.id) { mutableStateOf(false) }
    var visible by remember(product.id) { mutableStateOf(!product.hidden) }
    var saving by remember { mutableStateOf(false) }
    var photoUrl by remember(product.id) { mutableStateOf(product.photo) }
    var photoBusy by remember { mutableStateOf(false) }
    var photoErr by remember { mutableStateOf<String?>(null) }
    val pickPhoto = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            photoBusy = true
            photoErr = null
            scope.launch {
                val res = runCatching {
                    withContext(Dispatchers.IO) {
                        val acc = store?.access ?: throw RuntimeException("مفيش جلسة")
                        val bytes = OrderPhotos.compress(ctx, uri)
                        val path = "products/${product.id}-${System.currentTimeMillis()}.jpg"
                        Supabase.uploadObject(acc, "glowly-photos", path, bytes, "image/jpeg")
                        val url = "${Supabase.URL}/storage/v1/object/public/glowly-photos/$path"
                        // photo_url مصفوفة روابط (نفس اللي السايت والتطبيق بيقروا منه)
                        val arr = org.json.JSONArray().put(url)
                        Supabase.patchProduct(acc, product.id, JSONObject().put("photo_url", arr))
                        val fresh = runCatching { fetchProducts(store!!) }.getOrNull()
                        val saved = fresh?.firstOrNull { it.id == product.id }?.photo.orEmpty()
                        if (saved.isBlank()) throw RuntimeException("اترفعت بس photo_url فاضي — الحفظ مش واصل")
                        saved
                    }
                }
                photoBusy = false
                res.onSuccess { photoUrl = it; onSaved(product.copy(photo = it)) }
                    .onFailure { photoErr = it.message }
            }
        }
    }
    var priceError by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmHide by remember { mutableStateOf(false) }
    var dupBusy by remember { mutableStateOf(false) }
    var types by remember(product.id) {
        mutableStateOf(
            runCatching {
                val arr = product.json.optJSONArray("materials") ?: org.json.JSONArray()
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    o.s("name") to o.optDouble("price", 0.0)
                }
            }.getOrDefault(emptyList())
        )
    }
    var typeName by remember { mutableStateOf("") }
    var typePrice by remember { mutableStateOf("") }
    var typeBusy by remember { mutableStateOf(false) }
    var typeErr by remember { mutableStateOf<String?>(null) }

    fun saveTypes(list: List<Pair<String, Double>>) {
        val acc = store?.access
        if (acc.isNullOrBlank()) { typeErr = "مفيش جلسة — سجّلي دخول تاني"; return }
        typeBusy = true
        typeErr = null
        scope.launch {
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    val arr = org.json.JSONArray()
                    list.forEach { (n, pr) -> arr.put(JSONObject().put("name", n).put("price", pr)) }
                    Supabase.patchProduct(acc, product.id, JSONObject().put("materials", arr))
                }
            }
            typeBusy = false
            res.onSuccess { types = list }.onFailure { e -> typeErr = e.message }
        }
    }

    fun duplicateProduct() {
        val acc = store?.access
        if (acc.isNullOrBlank()) { Toast.makeText(ctx, "مفيش جلسة", Toast.LENGTH_SHORT).show(); return }
        dupBusy = true
        scope.launch {
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    val body = JSONObject()
                    body.put("id", "new-" + System.currentTimeMillis())
                    body.put("title", (name.trim().ifBlank { product.name }) + " (نسخة)")
                    body.put("title_en", product.json.s("title_en"))
                    body.put("price", priceText.toDoubleOrNull() ?: product.price)
                    body.put("note", desc)
                    body.put("category", if (category.isBlank()) JSONObject.NULL else category)
                    body.put("photo_src", product.json.s("photo_src"))
                    body.put("photo_url", product.json.opt("photo_url") ?: org.json.JSONArray())
                    body.put("materials", product.json.opt("materials") ?: org.json.JSONArray())
                    body.put("hidden", true)
                    body.put("sort", product.json.optInt("sort", 99))
                    body.put("created_at", nowIso())
                    body.put("updated_at", nowIso())
                    Supabase.insertProduct(acc, body)
                }
            }
            dupBusy = false
            res.onSuccess {
                Toast.makeText(ctx, "اتعملت نسخة مخفية — عدّليها بعدين تظهر", Toast.LENGTH_LONG).show()
                onBack()
            }.onFailure { e -> Toast.makeText(ctx, e.message ?: "التكرار فشل", Toast.LENGTH_LONG).show() }
        }
    }

    fun hideProduct() {
        val acc = store?.access
        if (acc.isNullOrBlank()) { Toast.makeText(ctx, "مفيش جلسة", Toast.LENGTH_SHORT).show(); return }
        scope.launch {
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    Supabase.patchProduct(acc, product.id, JSONObject().put("hidden", true))
                }
            }
            res.onSuccess {
                visible = false
                Toast.makeText(ctx, "اتشال من المتجر — مش متمسوح، ترجعيه من «ظاهر في المتجر»", Toast.LENGTH_LONG).show()
            }.onFailure { e -> Toast.makeText(ctx, e.message ?: "مش اتشال", Toast.LENGTH_LONG).show() }
        }
    }

    val dirty = name != product.name ||
        priceText != (if (product.price > 0) trimNum(product.price) else "") ||
        trackStock != (product.stock >= 0) ||
        stock != (if (product.stock >= 0) product.stock else 0) ||
        desc != product.json.s("note") ||
        costDirty ||
        category != product.category ||
        visible == product.hidden

    val valid = name.isNotBlank() && (priceText.isBlank() || (priceText.toDoubleOrNull() ?: 0.0) > 0)

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 92.dp)
        ) {
            Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleButton(Icons.Filled.ArrowBack, onClick = onBack)
                Spacer(Modifier.width(12.dp))
                Text("تعديل منتج", color = Text1, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Box {
                    CircleButton(Icons.Filled.MoreVert, onClick = { menuOpen = true })
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("تكرار المنتج", color = Text1) },
                            enabled = !dupBusy,
                            onClick = { menuOpen = false; duplicateProduct() }
                        )
                        DropdownMenuItem(
                            text = { Text("حذف المنتج من المتجر", color = StLateFg) },
                            onClick = { menuOpen = false; confirmHide = true }
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Surface2),
                contentAlignment = Alignment.Center
            ) {
                if (product.photo.isBlank()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Outlined.Image, null, tint = Text3, modifier = Modifier.size(40.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("ضيفي صورة المنتج", color = Text2, fontSize = 14.sp)
                    }
                } else {
                    AsyncImage(
                        model = photoUrl, contentDescription = null,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                    )
                }
                Row(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                        .height(40.dp)
                        .clip(CircleShape)
                        .background(Surface)
                        .clickable(enabled = !photoBusy) { pickPhoto.launch("image/*") }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.PhotoCamera, null, tint = Text1, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("غيّري الصورة", color = Text1, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(Surface2)
                        .border(2.dp, Accent, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) { Text(product.name.take(1), color = Accent, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                Box(
                    Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(Surface)
                        .border(1.dp, Border, RoundedCornerShape(14.dp))
                        .clickable(enabled = !photoBusy) { pickPhoto.launch("image/*") },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Add, null, tint = Text3, modifier = Modifier.size(20.dp))
                        Text(if (photoBusy) "بترفع…" else "ضيفي", color = Text3, fontSize = 10.sp)
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            SectionTitle("البيانات الأساسية")
            Spacer(Modifier.height(8.dp))
            AppCard(Modifier.fillMaxWidth()) {
                FieldLabel("اسم المنتج")
                Spacer(Modifier.height(6.dp))
                TextFieldBox(name, { name = it }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
                FieldLabel("التصنيف")
                Spacer(Modifier.height(6.dp))
                Box {
                    Row(
                        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp)).background(Surface)
                            .border(1.dp, Border, RoundedCornerShape(14.dp))
                            .clickable { catMenu = true }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (category.isBlank()) "بدون تصنيف" else categoryLabel(category, categories),
                            color = Text1, fontSize = 15.sp, modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Filled.KeyboardArrowDown, null, tint = Text3, modifier = Modifier.size(22.dp))
                    }
                    androidx.compose.material3.DropdownMenu(
                        expanded = catMenu,
                        onDismissRequest = { catMenu = false }
                    ) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("بدون تصنيف", color = Text1, fontSize = 14.sp) },
                            onClick = { category = ""; catMenu = false }
                        )
                        categories.forEach { (value, label) ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(label, color = Text1, fontSize = 14.sp) },
                                onClick = { category = value; catMenu = false }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                FieldLabel("الوصف")
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 112.dp).clip(RoundedCornerShape(14.dp))
                        .background(Surface).border(1.dp, Border, RoundedCornerShape(14.dp)).padding(12.dp)
                ) {
                    if (desc.isEmpty()) Text("اكتبي وصف قصير للمنتج", color = Text3, fontSize = 15.sp)
                    BasicTextField(
                        value = desc, onValueChange = { desc = it },
                        textStyle = TextStyle(color = Text1, fontSize = 15.sp),
                        cursorBrush = SolidColor(Accent),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 88.dp)
                    )
                }
                Text("${desc.length} حرف", color = Text3, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }

            Spacer(Modifier.height(20.dp))
            SectionTitle("السعر والمخزون")
            Spacer(Modifier.height(8.dp))
            AppCard(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        FieldLabel("سعر البيع")
                        Spacer(Modifier.height(6.dp))
                        MoneyField(priceText, { priceText = it.filter { c -> c.isDigit() || c == '.' } }, priceError != null)
                        priceError?.let {
                            Spacer(Modifier.height(4.dp))
                            Text(it, color = StLateFg, fontSize = 12.sp)
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        FieldLabel("السعر قبل الخصم (اختياري)")
                        Spacer(Modifier.height(6.dp))
                        MoneyField(oldPriceText, { oldPriceText = it.filter { c -> c.isDigit() || c == '.' } }, false)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Column(Modifier.fillMaxWidth()) {
                    FieldLabel("سعر الجملة (تكلفة القطعة)")
                    Spacer(Modifier.height(6.dp))
                    MoneyField(
                        costText,
                        { v -> costText = v.filter { c -> c.isDigit() || c == '.' }; costDirty = true },
                        false
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FieldLabel("أتابع المخزون")
                            Spacer(Modifier.width(6.dp))
                            androidx.compose.material3.Switch(
                                checked = trackStock,
                                onCheckedChange = { trackStock = it },
                                modifier = Modifier.height(24.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp)).background(Surface)
                                .border(1.dp, Border, RoundedCornerShape(14.dp)).padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Remove, null, tint = if (trackStock) Text2 else Text3,
                                modifier = Modifier.size(20.dp).clickable { if (trackStock && stock > 0) stock-- }
                            )
                            Text(
                                if (trackStock) "$stock" else "—",
                                color = if (trackStock) Text1 else Text3, fontSize = 15.sp,
                                modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Icon(
                                Icons.Filled.Add, null, tint = if (trackStock) Text2 else Text3,
                                modifier = Modifier.size(20.dp).clickable { if (trackStock) stock++ }
                            )
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        FieldLabel("تنبيه لما يوصل")
                        Spacer(Modifier.height(6.dp))
                        Row(
                            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp)).background(Surface)
                                .border(1.dp, Border, RoundedCornerShape(14.dp)).padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Remove, null, tint = Text2, modifier = Modifier.size(20.dp).clickable { if (lowAlert > 0) lowAlert-- })
                            Text("$lowAlert", color = Text1, fontSize = 15.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            Icon(Icons.Filled.Add, null, tint = Text2, modifier = Modifier.size(20.dp).clickable { lowAlert++ })
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Divider))
                Spacer(Modifier.height(12.dp))
            }

            Spacer(Modifier.height(20.dp))
            AppCard(Modifier.fillMaxWidth()) {
                Text("أنواع المنتج", color = Text1, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text("زي اللون أو المقاس، ولكل نوع سعر — بيتحفظ على طول", color = Text2, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                types.forEachIndexed { idx, t ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(t.first, color = Text1, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                        Text("${t.second.toInt()} ج.م", color = Text2, fontSize = 13.sp)
                        TextButton(
                            enabled = !typeBusy,
                            onClick = { saveTypes(types.filterIndexed { i, _ -> i != idx }) }
                        ) { Text("شيل", color = StLateFg, fontSize = 12.sp) }
                    }
                }
                if (types.isEmpty()) {
                    Text("مفيش أنواع — المنتج نوع واحد بسعر واحد", color = Text3, fontSize = 12.sp)
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.OutlinedTextField(
                        typeName, { typeName = it }, label = { Text("اسم النوع") },
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    androidx.compose.material3.OutlinedTextField(
                        typePrice, { typePrice = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("السعر") }, singleLine = true, modifier = Modifier.width(96.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        enabled = !typeBusy && typeName.isNotBlank() && (typePrice.toDoubleOrNull() ?: -1.0) >= 0,
                        onClick = {
                            val pr = typePrice.toDoubleOrNull() ?: 0.0
                            saveTypes(types + (typeName.trim() to pr))
                            typeName = ""
                            typePrice = ""
                        }
                    ) { Text(if (typeBusy) "بيحفظ…" else "ضيف النوع", color = Accent) }
                    typeErr?.let {
                        Spacer(Modifier.width(8.dp))
                        Text(it, color = StLateFg, fontSize = 11.5.sp, lineHeight = 16.sp)
                    }
                }
            }

            if (confirmHide) {
                HideProductDialog(
                    onConfirm = { confirmHide = false; hideProduct() },
                    onDismiss = { confirmHide = false }
                )
            }

            Spacer(Modifier.height(20.dp))
            AppCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("ظاهر في المتجر", color = Text1, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text("العميلات يقدروا يشوفوه ويطلبوه", color = Text2, fontSize = 13.sp)
                    }
                    Switch(
                        checked = visible, onCheckedChange = { visible = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White, checkedTrackColor = Accent,
                            uncheckedThumbColor = Color.White, uncheckedTrackColor = Border
                        )
                    )
                }
                if (visible && (priceText.isBlank() || product.photo.isBlank())) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PeachSoft).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.WarningAmber, null, tint = Peach, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "المنتج مش هيظهر للعميلات لحد ما تضيفي السعر والصورة",
                            color = Text1, fontSize = 13.sp
                        )
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().background(Surface).navigationBarsPadding().padding(16.dp)
        ) {
            PrimaryButton(
                if (saving) "بيتحفظ…" else "حفظ التعديلات",
                onClick = {
                    if (priceText.isNotBlank() && (priceText.toDoubleOrNull() ?: 0.0) <= 0.0) {
                        priceError = "اكتبي سعر أكبر من صفر"
                        return@PrimaryButton
                    }
                    priceError = null
                    if (store == null) return@PrimaryButton
                    saving = true
                    scope.launch {
                        try {
                            val body = JSONObject()
                            body.put("title", name.trim())
                            body.put("price", if (priceText.isBlank()) JSONObject.NULL else priceText.toDouble())
                            body.put("stock_qty", if (trackStock) stock else JSONObject.NULL)
                            body.put("old_price", if (oldPriceText.isBlank()) JSONObject.NULL else oldPriceText.toDouble())
                            body.put("low_stock_alert", lowAlert)
                            body.put("hidden", !visible)
                            body.put("note", desc)
                            body.put("category", if (category.isBlank()) JSONObject.NULL else category)
                            body.put("updated_at", nowIso())
                            withContext(Dispatchers.IO) {
                                val acc = store.access ?: throw RuntimeException("مفيش جلسة")
                                Supabase.patchProduct(acc, product.id, body)
                            }
                            onSaved(
                                product.copy(
                                    name = name.trim(),
                                    price = priceText.toDoubleOrNull() ?: 0.0,
                                    stock = if (trackStock) stock else -1,
                                    category = category,
                                    hidden = !visible
                                )
                            )
                            // N-57: حفظ التكلفة في try منفصل — فشلها ميبوّظش حفظ المنتج
                            if (costDirty) {
                                val costOk = runCatching {
                                    withContext(Dispatchers.IO) {
                                        val acc2 = store.access ?: throw RuntimeException("مفيش جلسة")
                                        Supabase.setCost(acc2, product.id, costText.toDoubleOrNull())
                                    }
                                }.isSuccess
                                Toast.makeText(
                                    ctx,
                                    if (costOk) "اتحفظت التعديلات" else "المنتج اتحفظ بس سعر الجملة لأ",
                                    Toast.LENGTH_LONG
                                ).show()
                            } else {
                                Toast.makeText(ctx, "اتحفظت التعديلات", Toast.LENGTH_SHORT).show()
                            }
                            onBack()
                        } catch (e: Exception) {
                            Toast.makeText(ctx, "ما اتحفظش، جربي تاني", Toast.LENGTH_SHORT).show()
                        } finally {
                            saving = false
                        }
                    }
                },
                enabled = dirty && valid && !saving,
                modifier = Modifier.fillMaxWidth(),
                height = 54.dp
            )
        }
    }
}

private fun trimNum(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()

private fun categoryLabel(raw: String, table: List<Pair<String, String>> = emptyList()): String {
    table.firstOrNull { it.first.equals(raw, true) }?.let { return it.second }
    return when (raw.lowercase()) {
    "boxes" -> "علب"
    "bracelets" -> "إسوارات"
    "necklaces" -> "سلاسل"
    "rings" -> "خواتم"
    "earrings" -> "حلقان"
    "bags" -> "شنط"
    "scarves" -> "طرح"
        "" -> "بدون تصنيف"
        else -> raw
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, color = Text2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun TextFieldBox(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.height(56.dp).clip(RoundedCornerShape(14.dp)).background(Surface)
            .border(1.dp, Border, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        BasicTextField(
            value = value, onValueChange = onChange, singleLine = true,
            textStyle = TextStyle(color = Text1, fontSize = 15.sp),
            cursorBrush = SolidColor(Accent),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun MoneyField(value: String, onChange: (String) -> Unit, error: Boolean) {
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp)).background(Surface)
            .border(1.dp, if (error) StLateFg else Border, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f)) {
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = TextStyle(color = Text1, fontSize = 15.sp),
                cursorBrush = SolidColor(Accent),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Text("ج.م", color = Text2, fontSize = 13.sp)
    }
}

/** تأكيد حذف المنتج — الحذف إخفاء بس، ومكتوب ده في نص التأكيد. */
@Composable
internal fun HideProductDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AppCard(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text("تحذفي المنتج من المتجر؟", color = Text1, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(
            "هيتشال من المتجر على طول، ومش هيتمسح من الداتابيز. " +
                "ترجعيه في أي وقت بمفتاح «ظاهر في المتجر».",
            color = Text2, fontSize = 13.sp, lineHeight = 19.sp
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            androidx.compose.material3.Button(onClick = onConfirm) {
                Text("أيوه، شيله", color = Color.White, fontSize = 14.sp)
            }
            TextButton(onClick = onDismiss) { Text("لأ", color = Text2) }
        }
    }
}
