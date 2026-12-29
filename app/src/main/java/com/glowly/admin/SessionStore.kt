package com.glowly.admin

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class SessionStore(ctx: Context) {
    // Encrypted prefs need the Android keystore. On devices (and test hosts) where it is
    // unavailable we still let the app run rather than crash on launch.
    private val prefs = runCatching {
        val key = MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            ctx, "glowly_session", key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        ) as android.content.SharedPreferences
    }.getOrElse { ctx.getSharedPreferences("glowly_session_plain", Context.MODE_PRIVATE) }

    var access: String?
        get() = prefs.getString("access", null)
        set(v) { prefs.edit().putString("access", v).apply() }

    var refresh: String?
        get() = prefs.getString("refresh", null)
        set(v) { prefs.edit().putString("refresh", v).apply() }

    var email: String?
        get() = prefs.getString("email", null)
        set(v) { prefs.edit().putString("email", v).apply() }

    val isLoggedIn: Boolean get() = !refresh.isNullOrEmpty()

    fun clear() { prefs.edit().clear().apply() }
}
