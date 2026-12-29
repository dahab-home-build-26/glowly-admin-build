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

/** شاشة «منتج جديد» — نفس حقول ميوز: الاسم، السعر، القسم، الألوان، الوصف، ظاهر في السايت. */
@Composable
fun AddProductScreen(
    store: SessionStore?,
    categories: List<Pair<String, String>> = emptyList(),
    onBack: () -> Unit,
    onSaved: (ProductRow) -> Unit
) {
    androidx.activity.compose.BackHandler { onBack() }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var colors by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().background(Bg)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp)
        ) {
            Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleButton(Icons.Filled.ArrowBack, onClick = onBack, size = 48.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("منتج جديد", color = Text1, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("زوديه لمنتجات جلوي", color = Text2, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(12.dp))

            AppCard(Modifier.fillMaxWidth()) {
                Field("الاسم", name, "اسم المنتج") { name = it }
                Spacer(Modifier.height(12.dp))
                Field("السعر (ج.م)", priceText, "من غير سعر", KeyboardType.Decimal) { v ->
                    priceText = v.filter { c -> c.isDigit() || c == '.' }
                }
                Spacer(Modifier.height(12.dp))
                Field("القسم", category, "أطقم، سلاسل…") { category = it }
                if (categories.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        categories.take(3).forEach { (_, label) ->
                            FilterChip(label, category == label) { category = label }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Field("الألوان المتاحة (بفاصلة)", colors, "دهبي، فيروزي، أحمر") { colors = it }
                Spacer(Modifier.height(12.dp))
                Field("الوصف", desc, "وصف صغير للمنتج", lines = 3) { desc = it }
            }

            Spacer(Modifier.height(16.dp))
            AppCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(AccentSoft), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Icon(MuseIcons.gem, null, tint = Accent, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("ظاهر في السايت", color = Text1, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text("العميلات بيشوفوه ويقدروا يطلبوه", color = Text2, fontSize = 12.sp)
                    }
                    Switch(
                        checked = visible,
                        onCheckedChange = { visible = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Accent,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = Border
                        )
                    )
                }
            }

            if (error != null) {
                Spacer(Modifier.height(12.dp))
                Text(error!!, color = StLateFg, fontSize = 13.sp)
            }
        }

        Row(Modifier.fillMaxWidth().background(Surface).navigationBarsPadding().padding(16.dp)) {
            PrimaryButton(
                if (saving) "بيتحفظ…" else "حفظ المنتج",
                onClick = {
                    if (name.trim().isBlank()) { error = "الاسم مطلوب"; return@PrimaryButton }
                    if (store == null) { error = "مفيش جلسة"; return@PrimaryButton }
                    error = null
                    saving = true
                    scope.launch {
                        try {
                            val body = JSONObject()
                            body.put("title", name.trim())
                            body.put("price", priceText.toDoubleOrNull() ?: JSONObject.NULL)
                            body.put("category", if (category.isBlank()) JSONObject.NULL else category.trim())
                            body.put("note", desc.trim())
                            body.put("hidden", !visible)
                            val colorList = colors.split(",", "،").map { it.trim() }.filter { it.isNotBlank() }
                            if (colorList.isNotEmpty()) {
                                val arr = JSONArray()
                                colorList.forEach { arr.put(it) }
                                body.put("colors", arr)
                            }
                            val created = withContext(Dispatchers.IO) {
                                val acc = store.access ?: throw RuntimeException("مفيش جلسة")
                                Supabase.insertProduct(acc, body)
                            }
                            val row = parseProducts(JSONArray().put(created)).firstOrNull()
                            if (row != null) {
                                onSaved(row)
                            } else {
                                error = "اتحفظ بس مش قادرين نقراه — حدّثي القايمة"
                            }
                        } catch (e: Exception) {
                            error = "مش قادرين نحفظ: " + (e.message ?: "")
                        } finally {
                            saving = false
                        }
                    }
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    placeholder: String,
    keyboard: KeyboardType = KeyboardType.Text,
    lines: Int = 1,
    onChange: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, color = Text2, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier.fillMaxWidth()
                .heightIn(min = if (lines > 1) 88.dp else 52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Surface)
                .border(1.dp, Border, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            if (value.isEmpty()) Text(placeholder, color = Text3, fontSize = 14.sp)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                textStyle = TextStyle(color = Text1, fontSize = 14.sp),
                cursorBrush = SolidColor(Accent),
                maxLines = if (lines > 1) lines else 1,
                keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
