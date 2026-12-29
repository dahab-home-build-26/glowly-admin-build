package com.glowly.admin

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * جلسة الدخول. بتتحفظ في مكانين: المشفّر (لو الـkeystore شغال) + نسخة عادية احتياطية،
 * عشان أي مشكلة في مفتاح التشفير ماتعملش «تسجيل خروج» كل مرة. القراءة بتجرب المشفّر الأول.
 */
class SessionStore(ctx: Context) {
    private val app = ctx.applicationContext

    private val plain: SharedPreferences = app.getSharedPreferences("glowly_session_plain", Context.MODE_PRIVATE)

    private val secure: SharedPreferences? = runCatching {
        val key = MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            app, "glowly_session", key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        ) as SharedPreferences
    }.getOrNull()

    private fun read(key: String): String? {
        val a = runCatching { secure?.getString(key, null) }.getOrNull()
        if (!a.isNullOrEmpty()) return a
        return runCatching { plain.getString(key, null) }.getOrNull()
    }

    private fun write(key: String, v: String?) {
        runCatching { secure?.edit()?.putString(key, v)?.apply() }
        runCatching { plain.edit().putString(key, v).apply() }
    }

    var access: String?
        get() = read("access")
        set(v) = write("access", v)

    var refresh: String?
        get() = read("refresh")
        set(v) = write("refresh", v)

    var email: String?
        get() = read("email")
        set(v) = write("email", v)

    val isLoggedIn: Boolean get() = !refresh.isNullOrEmpty()

    fun clear() {
        runCatching { secure?.edit()?.clear()?.apply() }
        runCatching { plain.edit().clear().apply() }
    }
}
