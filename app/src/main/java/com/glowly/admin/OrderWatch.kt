package com.glowly.admin

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * طبقة واحدة بتقرر «فيه أوردر جديد ولا لأ».
 * أي وسيلة إشعار تانية (FCM مثلاً) بتبعت من هنا ومش بتلمس المنطق.
 */
interface NewOrderSource {
    suspend fun newOrders(store: SessionStore): List<OrderRow>
}

/** الوسيلة اللي بتوصل الإشعار. دلوقتي محلية، وبعدين FCM بنفس الشكل. */
interface OrderNotifier {
    fun notifyOrder(order: OrderRow)
}

object Nav {
    /** رقم الأوردر اللي المستخدم داس على إشعاره — التطبيق يفتح عليه */
    val openRef = MutableStateFlow<String?>(null)

    /** شاشة تفاصيل مفتوحة: التبويبات تختفي وتاخد الشاشة كلها */
    val detailOpen = MutableStateFlow(false)
}

class SeenOrders(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("glowly_seen_orders", Context.MODE_PRIVATE)

    /**
     * أول تشغيل بعد التثبيت: بنسجّل الأوردرات الموجودة من غير ما نبعت إشعار لكل واحدة
     * (وإلا منار هتتغرق بعشر إشعارات أول ما تفتح التطبيق). الإشعارات تبدأ بعد كده.
     */
    var initialized: Boolean
        get() = prefs.getBoolean("initialized", false)
        set(v) { prefs.edit().putBoolean("initialized", v).apply() }

    fun has(id: String): Boolean = prefs.getBoolean("id_$id", false)

    fun mark(id: String) {
        val e = prefs.edit().putBoolean("id_$id", true)
        val count = prefs.all.size
        if (count > 300) {
            // تنظيف: نحتفظ بآخر ٣٠٠ بس
            prefs.all.keys.filter { it.startsWith("id_") }.take(count - 300).forEach { e.remove(it) }
        }
        e.apply()
    }
}

class LocalNewOrderSource : NewOrderSource {
    override suspend fun newOrders(store: SessionStore): List<OrderRow> =
        fetchOrders(store).filter { it.status.equals("new", true) }
}

class AndroidOrderNotifier(private val ctx: Context) : OrderNotifier {
    override fun notifyOrder(order: OrderRow) {
        ensureChannel(ctx)
        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_ref", order.ref)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        else PendingIntent.FLAG_UPDATE_CURRENT
        val pi = PendingIntent.getActivity(ctx, order.ref.hashCode(), intent, flags)

        val n = buildOrderNotification(ctx, order, pi)

        try {
            NotificationManagerCompat.from(ctx).notify(order.ref.hashCode(), n)
        } catch (e: SecurityException) {
            // المستخدم رافض صلاحية الإشعارات — مفيش حاجة نعملها
        }
    }

    companion object {
        const val CHANNEL_ID = "glowly_orders"

        /** الإشعار نفسه — مفصولة عن الإرسال عشان تتختبر من غير شاشة. */
        fun buildOrderNotification(
            ctx: Context,
            order: OrderRow,
            pi: PendingIntent? = null
        ): android.app.Notification {
            val total = if (order.total.isNotBlank()) "${order.total} ج.م" else ""
            val body = listOf(order.name, total).filter { it.isNotBlank() }.joinToString(" · ")
            val b = NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notif)
                .setColor(0xFF0B7A67.toInt())
                .setContentTitle("أوردر جديد · ${order.ref}")
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
            if (pi != null) b.setContentIntent(pi)
            return b.build()
        }

        /** دورة الفحص: بترجّع عدد الإشعارات اللي اتبعتت. */
        suspend fun checkOnce(
            source: NewOrderSource,
            notifier: OrderNotifier,
            seen: SeenOrders,
            store: SessionStore
        ): Int {
            val orders = source.newOrders(store)
            var sent = 0
            val firstRun = !seen.initialized
            orders.forEach { o ->
                if (!seen.has(o.id)) {
                    if (!firstRun) {
                        notifier.notifyOrder(o)
                        sent++
                    }
                    seen.mark(o.id)
                }
            }
            if (firstRun) seen.initialized = true
            return sent
        }

        fun ensureChannel(ctx: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                    val ch = NotificationChannel(
                        CHANNEL_ID,
                        "أوردرات جديدة",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply { description = "إشعار لما أوردر جديد يدخل جلوي" }
                    mgr.createNotificationChannel(ch)
                }
            }
        }
    }
}

class OrderWatchWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val store = SessionStore(applicationContext)
        if (!store.isLoggedIn) return Result.success()

        val source: NewOrderSource = LocalNewOrderSource()
        val notifier: OrderNotifier = AndroidOrderNotifier(applicationContext)
        val seen = SeenOrders(applicationContext)

        return try {
            AndroidOrderNotifier.checkOnce(source, notifier, seen, store)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
