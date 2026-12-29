package com.glowly.admin

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * ملف الورشة: صفحة لكل أوردر — صورة العين كبيرة، كود الأوردر واسم العميلة، نوع المنتج والعدد،
 * تفاصيل الحفر، والملاحظات اللي تخص الشغل بس. مفيش أي فلوس ولا تليفون.
 */
object Workshop {

    private fun label(): Paint = Paint().apply {
        color = Color.rgb(110, 36, 64)
        textSize = 13f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
    }

    private fun body(): Paint = Paint().apply {
        color = Color.rgb(40, 30, 34)
        textSize = 13f
        isAntiAlias = true
    }

    private fun warn(): Paint = Paint().apply {
        color = Color.rgb(160, 48, 40)
        textSize = 15f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
    }

    fun build(ctx: Context, orders: List<OrderRow>, eyeUrls: Map<String, String>): File {
        val doc = PdfDocument()
        val W = 595
        val H = 842
        var pageNo = 1
        for (o in orders) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            val c = page.canvas
            c.drawColor(Color.WHITE)
            val left = 36f
            var y = 46f

            // ١) صورة العين كبيرة (أعلى الصفحة)
            val url = eyeUrls[o.id].orEmpty()
            val bmp: Bitmap? = if (url.isBlank()) null else runCatching {
                val bytes = Supabase.fetchBytes(url) ?: return@runCatching null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
            val imgTop = y
            val imgH = 330f
            if (bmp != null) {
                val box = Rect(left.toInt(), imgTop.toInt(), (W - left).toInt(), (imgTop + imgH).toInt())
                c.drawBitmap(bmp, null, box, Paint().apply { isFilterBitmap = true; isAntiAlias = true })
            } else {
                c.drawRect(left, imgTop, W - left, imgTop + imgH, Paint().apply {
                    color = Color.rgb(250, 240, 236); style = Paint.Style.FILL
                })
                c.drawText("صورة العين ناقصة", left + 16f, imgTop + imgH / 2, warn())
            }
            y = imgTop + imgH + 28f

            // ٢) كود الأوردر + اسم العميلة
            c.drawText("كود الأوردر: ${o.ref}", left, y, label()); y += 22f
            c.drawText("العميلة: ${o.name}", left, y, body()); y += 26f

            // ٣) نوع المنتج والعدد
            val items = o.json.s("items_json").ifBlank { o.json.s("items") }
            val arr = runCatching { org.json.JSONArray(items) }.getOrNull()
            if (arr != null && arr.length() > 0) {
                for (i in 0 until arr.length()) {
                    val it = arr.optJSONObject(i) ?: continue
                    val nm = it.s("name").ifBlank { it.s("title") }
                    val qty = it.optInt("qty", it.optInt("quantity", 1))
                    c.drawText("• $nm × $qty", left, y, label()); y += 20f
                    val variant = it.s("variant").ifBlank { it.s("color") }
                    if (variant.isNotBlank()) { c.drawText("   النوع: $variant", left + 12f, y, body()); y += 18f }
                }
            }
            y += 6f

            // ٤) الحفر
            val cv = { k: String -> runCatching { o.json.optJSONObject("custom")?.s(k) ?: "" }.getOrDefault("") }
            val engravingName = o.json.s("engraving_name")
            val rows = buildList {
                if (engravingName.isNotBlank()) add("الاسم المحفور" to engravingName)
                if (cv("date").isNotBlank()) add("التاريخ" to cv("date"))
                if (cv("mode").isNotBlank()) add("نوع الحفر" to cv("mode"))
                if (cv("engraving").isNotBlank()) add("مكان/نوع الحفر" to cv("engraving"))
                if (cv("colors").isNotBlank()) add("اللون" to cv("colors"))
            }
            if (rows.isNotEmpty()) {
                c.drawText("الحفر:", left, y, label()); y += 20f
                rows.forEach { (k, v) -> c.drawText("• $k: $v", left + 12f, y, body()); y += 19f }
                y += 6f
            }

            // ٥) ملاحظة الشغل بس
            val note = o.json.s("custom_note").ifBlank { o.json.s("engraving_note") }
            if (note.isNotBlank()) {
                c.drawText("ملاحظة الشغل:", left, y, label()); y += 20f
                val measure = Paint().apply { textSize = 13f }
                var line = ""
                for (word in note.split(" ")) {
                    val test = if (line.isEmpty()) word else "$line $word"
                    if (measure.measureText(test) > W - 2 * left - 12f && line.isNotEmpty()) {
                        c.drawText(line, left + 12f, y, body()); y += 19f; line = word
                    } else line = test
                }
                if (line.isNotEmpty()) { c.drawText(line, left + 12f, y, body()); y += 19f }
            }

            doc.finishPage(page)
            pageNo++
        }
        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val dir = ctx.getExternalFilesDir(null) ?: ctx.cacheDir
        val file = File(dir, "ورشة-$stamp.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun share(ctx: Context, file: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(i, "ابعتيه للورشة"))
    }
}
