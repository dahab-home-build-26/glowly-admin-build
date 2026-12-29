package com.glowly.admin

import org.json.JSONArray
import org.json.JSONObject

/**
 * قراءة نص آمنة من JSON: org.json بترجع النص "null" لأي قيمة null،
 * ودي اللي كانت بتظهر مكتوبة على الشاشة. هنا بترجع فاضي بدالها.
 */
internal fun cleanText(raw: Any?): String {
    if (raw == null || raw == JSONObject.NULL) return ""
    val text = when (raw) {
        is String -> raw
        is Number -> raw.toString()
        is Boolean -> raw.toString()
        else -> raw.toString()
    }.trim()
    return when (text.lowercase()) {
        "", "null", "none", "undefined", "nan" -> ""
        else -> if (text == "—") "" else text
    }
}

internal fun JSONObject.s(key: String): String {
    if (!has(key) || isNull(key)) return ""
    return cleanText(opt(key))
}

internal fun JSONArray.s(index: Int): String {
    if (index < 0 || index >= length()) return ""
    return cleanText(opt(index))
}

/** رقم آمن: بيرجع null لو القيمة فاضية أو مش رقم. */
internal fun JSONObject.d(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    val v = opt(key)
    if (v is Number) return v.toDouble()
    val t = (v as? String)?.trim() ?: return null
    return t.toDoubleOrNull()
}

/** محافظات مصر — لاستخراج المحافظة من العنوان لو العمود فاضي. */
private val GOVERNORATES = listOf(
    "القاهرة", "الجيزة", "الإسكندرية", "الدقهلية", "البحر الأحمر", "البحيرة", "الفيوم",
    "الغربية", "الإسماعيلية", "المنوفية", "المنيا", "القليوبية", "الوادي الجديد", "السويس",
    "أسوان", "أسيوط", "بني سويف", "بورسعيد", "دمياط", "الشرقية", "جنوب سيناء", "كفر الشيخ",
    "مطروح", "الأقصر", "قنا", "شمال سيناء", "سوهاج", "حلوان", "العبور", "العاشر من رمضان"
)

internal fun governorateOf(city: String, address: String): String {
    val c = city.trim()
    if (c.isNotBlank()) return c
    val a = address
    if (a.isBlank()) return ""
    GOVERNORATES.firstOrNull { a.contains(it) }?.let { return it }
    GOVERNORATES.map { it.removePrefix("ال") }
        .firstOrNull { it.length > 3 && a.contains(it) }?.let { return it }
    return ""
}

/**
 * رابط صورة مطلق: بيقبل رابط كامل، أو نص JSON فيه مصفوفة روابط (خد الأولى)،
 * أو مسار نسبي من صور المتجر (زي ./photos/x.jpg) ويحوّله لدومين المتجر.
 */
internal fun absoluteImage(raw: String): String {
    var v = raw.trim()
    if (v.isEmpty()) return ""
    if (v.startsWith("[")) v = runCatching { org.json.JSONArray(v).s(0) }.getOrDefault("").trim()
    if (v.isEmpty()) return ""
    if (v.startsWith("http://") || v.startsWith("https://")) return v
    if (v.startsWith("//")) return "https:$v"
    return "https://glowly-store.pages.dev/" + v.trimStart('.', '/')
}
