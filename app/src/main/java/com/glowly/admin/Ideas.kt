package com.glowly.admin

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val ideaStatuses = listOf(
    "new" to "جديدة",
    "working" to "شغال عليها",
    "done" to "خلصت"
)

private fun statusAr(s: String): String = ideaStatuses.firstOrNull { it.first == s }?.second ?: s

/** تاب الأفكار — كل حاجة من الجدول مباشرة: مفيش صف بيظهر غير لما السيرفر يرجّعه. */
@Composable
fun IdeasScreen(store: SessionStore?, preview: List<JSONObject>? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<JSONObject>>(preview ?: emptyList()) }
    var loading by remember { mutableStateOf(preview == null) }
    var error by remember { mutableStateOf("") }
    var banner by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    var reload by remember { mutableStateOf(0) }
    var addOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<JSONObject?>(null) }
    var deleting by remember { mutableStateOf<JSONObject?>(null) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(reload, store?.access) {
        if (preview != null) { loading = false; return@LaunchedEffect }
        val acc = store?.access
        if (acc.isNullOrBlank()) { loading = false; return@LaunchedEffect }
        loading = true
        error = ""
        val res = withContext(Dispatchers.IO) { runCatching { Supabase.ideas(acc) } }
        loading = false
        res.fold(
            onSuccess = { arr -> rows = (0 until arr.length()).map { arr.getJSONObject(it) } },
            onFailure = { e -> error = e.message ?: "قراءة الأفكار فشلت" }
        )
    }

    val shown = if (filter == "all") rows else rows.filter { it.optString("status", "new") == filter }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 120.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("أفكاري", color = Text1, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (rows.isEmpty()) "لسه مفيش أفكار" else "${rows.size} فكرة",
                            color = Text2, fontSize = 13.sp
                        )
                    }
                    Box(
                        Modifier.size(46.dp).clip(CircleShape).background(Accent).clickable { addOpen = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Add, "فكرة جديدة", tint = OnAccent, modifier = Modifier.size(24.dp))
                    }
                }
            }
            item { Spacer(Modifier.height(14.dp)) }
            item {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip("الكل", filter == "all") { filter = "all" }
                    ideaStatuses.forEach { (key, label) ->
                        FilterChip(label, filter == key) { filter = key }
                    }
                }
            }
            if (banner.isNotBlank()) {
                item { Spacer(Modifier.height(12.dp)) }
                item {
                    Text(
                        banner, color = StLateFg, fontSize = 12.5.sp, lineHeight = 19.sp,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(StLateBg).padding(12.dp)
                    )
                }
            }
            if (error.isNotBlank()) {
                item { Spacer(Modifier.height(12.dp)) }
                item {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StLateBg).padding(14.dp)
                    ) {
                        Text("مش قادر أقرا الأفكار", color = StLateFg, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(error, color = StLateFg, fontSize = 12.sp, lineHeight = 18.sp)
                        Spacer(Modifier.height(8.dp))
                        SecondaryButton("جربي تاني", { reload++ }, Modifier.fillMaxWidth(), height = 42.dp)
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
            if (loading && rows.isEmpty()) {
                item { Text("بيحمّل…", color = Text2, fontSize = 13.sp, modifier = Modifier.fillMaxWidth()) }
            } else if (!loading && rows.isEmpty() && error.isBlank()) {
                item {
                    AppCard(Modifier.fillMaxWidth()) {
                        Text("مفيش أفكار لسه", color = Text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text("اكتبي أي فكرة منتج أو عرض بيخطرلك، وهتلاقيها هنا.", color = Text2, fontSize = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        PrimaryButton("اكتبي أول فكرة", { addOpen = true }, Modifier.fillMaxWidth(), height = 46.dp)
                    }
                }
            } else if (shown.isEmpty()) {
                item { Text("مفيش أفكار بالحالة دي", color = Text2, fontSize = 13.sp) }
            }
            items(shown.size) { i ->
                val row = shown[i]
                val id = row.optString("id", "")
                val status = row.optString("status", "new")
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Surface)
                        .border(1.dp, Border, RoundedCornerShape(20.dp))
                        .padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            row.optString("title", "بدون عنوان"), color = Text1, fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        StatusPill(statusAr(status), Text1, Accent.copy(alpha = 0.16f), height = 26.dp)
                    }
                    val body = row.optString("body", "")
                    if (body.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(body, color = Text2, fontSize = 13.sp, lineHeight = 20.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ideaStatuses.forEach { (key, label) ->
                            val on = status == key
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (on) Accent.copy(alpha = 0.18f) else Surface2)
                                    .clickable(enabled = !on && !saving) {
                                        val acc = store?.access ?: return@clickable
                                        saving = true
                                        scope.launch {
                                            val res = withContext(Dispatchers.IO) {
                                                runCatching { Supabase.patchIdea(acc, id, JSONObject().put("status", key)) }
                                            }
                                            saving = false
                                            res.fold(
                                                onSuccess = { fresh ->
                                                    rows = rows.map { if (it.optString("id") == id) fresh else it }
                                                    banner = ""
                                                },
                                                onFailure = { e -> banner = e.message ?: "تعديل الحالة فشل" }
                                            )
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(label, color = if (on) Text1 else Text2, fontSize = 11.5.sp)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.size(34.dp).clip(CircleShape).background(Surface2).clickable { editing = row },
                            contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Edit, "تعديل", tint = Text2, modifier = Modifier.size(17.dp))
                        }
                        Box(Modifier.size(34.dp).clip(CircleShape).background(Surface2).clickable { deleting = row },
                            contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Delete, "حذف", tint = StLateFg, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        }
    }

    if (addOpen) {
        IdeaDialog(
            title = "فكرة جديدة", initialTitle = "", initialBody = "",
            saving = saving,
            onDismiss = { if (!saving) addOpen = false },
            onSave = { t, b ->
                val acc = store?.access
                if (acc.isNullOrBlank()) { banner = "مفيش جلسة مسجّلة — سجّلي دخول تاني"; return@IdeaDialog }
                saving = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) { runCatching { Supabase.insertIdea(acc, t, b) } }
                    saving = false
                    res.fold(
                        onSuccess = { fresh ->
                            rows = listOf(fresh) + rows
                            banner = ""
                            addOpen = false
                            Toast.makeText(ctx, "اتحفظت", Toast.LENGTH_SHORT).show()
                        },
                        onFailure = { e -> banner = e.message ?: "حفظ الفكرة فشل" }
                    )
                }
            }
        )
    }

    editing?.let { row ->
        IdeaDialog(
            title = "تعديل الفكرة",
            initialTitle = row.optString("title", ""),
            initialBody = row.optString("body", ""),
            saving = saving,
            onDismiss = { if (!saving) editing = null },
            onSave = { t, b ->
                val acc = store?.access
                val id = row.optString("id", "")
                if (acc.isNullOrBlank()) { banner = "مفيش جلسة مسجّلة — سجّلي دخول تاني"; return@IdeaDialog }
                saving = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            Supabase.patchIdea(acc, id, JSONObject().put("title", t).put("body", b))
                        }
                    }
                    saving = false
                    res.fold(
                        onSuccess = { fresh ->
                            rows = rows.map { if (it.optString("id") == id) fresh else it }
                            banner = ""
                            editing = null
                        },
                        onFailure = { e -> banner = e.message ?: "تعديل الفكرة فشل" }
                    )
                }
            }
        )
    }

    deleting?.let { row ->
        val id = row.optString("id", "")
        androidx.compose.ui.window.Dialog(onDismissRequest = { if (!saving) deleting = null }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Surface).padding(18.dp)) {
                Text("تحذفي الفكرة؟", color = Text1, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(row.optString("title", ""), color = Text2, fontSize = 13.sp)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("سيبها", { deleting = null }, Modifier.weight(1f), height = 44.dp)
                    PrimaryButton(
                        if (saving) "بيتمسح…" else "امسحيها",
                        {
                            val acc = store?.access
                            if (acc.isNullOrBlank()) { banner = "مفيش جلسة مسجّلة"; return@PrimaryButton }
                            saving = true
                            scope.launch {
                                val res = withContext(Dispatchers.IO) { runCatching { Supabase.deleteIdea(acc, id) } }
                                saving = false
                                res.fold(
                                    onSuccess = {
                                        rows = rows.filterNot { it.optString("id") == id }
                                        banner = ""
                                        deleting = null
                                    },
                                    onFailure = { e -> banner = e.message ?: "الحذف فشل" }
                                )
                            }
                        },
                        Modifier.weight(1f), enabled = !saving, height = 44.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun IdeaDialog(
    title: String,
    initialTitle: String,
    initialBody: String,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var t by remember { mutableStateOf(initialTitle) }
    var b by remember { mutableStateOf(initialBody) }
    var err by remember { mutableStateOf("") }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Surface).padding(18.dp)) {
            Text(title, color = Text1, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = t, onValueChange = { t = it },
                label = { Text("عنوان الفكرة", color = Text2, fontSize = 12.sp) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                colors = TextFieldDefaults.colors(
                    focusedTextColor = Text1, unfocusedTextColor = Text1,
                    focusedContainerColor = Surface, unfocusedContainerColor = Surface,
                    cursorColor = Accent, focusedIndicatorColor = Accent, unfocusedIndicatorColor = Border
                )
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = b, onValueChange = { b = it },
                label = { Text("التفاصيل (اختياري)", color = Text2, fontSize = 12.sp) },
                minLines = 3, modifier = Modifier.fillMaxWidth(),
                colors = TextFieldDefaults.colors(
                    focusedTextColor = Text1, unfocusedTextColor = Text1,
                    focusedContainerColor = Surface, unfocusedContainerColor = Surface,
                    cursorColor = Accent, focusedIndicatorColor = Accent, unfocusedIndicatorColor = Border
                )
            )
            if (err.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(err, color = StLateFg, fontSize = 12.sp)
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("إلغاء", onDismiss, Modifier.weight(1f), height = 44.dp)
                PrimaryButton(
                    if (saving) "بيتحفظ…" else "حفظ",
                    {
                        if (t.isBlank()) { err = "العنوان مطلوب"; return@PrimaryButton }
                        onSave(t.trim(), b.trim())
                    },
                    Modifier.weight(1f), enabled = !saving, height = 44.dp
                )
            }
        }
    }
}
