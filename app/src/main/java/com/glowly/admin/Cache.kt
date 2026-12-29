package com.glowly.admin

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * كاش أوف لاين + طابور تعديلات مستنية المزامنة.
 * مفيش شبكة هنا: قراءة/كتابة محلية بس، والتطبيق هو اللي بيقرر إمتى يزامن.
 */
object Cache {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("glowly_cache", Context.MODE_PRIVATE)

    fun put(ctx: Context, key: String, json: String) {
        runCatching { sp(ctx).edit().putString(key, json).putLong("$key.at", System.currentTimeMillis()).apply() }
    }

    fun get(ctx: Context, key: String): String? = runCatching { sp(ctx).getString(key, null) }.getOrNull()

    fun savedAt(ctx: Context, key: String): Long = runCatching { sp(ctx).getLong("$key.at", 0L) }.getOrDefault(0L)

    // ---------- طابور التعديلات ----------
    fun enqueue(ctx: Context, orderId: String, body: JSONObject) {
        runCatching {
            val arr = JSONArray(get(ctx, "outbox") ?: "[]")
            arr.put(JSONObject().put("id", orderId).put("body", body).put("at", nowIso()))
            put(ctx, "outbox", arr.toString())
        }
    }

    fun pending(ctx: Context): List<Pair<String, JSONObject>> = runCatching {
        val arr = JSONArray(get(ctx, "outbox") ?: "[]")
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.s("id")
            val body = o.optJSONObject("body") ?: return@mapNotNull null
            id to body
        }
    }.getOrDefault(emptyList())

    fun pendingCount(ctx: Context): Int = pending(ctx).size

    fun remove(ctx: Context, orderId: String) {
        runCatching {
            val arr = JSONArray(get(ctx, "outbox") ?: "[]")
            val out = JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.s("id") != orderId) out.put(o)
            }
            put(ctx, "outbox", out.toString())
        }
    }

    /** بيمزامن الطابور — بيرجع (نجح، فشل) */
    fun flush(ctx: Context, access: String?): Pair<Int, Int> {
        if (access.isNullOrBlank()) return 0 to pendingCount(ctx)
        var ok = 0
        var fail = 0
        pending(ctx).forEach { (id, body) ->
            val res = runCatching { Supabase.patchOrder(access, id, body) }
            if (res.isSuccess) { remove(ctx, id); ok++ } else fail++
        }
        return ok to fail
    }
}
