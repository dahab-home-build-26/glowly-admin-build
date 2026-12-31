package com.glowly.admin

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object Supabase {
    const val URL = "https://pxoipuhuzblakunyervd.supabase.co"
    const val ANON = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InB4b2lwdWh1emJsYWt1bnllcnZkIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTU5MDc1NTgsImV4cCI6MjExMTQ4MzU1OH0.aHlDrIoouUu-XusHKR9VS1BlPePZ7n6Qpz8JaJUGUF8"

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val json = "application/json; charset=utf-8".toMediaType()

    /** returns access + refresh tokens */
    fun login(email: String, password: String): Pair<String, String> {
        val body = JSONObject().put("email", email).put("password", password).toString()
        val req = Request.Builder()
            .url("$URL/auth/v1/token?grant_type=password")
            .addHeader("apikey", ANON)
            .addHeader("Content-Type", "application/json")
            .post(body.toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("تسجيل الدخول", res.code, text)
            val o = JSONObject(text)
            return o.getString("access_token") to o.getString("refresh_token")
        }
    }

    fun refresh(refreshToken: String): Pair<String, String> {
        val body = JSONObject().put("refresh_token", refreshToken).toString()
        val req = Request.Builder()
            .url("$URL/auth/v1/token?grant_type=refresh_token")
            .addHeader("apikey", ANON)
            .addHeader("Content-Type", "application/json")
            .post(body.toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("تجديد الجلسة", res.code, text)
            val o = JSONObject(text)
            return o.getString("access_token") to o.getString("refresh_token")
        }
    }

    fun products(access: String): JSONArray {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_products?select=*&order=sort.asc.nullslast")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .get()
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("قراءة المنتجات", res.code, text)
            return JSONArray(text)
        }
    }

    fun patchProduct(access: String, id: String, body: JSONObject) {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_products?id=eq.$id")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "return=minimal")
            .patch(body.toString().toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                val text = res.body?.string().orEmpty()
                throw apiError("تعديل المنتج", res.code, text)
            }
        }
    }

    /** رابط موقّع مؤقت لصورة في bucket خاص (زي glowly-customer-photos). */
    fun signedUrl(access: String, path: String, bucket: String = "glowly-customer-photos", expires: Int = 3600): String? {
        val clean = path.trim().trimStart('/').substringBefore('?')
        if (clean.isBlank()) return null
        val req = Request.Builder()
            .url("$URL/storage/v1/object/sign/$bucket/$clean")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .addHeader("Content-Type", "application/json")
            .post(JSONObject().put("expiresIn", expires).toString().toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) return null
            val o = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val signed = o.optString("signedURL", "")
            return when {
                signed.isBlank() -> null
                signed.startsWith("http") -> signed
                else -> "$URL/storage/v1$signed"
            }
        }
    }

    /** إضافة منتج جديد — بترجع الصف اللي اتكتب فعلًا. */
    /** رفع ملف على bucket — بيرجع المسار، وبيرمي رسالة فيها كود الخطأ لو فشل. */
    fun uploadObject(access: String, bucket: String, path: String, bytes: ByteArray, contentType: String) {
        val req = Request.Builder()
            .url("$URL/storage/v1/object/$bucket/$path")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .addHeader("x-upsert", "true")
            .addHeader("Content-Type", contentType)
            .post(bytes.toRequestBody(contentType.toMediaType()))
            .build()
        http.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("رفع الصورة", res.code, body)
        }
    }

    /** إضافة أوردر — بيرجع الصف زي ما السيرفر حفظه */
    fun insertOrder(access: String, body: JSONObject): JSONObject {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_orders")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "return=representation")
            .post(body.toString().toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("إضافة الأوردر", res.code, text)
            val arr = JSONArray(text)
            if (arr.length() == 0) throw RuntimeException("السيرفر مردّش الأوردر الجديد")
            return arr.getJSONObject(0)
        }
    }

    fun insertProduct(access: String, body: JSONObject): JSONObject {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_products")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "return=representation")
            .post(body.toString().toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("حفظ المنتج فشل", res.code, text)
            val arr = JSONArray(text)
            if (arr.length() == 0) throw RuntimeException("insert product: مفيش صف راجع")
            return arr.getJSONObject(0)
        }
    }

    /** رسالة خطأ مفهومة من رد سوبابيز: كود HTTP + نص الرسالة الحقيقي. */
    // ---------- الأفكار ----------
    fun ideas(access: String): JSONArray {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_ideas?select=*&order=created_at.desc")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .get()
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("قراءة الأفكار", res.code, text)
            return runCatching { JSONArray(text) }.getOrElse { JSONArray() }
        }
    }

    fun insertIdea(access: String, title: String, body: String): JSONObject {
        val payload = JSONObject().put("title", title)
        if (body.isNotBlank()) payload.put("body", body)
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_ideas")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "return=representation")
            .post(payload.toString().toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("حفظ الفكرة", res.code, text)
            val arr = runCatching { JSONArray(text) }.getOrNull()
            if (arr == null || arr.length() == 0) throw RuntimeException("حفظ الفكرة: مفيش صف راجع من السيرفر")
            return arr.getJSONObject(0)
        }
    }

    fun patchIdea(access: String, id: String, body: JSONObject): JSONObject {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_ideas?id=eq.$id")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "return=representation")
            .patch(body.toString().toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("تعديل الفكرة", res.code, text)
            val arr = runCatching { JSONArray(text) }.getOrNull()
            if (arr == null || arr.length() == 0) throw RuntimeException("تعديل الفكرة: السيرفر مرجّعش الصف")
            return arr.getJSONObject(0)
        }
    }

    fun deleteIdea(access: String, id: String) {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_ideas?id=eq.$id")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .addHeader("Prefer", "return=representation")
            .delete()
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("حذف الفكرة", res.code, text)
            val arr = runCatching { JSONArray(text) }.getOrNull()
            if (arr == null || arr.length() == 0) throw RuntimeException("حذف الفكرة: السيرفر مرجّعش الصف المحذوف")
        }
    }

    /** رسالة عربية قصيرة للكود + الكود تحتها، ونص السيرفر بس لو كان خطأ إدخال. */
    private fun friendly(code: Int): String = when {
        code == 401 -> "سجّلي دخول تاني"
        code == 403 -> "مش مسموح"
        code == 404 -> "الحاجة مش موجودة"
        code == 409 -> "الحاجة موجودة بالفعل"
        code == 400 || code == 422 -> "البيانات مش مظبوطة"
        code in 500..599 -> "مشكلة في السيرفر — جربي بعد شوية"
        code == 429 -> "محاولات كتير — استني شوية"
        else -> "الحفظ فشل"
    }

    /** آخر إصدار منشور للتطبيق — لو الجدول لسه مش موجود بيرجع null بهدوء. */
    fun latestRelease(access: String): JSONObject? {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_app_releases?select=*&order=version_code.desc&limit=1")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .get()
            .build()
        return runCatching {
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                val arr = JSONArray(res.body?.string().orEmpty())
                if (arr.length() == 0) null else arr.getJSONObject(0)
            }
        }.getOrNull()
    }

    /** تسجيل/تحديث توكن جهاز — بيستخدمه Push.register لما الإشعارات تتفتح. */
    fun upsertDevice(access: String, body: JSONObject) {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_devices?on_conflict=token")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
            .post(body.toString().toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("تسجيل الجهاز", res.code, text)
        }
    }

    private fun apiError(what: String, code: Int, body: String): RuntimeException {
        val o = runCatching { JSONObject(body) }.getOrNull()
        val serverMsg = o?.optString("message", "").orEmpty()
        val msg = what + " — " + friendly(code) + "\nكود " + code +
            if (serverMsg.isNotBlank() && (code == 400 || code == 422)) "\n" + serverMsg.take(140) else ""
        return RuntimeException(msg)
    }

    private fun getArray(access: String, path: String): JSONArray {
        val req = Request.Builder()
            .url("$URL/rest/v1/$path")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .get()
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                // الجدول لسه ما اتعملش (PGRST205) أو مفيش صلاحية → قايمة فاضية مش خطأ
                return JSONArray()
            }
            return runCatching { JSONArray(text) }.getOrDefault(JSONArray())
        }
    }

    fun coupons(access: String): JSONArray =
        getArray(access, "glowly_coupons?select=*&order=created_at.desc")

    fun insertCoupon(access: String, body: JSONObject): JSONObject {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_coupons")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "return=representation")
            .post(body.toString().toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("حفظ الكود فشل", res.code, text)
            val arr = JSONArray(text)
            if (arr.length() == 0) throw RuntimeException("مفيش صف راجع")
            return arr.getJSONObject(0)
        }
    }

    fun patchCoupon(access: String, id: String, body: JSONObject) {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_coupons?id=eq.$id")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "return=minimal")
            .patch(body.toString().toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw apiError("تحديث الكود فشل", res.code, res.body?.string().orEmpty())
        }
    }

    fun reviews(access: String): JSONArray =
        getArray(access, "glowly_reviews?select=*&order=created_at.desc")

    fun patchReview(access: String, id: String, body: JSONObject) {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_reviews?id=eq.$id")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "return=minimal")
            .patch(body.toString().toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw apiError("تحديث التقييم فشل", res.code, res.body?.string().orEmpty())
        }
    }

    fun patchOrder(access: String, id: String, body: JSONObject): JSONObject? {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_orders?id=eq.$id")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "return=representation")
            .patch(body.toString().toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("تحديث الأوردر فشل", res.code, text)
            // 200 من غير صف = مفيش حاجة اتحدّثت فعليًا (مش نخليها تبان ناجحة)
            val arr = runCatching { JSONArray(text) }.getOrNull()
            if (arr == null || arr.length() == 0) {
                throw RuntimeException("السيرفر رد 200 بس مفيش صف اتحدّث — الأوردر مش موجود أو مفيش صلاحية")
            }
            return arr.optJSONObject(0)
        }
    }

    /** تصنيفات المتجر من الجدول — مفيش أسماء مخترعة (N-50). */
    /** تنزيل بايتات (صور) من رابط — بيرجع null لو فشل */
    fun fetchBytes(url: String): ByteArray? = runCatching {
        val req = Request.Builder().url(url).get().build()
        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return null
            res.body?.bytes()
        }
    }.getOrNull()

    /** تشخيص شبكة: بيحلّل اسم السيرفر ويجرّب اتصال فعلي ويرجّع تقرير بالعربي */
    fun diag(): String {
        val host = URL.removePrefix("https://").removePrefix("http://").trimEnd('/')
        val sb = StringBuilder()
        sb.appendLine("السيرفر: $host")
        val t0 = System.currentTimeMillis()
        val addresses = runCatching { java.net.InetAddress.getAllByName(host).joinToString(", ") { it.hostAddress ?: "?" } }
        val resolveMs = System.currentTimeMillis() - t0
        addresses.fold(
            onSuccess = { sb.appendLine("تحليل الاسم: نجح في ${resolveMs}ms → $it") },
            onFailure = { e ->
                sb.appendLine("تحليل الاسم: فشل في ${resolveMs}ms — ${e.javaClass.simpleName}: ${e.message}")
                sb.appendLine("يعني الشبكة اللي عليها الموبايل مش لاقية اسم السيرفر (DNS). جرّبي داتا الموبايل أو شبكة تانية.")
                return sb.toString().trim()
            }
        )
        val t1 = System.currentTimeMillis()
        runCatching {
            val req = Request.Builder()
                .url("$URL/rest/v1/glowly_settings?select=key&limit=1")
                .addHeader("apikey", ANON)
                .get().build()
            http.newCall(req).execute().use { res -> res.code }
        }.fold(
            onSuccess = { code ->
                sb.appendLine("اتصال بالسيرفر: نجح في ${System.currentTimeMillis() - t1}ms — كود $code")
                sb.appendLine(if (code in 200..499) "الشبكة سليمة." else "السيرفر رد بكود غير متوقع.")
            },
            onFailure = { e ->
                sb.appendLine("اتصال بالسيرفر: فشل في ${System.currentTimeMillis() - t1}ms — ${e.javaClass.simpleName}: ${e.message}")
            }
        )
        return sb.toString().trim()
    }

    /** قراءة إعداد نصي من glowly_settings (نفس مصدر السايت) */
    fun setting(access: String, key: String): String? {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_settings?select=value&key=eq.${java.net.URLEncoder.encode(key, "UTF-8")}")
            .addHeader("apikey", ANON).addHeader("Authorization", "Bearer $access")
            .get().build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("قراءة الإعداد", res.code, text)
            val arr = JSONArray(text)
            if (arr.length() == 0) return null
            return arr.getJSONObject(0).optString("value", "")
        }
    }

    /** كتابة إعداد نصي — بيرجع القيمة اللي السيرفر حفظها (مفيش حفظ من غير تأكيد) */
    fun putSetting(access: String, key: String, value: String): String {
        val body = JSONObject().apply {
            put("key", key)
            put("value", value)
        }
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_settings?on_conflict=key")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "resolution=merge-duplicates,return=representation")
            .post(body.toString().toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("حفظ الإعداد", res.code, text)
            val arr = JSONArray(text)
            if (arr.length() == 0) throw RuntimeException("السيرفر مردّش القيمة بعد الحفظ")
            return arr.getJSONObject(0).optString("value", "")
        }
    }

    /** كتابة إعداد JSON خام (زي shipping_zones) — بيتبعت كـJSON مش كنص عشان العمود jsonb */
    fun putSettingJson(access: String, key: String, rawJson: String): String {
        val body = "{\"key\":\"" + key + "\",\"value\":" + rawJson + "}"
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_settings?on_conflict=key")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "resolution=merge-duplicates,return=representation")
            .post(body.toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("حفظ الإعداد", res.code, text)
            val arr = JSONArray(text)
            if (arr.length() == 0) throw RuntimeException("السيرفر مردّش القيمة بعد الحفظ")
            return arr.getJSONObject(0).optString("value", "")
        }
    }

    /** قراءة الأقسام كاملة (id, title, title_en, note, sort) */
    fun categoriesFull(access: String): org.json.JSONArray {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_categories?select=*&order=sort.asc")
            .addHeader("apikey", ANON).addHeader("Authorization", "Bearer $access")
            .get().build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("قراءة الأقسام", res.code, text)
            return JSONArray(text)
        }
    }

    /** تعديل قسم — بيرجع الصف اللي السيرفر رجّعه (مفيش تحديث من غير تأكيد) */
    fun patchCategory(access: String, id: String, body: JSONObject): JSONObject {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_categories?id=eq.${java.net.URLEncoder.encode(id, "UTF-8")}")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "return=representation")
            .patch(body.toString().toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("تعديل القسم", res.code, text)
            val arr = JSONArray(text)
            if (arr.length() == 0) throw RuntimeException("السيرفر مردّش الصف بعد التعديل")
            return arr.getJSONObject(0)
        }
    }

    /** إضافة قسم — بيرجع الصف الجديد زي ما السيرفر حفظه */
    fun addCategory(access: String, body: JSONObject): JSONObject {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_categories")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "return=representation")
            .post(body.toString().toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("إضافة قسم", res.code, text)
            val arr = JSONArray(text)
            if (arr.length() == 0) throw RuntimeException("السيرفر مردّش القسم الجديد")
            return arr.getJSONObject(0)
        }
    }

    fun categories(access: String): List<Pair<String, String>> {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_categories?select=*")
            .addHeader("apikey", ANON).addHeader("Authorization", "Bearer $access")
            .get().build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("قراءة التصنيفات", res.code, text)
            val arr = JSONArray(text)
            val out = ArrayList<Pair<String, String>>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val label = o.optString("name", "").ifBlank {
                    o.optString("label", "").ifBlank { o.optString("title", "") }
                }
                val value = o.optString("slug", "").ifBlank {
                    o.optString("key", "").ifBlank { o.optString("id", "") }
                }
                if (label.isNotBlank()) out.add(value to label)
            }
            return out
        }
    }

    fun costs(access: String): Map<String, Double> {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_costs?select=product_id,cost")
            .addHeader("apikey", ANON).addHeader("Authorization", "Bearer $access")
            .get().build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("قراءة أسعار الجملة", res.code, text)
            val arr = JSONArray(text)
            val out = HashMap<String, Double>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("product_id")
                if (id.isNotBlank() && !o.isNull("cost")) out[id] = o.optDouble("cost", 0.0)
            }
            return out
        }
    }

    fun setCost(access: String, productId: String, cost: Double?) {
        val body = JSONObject().put("product_id", productId)
            .put("cost", if (cost == null) JSONObject.NULL else cost)
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_costs?on_conflict=product_id")
            .addHeader("apikey", ANON).addHeader("Authorization", "Bearer $access")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
            .post(body.toString().toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw apiError("حفظ سعر الجملة", res.code, "")
        }
    }

    fun expenses(access: String, fromIso: String): Double? {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_expenses?select=amount,day&day=gte.$fromIso")
            .addHeader("apikey", ANON).addHeader("Authorization", "Bearer $access")
            .get().build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) return null
            val arr = JSONArray(text)
            var sum = 0.0
            for (i in 0 until arr.length()) sum += arr.optJSONObject(i)?.optDouble("amount", 0.0) ?: 0.0
            return sum
        }
    }

    // ---------- سجل تعديلات الأوردر ----------
    fun orderEdits(access: String, orderId: String): JSONArray {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_order_edits?select=field,old_value,new_value,at&order_id=eq.${java.net.URLEncoder.encode(orderId, "UTF-8")}&order=at.desc")
            .addHeader("apikey", ANON).addHeader("Authorization", "Bearer $access")
            .get().build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) return JSONArray()
            return runCatching { JSONArray(text) }.getOrDefault(JSONArray())
        }
    }

    fun addOrderEdit(access: String, orderId: String, field: String, old: String, new: String) {
        if (old == new) return
        val body = JSONObject().apply {
            put("order_id", orderId)
            put("field", field)
            put("old_value", old)
            put("new_value", new)
            put("at", nowIso())
        }
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_order_edits")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "return=minimal")
            .post(body.toString().toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            res.body?.string()
            if (!res.isSuccessful) throw apiError("تسجيل التعديل", res.code, "")
        }
    }

    // ---------- العميلات (جدول glowly_customers) ----------
    fun customers(access: String): JSONArray {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_customers?select=*&order=created_at.desc")
            .addHeader("apikey", ANON).addHeader("Authorization", "Bearer $access")
            .get().build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("قراءة العميلات", res.code, text)
            return JSONArray(text)
        }
    }

    /** إضافة عميلة — بيرجع الصف زي ما السيرفر حفظه */
    fun insertCustomer(access: String, body: JSONObject): JSONObject {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_customers")
            .addHeader("apikey", ANON)
            .addHeader("Authorization", "Bearer $access")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "return=representation")
            .post(body.toString().toRequestBody(json))
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw apiError("إضافة العميلة", res.code, text)
            val arr = JSONArray(text)
            if (arr.length() == 0) throw RuntimeException("السيرفر مردّش العميلة الجديدة")
            return arr.getJSONObject(0)
        }
    }

    /** المصاريف كقائمة (يوم، مبلغ) — عشان تتقسّم على فترات مختلفة من غير ما نطلبها كل مرة */
    fun expensesList(access: String, fromIso: String): List<Pair<String, Double>> {
        val req = Request.Builder()
            .url("$URL/rest/v1/glowly_expenses?select=amount,day&day=gte.$fromIso")
            .addHeader("apikey", ANON).addHeader("Authorization", "Bearer $access")
            .get().build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) return emptyList()
            val arr = JSONArray(text)
            val out = mutableListOf<Pair<String, Double>>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out += o.s("day").take(10) to o.optDouble("amount", 0.0)
            }
            return out
        }
    }

    fun orders(access: String): JSONArray {
        // كل الأوردرات — بترقيم صفحات، مش أول ٦٠ بس.
        val all = JSONArray()
        val page = 1000
        var from = 0
        while (true) {
            val req = Request.Builder()
                .url("$URL/rest/v1/glowly_orders?select=*&order=created_at.desc")
                .addHeader("apikey", ANON)
                .addHeader("Authorization", "Bearer $access")
                .addHeader("Range-Unit", "items")
                .addHeader("Range", "$from-${from + page - 1}")
                .get()
                .build()
            var got = 0
            http.newCall(req).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful && res.code != 206) throw apiError("قراءة الأوردرات", res.code, text)
                val arr = JSONArray(text)
                got = arr.length()
                for (i in 0 until got) all.put(arr.getJSONObject(i))
            }
            if (got < page) break
            from += page
            if (from > 50_000) break
        }
        return all
    }
}
