package com.glowly.admin

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** المظهر: وضع ليلي/نهاري + لون أساسي + حجم الخط — بيتحفظ على الجهاز. */
@Composable
fun AppearanceScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val ctx = LocalContext.current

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
                        Text("المظهر", color = Text1, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("الوضع واللون وحجم الخط", color = Text2, fontSize = 13.sp)
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
            item { SectionTitle("الوضع") }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ModeTile("نهاري", !Pal.dark, Modifier.weight(1f)) {
                            Pal.dark = false; Prefs.setDark(ctx, false)
                        }
                        ModeTile("ليلي", Pal.dark, Modifier.weight(1f)) {
                            Pal.dark = true; Prefs.setDark(ctx, true)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
            item { SectionTitle("اللون الأساسي") }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        AccentOptions.forEachIndexed { i, (value, name) ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(Color(value))
                                        .border(
                                            width = if (Pal.accent == i) 3.dp else 1.dp,
                                            color = if (Pal.accent == i) Text1 else Border,
                                            shape = CircleShape
                                        )
                                        .clickable { Pal.accent = i; Prefs.setAccent(ctx, i) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (Pal.accent == i) {
                                        Text("✓", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(name, color = if (Pal.accent == i) Text1 else Text2, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
            item { SectionTitle("حجم الخط") }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(0.9f to "صغير", 1f to "عادي", 1.15f to "كبير").forEach { (v, label) ->
                            Box(Modifier.weight(1f)) {
                                ModeTile(label, kotlin.math.abs(Pal.fontScale - v) < 0.01f, Modifier.fillMaxWidth()) {
                                    Pal.fontScale = v; Prefs.setFontScale(ctx, v)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "ده شكل الخط عندك دلوقتي — «جلوي» بتقرا كده",
                        color = Text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("أوردر جديد · ٣٨٤ ج.م · تم الشحن", color = Text2, fontSize = 13.sp)
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
            item {
                Text(
                    "الاختيار بيتحفظ على جهازك ويفضل زي ما هو لما تفتحي التطبيق تاني.",
                    color = Text2, fontSize = 12.sp, lineHeight = 20.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ModeTile(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) Accent.copy(alpha = 0.14f) else Surface)
            .border(1.dp, if (selected) Accent else Border, RoundedCornerShape(16.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) Text1 else Text2, fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

private data class Faq(val q: String, val a: String)

private val faqs = listOf(
    Faq(
        "إزاي أضيف أوردر جديد؟",
        "من تاب «الأوردرات» دوسي على الزرار الدائري تحت، اكتبي اسم العميلة ورقمها، ضيفي المنتجات، وبعدين احفظي. الأوردر بيظهر في القايمة بعد ما السيرفر يرجع الصف فعلًا."
    ),
    Faq(
        "إزاي أعدّل حالة أوردر؟",
        "افتحي الأوردر، من تحت فيه شرايط الحالة (جديد · تم الشحن · خلص · متأخر). دوسي على الحالة الجديدة وبتتحفظ على السيرفر، ولو الحفظ فشل بيظهرلك كود الخطأ ونصه وترجع الحالة زي ما كانت."
    ),
    Faq(
        "الأرقام في «ملخص اليوم» معناها إيه؟",
        "المبيعات = إجمالي الأوردرات. «كسبتي» = اللي فضلك بعد سعر الجملة، مش إجمالي البيع. لو مكتوب «غير محسوب» يبقى سعر الجملة مش متسجل للمنتج. ولو مفيش أوردرات كفاية الشاشة بتقولك كده بدل ما تعرض أصفار."
    ),
    Faq(
        "إيه اللي بيتحفظ على السيرفر وإيه اللي على الموبايل؟",
        "على السيرفر: الأوردرات، المنتجات، الكوبونات، التقييمات. على الموبايل بس: الوضع واللون وحجم الخط، نصوص رسايل واتساب، ورقم الدعم."
    ),
    Faq(
        "البيانات مش بتظهر، أعمل إيه؟",
        "من «الحفظ والنسخ الاحتياطي» دوسي «مزامنة». لو لسه مفيش حاجة، اتأكدي إن النت شغال، وإن الحساب اللي داخلة بيه هو حساب الإدارة."
    ),
    Faq(
        "ليه فيه حاجات مكتوب عليها «قريبًا»؟",
        "دي حاجات لسه مش جاهزة، وبتفضل مقفولة عشان متوهمكيش إنها شغالة. بتتفتح في تحديث جاي."
    )
)

private fun showPhone(n: String): String =
    if (n.startsWith("20") && n.length == 12) "0" + n.substring(2) else n

/** المساعدة: أسئلة شائعة + كلّميني على واتساب المتجر. */
@Composable
fun HelpScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(0) }
    var phone by remember { mutableStateOf(Prefs.supportPhone(ctx)) }
    var editing by remember { mutableStateOf(false) }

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
                        Text("المساعدة والدعم", color = Text1, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("أسئلة شائعة وكلّميني", color = Text2, fontSize = 13.sp)
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
            item { SectionTitle("أسئلة شائعة") }
            item { Spacer(Modifier.height(8.dp)) }
            items(faqs.size) { i ->
                val f = faqs[i]
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Surface)
                        .border(1.dp, Border, RoundedCornerShape(20.dp))
                        .clickable { open = if (open == i) -1 else i }
                        .padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(f.q, color = Text1, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Icon(
                            if (open == i) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                            contentDescription = null, tint = Text2, modifier = Modifier.size(20.dp)
                        )
                    }
                    if (open == i) {
                        Spacer(Modifier.height(8.dp))
                        Text(f.a, color = Text2, fontSize = 13.sp, lineHeight = 21.sp)
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
            item { SectionTitle("محتاجة حد يكلمك؟") }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    PrimaryButton(
                        "كلّميني على واتساب",
                        onClick = {
                            val n = Prefs.supportPhone(ctx).ifBlank { "201065794778" }
                            val url = "https://wa.me/$n?text=" +
                                Uri.encode("أهلاً جلوي، محتاجة مساعدة في تطبيق الإدارة")
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                .onFailure { Toast.makeText(ctx, "واتساب مش متسطّب على الموبايل", Toast.LENGTH_SHORT).show() }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        height = 48.dp
                    )
                    Spacer(Modifier.height(10.dp))
                    if (!editing) {
                        Row(Modifier.fillMaxWidth().clickable { editing = true }, verticalAlignment = Alignment.CenterVertically) {
                            Text("رقم المتجر: ${showPhone(phone)}", color = Text2, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                            Text("تعديل", color = Accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { v -> phone = v.filter { it.isDigit() } },
                            label = { Text("رقم واتساب المتجر", color = Text2, fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = TextFieldDefaults.colors(
                                focusedTextColor = Text1, unfocusedTextColor = Text1,
                                focusedContainerColor = Surface, unfocusedContainerColor = Surface,
                                cursorColor = Accent, focusedIndicatorColor = Accent,
                                unfocusedIndicatorColor = Border
                            )
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SecondaryButton("إلغاء", { editing = false; phone = Prefs.supportPhone(ctx) }, Modifier.weight(1f), height = 44.dp)
                            PrimaryButton("حفظ", {
                                if (phone.length < 10) {
                                    Toast.makeText(ctx, "الرقم ناقص", Toast.LENGTH_SHORT).show()
                                } else {
                                    Prefs.setSupportPhone(ctx, phone); phone = Prefs.supportPhone(ctx); editing = false
                                    Toast.makeText(ctx, "اتحفظ", Toast.LENGTH_SHORT).show()
                                }
                            }, Modifier.weight(1f), height = 44.dp)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
            item {
                Text(
                    "نسخة التطبيق ${BuildConfig.VERSION_NAME}",
                    color = Text3, fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}
