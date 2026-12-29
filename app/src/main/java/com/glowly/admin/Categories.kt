package com.glowly.admin

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * الأقسام: قراءة حقيقية من glowly_categories، وتعديل/إضافة بكتابة على نفس الجدول.
 * مفيش تحديث متفائل: الصف بيتغير بعد ما السيرفر يرجّعه.
 */
@Composable
fun CategoriesScreen(store: SessionStore, products: List<ProductRow>, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<JSONObject?>(null) }
    var adding by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }

    fun reload() {
        loading = true
        MainScope().launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val acc = store.access ?: throw RuntimeException("مفيش جلسة")
                    Supabase.categoriesFull(acc)
                }
            }.onSuccess { arr ->
                rows = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
                error = null
            }.onFailure { error = it.message }
            loading = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    val counts = remember(products, rows) {
        products.groupingBy { p ->
            p.json.s("category").ifBlank { p.json.s("type") }
        }.eachCount()
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 104.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("رجوع", color = Text2, fontSize = 13.sp) }
                Spacer(Modifier.width(8.dp))
                Text("الأقسام", color = Text1, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { adding = true }) { Text("ضيفي قسم", color = Accent, fontSize = 13.sp) }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "من جدول المتجر glowly_categories — التعديل هنا بيظهر على السايت.",
                color = Text3, fontSize = 12.sp, lineHeight = 18.sp
            )
            note?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = Accent, fontSize = 12.5.sp)
            }
            error?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = StLateFg, fontSize = 12.5.sp, lineHeight = 18.sp)
            }
            Spacer(Modifier.height(12.dp))
        }

        if (loading && rows.isEmpty()) {
            item { Text("بنقرا الأقسام…", color = Text2, fontSize = 13.sp) }
        }

        items(rows) { c ->
            val id = c.s("id")
            val title = c.s("title").ifBlank { id }
            val sort = c.optInt("sort", 0)
            val n = counts[id] ?: 0
            AppCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), onClick = { editing = c }) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "$id · ترتيب $sort · $n منتج",
                            color = Text3, fontSize = 11.5.sp
                        )
                        val en = c.s("title_en")
                        if (en.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(en, color = Faint, fontSize = 11.sp)
                        }
                    }
                    Text("تعديل", color = Accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            Text(
                "الإخفاء بدل الحذف: جدول الأقسام مفيهوش عمود hidden، فالإخفاء محتاج تعديل على السايت الأول — مش هعمل حذف نهائي من غير موافقة.",
                color = Text3, fontSize = 11.5.sp, lineHeight = 17.sp
            )
        }
    }

    editing?.let { c ->
        CategoryDialog(
            title = "تعديل قسم",
            initialId = c.s("id"),
            initialTitle = c.s("title"),
            initialEn = c.s("title_en"),
            initialNote = c.s("note"),
            initialSort = c.optInt("sort", 0).toString(),
            idEditable = false,
            onDismiss = { editing = null },
            onSave = { id, t, en, nt, sort ->
                MainScope().launch {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            val acc = store.access ?: throw RuntimeException("مفيش جلسة")
                            val body = JSONObject().apply {
                                put("title", t)
                                put("title_en", en)
                                put("note", nt)
                                put("sort", sort.toIntOrNull() ?: 0)
                                put("updated_at", nowIso())
                            }
                            Supabase.patchCategory(acc, id, body)
                        }
                    }.onSuccess { saved ->
                        rows = rows.map { if (it.s("id") == id) saved else it }
                        note = "اتحفظ — السيرفر رجّع: ${saved.s("title")}"
                        editing = null
                    }.onFailure {
                        note = it.message
                        editing = null
                    }
                }
            }
        )
    }

    if (adding) {
        CategoryDialog(
            title = "قسم جديد",
            initialId = "",
            initialTitle = "",
            initialEn = "",
            initialNote = "",
            initialSort = ((rows.maxOfOrNull { it.optInt("sort", 0) } ?: 0) + 1).toString(),
            idEditable = true,
            onDismiss = { adding = false },
            onSave = { id, t, en, nt, sort ->
                MainScope().launch {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            val acc = store.access ?: throw RuntimeException("مفيش جلسة")
                            val body = JSONObject().apply {
                                put("id", id)
                                put("title", t)
                                put("title_en", en)
                                put("note", nt)
                                put("sort", sort.toIntOrNull() ?: 0)
                                put("updated_at", nowIso())
                            }
                            Supabase.addCategory(acc, body)
                        }
                    }.onSuccess { saved ->
                        rows = rows + saved
                        note = "اتضاف — ${saved.s("title")}"
                        adding = false
                    }.onFailure {
                        note = it.message
                        adding = false
                    }
                }
            }
        )
    }
}

@Composable
private fun CategoryDialog(
    title: String,
    initialId: String,
    initialTitle: String,
    initialEn: String,
    initialNote: String,
    initialSort: String,
    idEditable: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String) -> Unit
) {
    var id by remember { mutableStateOf(initialId) }
    var t by remember { mutableStateOf(initialTitle) }
    var en by remember { mutableStateOf(initialEn) }
    var nt by remember { mutableStateOf(initialNote) }
    var sort by remember { mutableStateOf(initialSort) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, color = Text1, fontSize = 16.sp) },
        text = {
            Column {
                if (idEditable) {
                    OutlinedTextField(
                        value = id, onValueChange = { id = it.trim() },
                        label = { Text("المعرّف (إنجليزي، زي necklaces)") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = t, onValueChange = { t = it },
                    label = { Text("الاسم بالعربي") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = en, onValueChange = { en = it },
                    label = { Text("الاسم بالإنجليزي") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = nt, onValueChange = { nt = it },
                    label = { Text("ملاحظة") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = sort, onValueChange = { sort = it.filter { ch -> ch.isDigit() } },
                    label = { Text("الترتيب") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = t.isNotBlank() && (!idEditable || id.isNotBlank()),
                onClick = { onSave(id, t, blankToDash(nt), en, sort) }
            ) { Text("حفظ", color = Accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = Text2) } }
    )
}

private fun blankToDash(s: String): String = s
