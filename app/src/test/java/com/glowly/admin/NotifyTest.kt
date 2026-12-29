package com.glowly.admin

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class NotifyTest {

    private fun order(id: String, ref: String, name: String, total: String): OrderRow {
        val j = JSONObject()
        j.put("id", id); j.put("ref", ref); j.put("name", name); j.put("total", total.toDouble())
        j.put("status", "new"); j.put("channel", "site")
        return OrderRow(id, ref, name, "0100", "new", total, "site", "2026-12-28", j)
    }

    @Test
    fun notificationIsWellFormed() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val o = order("1", "GLW-1247", "سارة عبد الرحمن", "498")
        val n = AndroidOrderNotifier.buildOrderNotification(ctx, o)
        assertEquals(AndroidOrderNotifier.CHANNEL_ID, n.channelId)
        assertEquals("أوردر جديد · GLW-1247", n.extras.getCharSequence("android.title")?.toString())
        assertEquals("سارة عبد الرحمن · 498 ج.م", n.extras.getCharSequence("android.text")?.toString())
        assertEquals(R.drawable.ic_notif, n.icon)
        assertEquals(android.app.Notification.PRIORITY_HIGH, n.priority)
    }

    @Test
    fun newOrderNotifiesOnceThenStaysQuiet() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val store = SessionStore(ctx)
        val seen = SeenOrders(ctx)
        val sent = mutableListOf<String>()
        val notifier = object : OrderNotifier {
            override fun notifyOrder(order: OrderRow) { sent.add(order.ref) }
        }
        val source = object : NewOrderSource {
            override suspend fun newOrders(store: SessionStore): List<OrderRow> =
                listOf(order("1", "GLW-1247", "سارة", "498"), order("2", "GLW-1246", "مي", "384"))
        }

        // أول تشغيل بعد التثبيت: بيسجّل الموجود من غير إشعارات
        assertEquals(0, AndroidOrderNotifier.checkOnce(source, notifier, seen, store))
        assertEquals(0, sent.size)

        // نفس الأوردرات تاني: مفيش إشعار مكرر
        assertEquals(0, AndroidOrderNotifier.checkOnce(source, notifier, seen, store))
        assertEquals(0, sent.size)

        // أوردر جديد فعلاً: إشعار واحد بس
        val source2 = object : NewOrderSource {
            override suspend fun newOrders(store: SessionStore): List<OrderRow> =
                listOf(order("1", "GLW-1247", "سارة", "498"), order("3", "GLW-1245", "هبة", "650"))
        }
        assertEquals(1, AndroidOrderNotifier.checkOnce(source2, notifier, seen, store))
        assertTrue(sent.contains("GLW-1245"))

        // وأوردرين جداد مرة واحدة: إشعارين
        val source3 = object : NewOrderSource {
            override suspend fun newOrders(store: SessionStore): List<OrderRow> =
                listOf(order("4", "GLW-1244", "نورهان", "520"), order("5", "GLW-1243", "أمنية", "210"))
        }
        assertEquals(2, AndroidOrderNotifier.checkOnce(source3, notifier, seen, store))
        assertEquals(3, sent.size)
    }
}
