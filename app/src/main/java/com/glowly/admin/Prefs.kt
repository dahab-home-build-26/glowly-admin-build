package com.glowly.admin

import android.content.Context

/** إعدادات محلية بسيطة (مش أسرار). */
object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("glowly_prefs", Context.MODE_PRIVATE)

    fun goal(c: Context): Double = sp(c).getFloat("goal", 20000f).toDouble()
    fun setGoal(c: Context, v: Double) { sp(c).edit().putFloat("goal", v.toFloat()).apply() }

    fun soundOn(c: Context): Boolean = sp(c).getBoolean("sound", true)
    fun setSound(c: Context, v: Boolean) { sp(c).edit().putBoolean("sound", v).apply() }

    fun digestOn(c: Context): Boolean = sp(c).getBoolean("digest", true)
    fun setDigest(c: Context, v: Boolean) { sp(c).edit().putBoolean("digest", v).apply() }

    fun msgNotifyOn(c: Context): Boolean = sp(c).getBoolean("msgNotify", false)
    fun setMsgNotify(c: Context, v: Boolean) { sp(c).edit().putBoolean("msgNotify", v).apply() }

    fun offline(c: Context): Boolean = sp(c).getBoolean("offline", false)
    fun setOffline(c: Context, v: Boolean) { sp(c).edit().putBoolean("offline", v).apply() }

    fun dark(c: Context): Boolean = sp(c).getBoolean("dark", false)
    fun setDark(c: Context, v: Boolean) { sp(c).edit().putBoolean("dark", v).apply() }

    fun accent(c: Context): Int = sp(c).getInt("accent", 0)
    fun setAccent(c: Context, v: Int) { sp(c).edit().putInt("accent", v).apply() }

    fun fontScale(c: Context): Float = sp(c).getFloat("fontScale", 1f)
    fun setFontScale(c: Context, v: Float) { sp(c).edit().putFloat("fontScale", v).apply() }

    /** قفل البصمة عند الفتح — مقفول افتراضيًا؛ منار تفعّله لو عايزة */
    fun lockOnOpen(c: Context): Boolean = sp(c).getBoolean("lock_on_open", false)
    fun setLockOnOpen(c: Context, v: Boolean) { sp(c).edit().putBoolean("lock_on_open", v).apply() }

    /** بداية دورة عداد المكسب الحالية (epoch millis). 0 = مفيش دورة جديدة لسه. */
    fun profitResetAt(c: Context): Long = sp(c).getLong("profit_reset_at", 0L)
    fun setProfitResetAt(c: Context, v: Long) { sp(c).edit().putLong("profit_reset_at", v).apply() }

    fun supportPhone(c: Context): String = sp(c).getString("supportPhone", "201065794778") ?: "201065794778"
    fun setSupportPhone(c: Context, v: String) { sp(c).edit().putString("supportPhone", v.filter { it.isDigit() }).apply() }
}
