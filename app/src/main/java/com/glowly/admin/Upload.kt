package com.glowly.admin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream

/** صور الأوردر: ضغط قبل الرفع + مسار ثابت لكل أوردر. */
object OrderPhotos {
    const val BUCKET = "glowly-order-media"
    const val MAX_SIDE = 1600
    const val QUALITY = 82

    /** مسار فريد لكل رفعة — عشان الصورة الجديدة ماتتصادمش مع القديمة في الكاش */
    fun path(orderId: String, kind: String): String =
        "orders/$orderId/$kind-${System.currentTimeMillis()}.jpg"

    /** بتقرا الصورة من المعرض، بتصغّرها لأقصى ${MAX_SIDE}px، وبترجعها JPEG. */
    fun compress(ctx: Context, uri: Uri, maxSide: Int = MAX_SIDE, quality: Int = QUALITY): ByteArray {
        val cr = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val w = bounds.outWidth
        val h = bounds.outHeight
        require(w > 0 && h > 0) { "الملف مش صورة مقروءة" }

        var sample = 1
        while (w / sample > maxSide * 2 || h / sample > maxSide * 2) sample *= 2

        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw IllegalStateException("مش قادر أقرا الصورة")

        val scale = minOf(1f, maxSide.toFloat() / maxOf(raw.width, raw.height))
        val out = if (scale < 1f) {
            Bitmap.createScaledBitmap(raw, (raw.width * scale).toInt(), (raw.height * scale).toInt(), true)
        } else raw

        val bytes = ByteArrayOutputStream()
        out.compress(Bitmap.CompressFormat.JPEG, quality, bytes)
        if (out !== raw) out.recycle()
        raw.recycle()
        return bytes.toByteArray()
    }
}
