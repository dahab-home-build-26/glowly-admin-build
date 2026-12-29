package com.glowly.admin

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper

/**
 * مراقبة الشبكة: بينبّه على المين-ثريد لما النت يرجع،
 * عشان طابور التعديلات يتزامن لوحده من غير ما المستخدمة تعمل حاجة.
 */
object Net {
    private var callback: ConnectivityManager.NetworkCallback? = null
    private val main = Handler(Looper.getMainLooper())

    fun watch(ctx: Context, onOnline: () -> Unit) {
        if (callback != null) return
        val cm = ctx.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                main.post { runCatching { onOnline() } }
            }
        }
        val ok = runCatching { cm.registerDefaultNetworkCallback(cb) }.isSuccess
        if (ok) callback = cb
    }

    fun stop(ctx: Context) {
        val cb = callback ?: return
        val cm = ctx.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        runCatching { cm?.unregisterNetworkCallback(cb) }
        callback = null
    }
}
