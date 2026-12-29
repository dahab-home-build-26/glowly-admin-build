package com.glowly.admin

import java.net.URLEncoder

/** أرقام مصر بتتخزن 01xxxxxxxxx — واتساب محتاج 201xxxxxxxxx (D-43). */
internal fun waNumber(raw: String): String {
    var d = raw.filter { it.isDigit() }
    if (d.startsWith("00")) d = d.drop(2)
    return when {
        d.startsWith("20") && d.length >= 12 -> d
        d.startsWith("0") && d.length == 11 -> "20" + d.drop(1)
        d.length == 10 && d.startsWith("1") -> "20$d"
        else -> d
    }
}

internal fun waLink(raw: String, text: String): String {
    val n = waNumber(raw)
    if (n.isBlank()) return ""
    val t = URLEncoder.encode(text, "UTF-8")
    return "https://wa.me/$n?text=$t"
}

/** قوالب الرسايل: بتتحفظ على الجهاز وقابلة للتعديل من الشاشة (مش نص ثابت في الكود). */
object WaTemplates {
    private fun prefs(ctx: android.content.Context) =
        ctx.getSharedPreferences("glowly_wa", android.content.Context.MODE_PRIVATE)

    val defaults = mapOf(
        "confirm" to "أهلًا {الاسم}، معاكي جلوي 🤍 بنأكد طلبك {الكود} بإجمالي {الإجمالي} ج.م. شكرًا لثقتك فينا",
        "ship" to "أهلًا {الاسم}، طلبك {الكود} من جلوي اتشحن مع {الشركة}{البوليصة}، هيوصلك خلال 2–3 أيام 🤍",
        "deliver" to "أهلًا {الاسم}، طلبك {الكود} من جلوي وصل، يارب يعجبك 🤍 مستنية رأيك وصورة حلوة"
    )

    fun get(ctx: android.content.Context, kind: String): String =
        prefs(ctx).getString(kind, null)?.takeIf { it.isNotBlank() } ?: (defaults[kind] ?: "")

    fun set(ctx: android.content.Context, kind: String, text: String) {
        prefs(ctx).edit().putString(kind, text.trim()).apply()
    }

    fun reset(ctx: android.content.Context, kind: String) {
        prefs(ctx).edit().remove(kind).apply()
    }

    fun render(
        template: String, name: String, ref: String, total: Double, company: String, waybill: String
    ): String {
        val first = name.trim().split(" ").firstOrNull()?.takeIf { it.isNotBlank() } ?: name
        return template
            .replace("{الاسم}", first)
            .replace("{الكود}", ref)
            .replace("{الإجمالي}", num(total))
            .replace("{الشركة}", company.ifBlank { "شركة الشحن" })
            .replace(
                "{البوليصة}",
                if (waybill.isBlank()) "" else "، رقم البوليصة $waybill"
            )
    }
}

/** رسالة جاهزة زي waTemplate في ميوز (D-44). */
internal fun waMessage(
    kind: String, name: String, ref: String, total: Double, company: String, waybill: String,
    ctx: android.content.Context? = null
): String {
    val template = if (ctx != null) WaTemplates.get(ctx, kind) else (WaTemplates.defaults[kind] ?: "")
    return WaTemplates.render(template, name, ref, total, company, waybill)
}
