package com.glowly.admin

import com.glowly.admin.BuildConfig

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-mdpi")
class ShotTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun order(
        id: String, ref: String, name: String, phone: String,
        status: String, total: String, source: String, day: String
    ): OrderRow {
        val j = JSONObject()
        j.put("id", id); j.put("ref", ref); j.put("name", name)
        j.put("phone", phone); j.put("status", status); j.put("total", total.toDouble())
        j.put("channel", source); j.put("created_at", day)
        return OrderRow(id, ref, name, phone, status, total, source, day, j)
    }

    private fun iso(hoursAgo: Long): String =
        java.time.OffsetDateTime.now().minusHours(hoursAgo).toString()

    private fun rich(
        id: String, ref: String, name: String, phone: String, status: String,
        total: String, source: String, hoursAgo: Long, items: String, paid: Boolean, gift: Boolean = false
    ): OrderRow {
        val j = JSONObject()
        j.put("id", id); j.put("ref", ref); j.put("name", name); j.put("phone", phone)
        j.put("status", status); j.put("total", total.toDouble()); j.put("channel", source)
        j.put("created_at", iso(hoursAgo))
        j.put("items", items)
        j.put("address", "١٢ شارع مصطفى النحاس، مدينة نصر، الدور ٣، شقة ٧")
        j.put("city", "القاهرة")
        j.put("ship_cost", 35.0)
        j.put("upfront", if (paid) total.toDouble() else 0.0)
        j.put("rest", if (paid) 0.0 else total.toDouble())
        val arr = JSONArray()
        items.split(" + ").forEach { n ->
            arr.put(JSONObject().put("name", n).put("qty", 1).put("price", (total.toDouble() - 35.0) / items.split(" + ").size))
        }
        j.put("items_json", arr.toString())
        j.put("pay_mode", if (paid) "transfer" else "cod")
        if (gift) j.put("gift", true)
        if (ref == "GLW-1247") {
            j.put("review_screenshot_url", "https://glowly-store.pages.dev/orders/proof-1247.jpg")
            j.put("order_date", "2026-12-27T10:00:00Z")
        }
        return OrderRow(id, ref, name, phone, status, total, source, iso(hoursAgo), j)
    }

    private val sample = listOf(
        rich("1", "GLW-1247", "سارة عبد الرحمن", "01023457812", "new", "498", "site", 2, "شنطة جلد + طرحة قطن", false, gift = true),
        rich("2", "GLW-1246", "مي محمود", "01198764320", "new", "384", "whatsapp", 5, "طقم Pandora", true),
        rich("3", "GLW-1245", "هبة صابر", "01276543219", "confirmed", "650", "instagram", 8, "محفظة savfox + كارت", false),
        rich("4", "GLW-1244", "نورهان فتحي", "01555123498", "shipped", "520", "tiktok", 30, "انسيال عيون", true),
        rich("5", "GLW-1243", "أمنية سيد", "01088776655", "delivered", "210", "site", 96, "سلسلة فضة", true),
        rich("6", "GLW-1240", "منة الله رأفت", "01122334455", "new", "760", "site", 120, "طقم كامل", false)
    )

    // أوردر بقيم null — للتأكد إن مفيش "null" بتظهر على الشاشة
    private val nullOrder: OrderRow = rich(
        "7", "GLW-1250", "عبدالله حسن محمد ربيع", "01226508319", "new", "265", "tiktok", 5, "سلسلة فضة", false
    ).let { base ->
        val j = base.json
        j.put("expected_from", "2027-01-03"); j.put("expected_to", "2027-01-05")
        j.put("engraving_name", JSONObject.NULL); j.put("custom_note", JSONObject.NULL)
        j.put("product_type", JSONObject.NULL); j.put("city", JSONObject.NULL)
        j.put("review_screenshot_url", JSONObject.NULL)
        j.put("address", "شارع الإدارة الهندسية، عند مسجد المحمدي — بني سويف")
        OrderRow(base.id, base.ref, base.name, base.phone, base.status, base.total, base.source, base.whenText, j)
    }

    private fun dump(name: String, view: View, w: Int, h: Int, strip: Boolean = true) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFEDF4F0.toInt())
        view.draw(c)
        if (strip) {
            // شريط واضح: أي سكرين فيه داتا تجربة لازم يبان عليه
            val barPaint = android.graphics.Paint().apply { color = 0xFFFBE0DC.toInt() }
            c.drawRect(0f, h - 38f, w.toFloat(), h.toFloat(), barPaint)
            val label = android.graphics.Paint().apply {
                color = 0xFFA03028.toInt(); textSize = 26f; isAntiAlias = true
            }
            c.drawText("بيانات تجربة — مش بيانات حقيقية", 14f, h - 11f, label)
        }
        val out = File("/tmp/shots").apply { mkdirs() }.resolve("$name.png")
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shot(name: String, tab: String, badge: Int = 0, height: Int = 844, content: @Composable () -> Unit) {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(typography = GlowlyTypography) {
                    Surface(color = Bg, modifier = Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize()) {
                            Column(Modifier.fillMaxSize().padding(bottom = 96.dp)) { content() }
                            FloatingTabBar(tab, badge, {}, Modifier.align(Alignment.BottomCenter))
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val root = rule.activity.findViewById<View>(android.R.id.content)
        dump(name, root, 390, height)
    }

    @Test
    fun today() = shot("01-today", "today") { TodayScreen(orders = sample, products = products, loading = false, error = null, onTab = {}, onRetry = {}) }

    @Test
    fun todayTall() = shot("10-today-tall", "today", height = 1500) { TodayScreen(orders = sample, products = products, loading = false, error = null, onTab = {}, onRetry = {}) }

    @Test
    fun todayLoading() = shot("02-today-loading", "today") { TodayScreen(orders = emptyList(), products = emptyList(), loading = true, error = null, onTab = {}, onRetry = {}) }

    @Test
    fun orders() {
        val store = SessionStore(rule.activity)
        shot("03-orders", "orders", 2) { OrdersScreen(store, sample, false, null) {} }
    }

    @Test
    fun newCustomer() = shotFull("39-new-customer", 900) {
        NewCustomerSheet(store = SessionStore(rule.activity), onClose = {}, onSaved = {})
    }

    @Test
    fun deleteProductConfirm() = shotFull("40-product-delete", 560) {
        HideProductDialog(onConfirm = {}, onDismiss = {})
    }

    @Test
    fun profitRealNine() {
        fun realRow(ref: String, total: Double, paid: Double, cost: Double?, charged: Double?, shipPaid: Double?): OrderRow {
            val j = JSONObject()
            j.put("ref", ref)
            j.put("total", total)
            j.put("paid_amount", paid)
            j.put("upfront", paid)
            j.put("deposit_amount", if (paid > 0) paid else JSONObject.NULL)
            j.put("product_cost", cost ?: JSONObject.NULL)
            j.put("ship_cost", charged ?: JSONObject.NULL)
            j.put("ship_paid", shipPaid ?: JSONObject.NULL)
            j.put("status", "confirmed")
            j.put("created_at", iso(3))
            return OrderRow(ref, ref, "عميلة", "01000000000", "confirmed", "%.0f".format(total), "whatsapp", "", j)
        }
        val nine = listOf(
            realRow("GLW-4820", 260.0, 90.0, 100.0, 80.0, null),
            realRow("GLW-6307", 290.0, 150.0, 100.0, 120.0, null),
            realRow("GLW-3578", 250.0, 80.0, 100.0, 70.0, null),
            realRow("GLW-6053", 265.0, 90.0, 100.0, 85.0, null),
            realRow("GLW-1347", 250.0, 100.0, 100.0, 80.0, null),
            realRow("GLW-6308", 620.0, 200.0, 385.0, 70.0, null),
            realRow("GLW-7412", 290.0, 290.0, 100.0, 110.0, null),
            realRow("GLW-2659", 240.0, 0.0, 80.0, 80.0, 80.0),
            realRow("GLW-371240", 245.0, 0.0, null, 65.0, null)
        )
        shotFullReal("41-profit-real", 1750) {
            ProfitScreen(
                store = SessionStore(rule.activity),
                orders = nine,
                costs = emptyMap(),
                onChanged = {},
                onBack = {}
            )
        }
    }

    @Test
    fun profitScreen() {
        // البنود في الفيكستشر بالاسم مش بالـid، فالتكاليف بتتحط بالاسم
        val fixtureCosts = sample.flatMap { o ->
            val arr = runCatching { JSONArray(o.json.s("items_json")) }.getOrNull() ?: JSONArray()
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() } }
        }.distinct().associateWith { 100.0 }
        shotFull("38-profit", 1500) {
            ProfitScreen(
                store = SessionStore(rule.activity),
                orders = sample,
                costs = fixtureCosts,
                onChanged = {},
                onBack = {}
            )
        }
    }

    @Test
    fun newOrder() = shotFull("37-new-order", 1700) {
        NewOrderScreen(
            store = SessionStore(rule.activity),
            products = products,
            costs = products.associate { it.id to 120.0 },
            onCreated = {},
            onBack = {}
        )
    }

    private fun shotFull(name: String, height: Int = 844, content: @Composable () -> Unit) {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(typography = GlowlyTypography) {
                    Surface(color = Bg, modifier = Modifier.fillMaxSize()) { content() }
                }
            }
        }
        runCatching { rule.waitForIdle() }
        dump(name, rule.activity.findViewById(android.R.id.content), 390, height)
    }

    /** نفس shotFull بس من غير شريط «بيانات تجربة» — للأرقام الحقيقية */
    private fun shotFullReal(name: String, height: Int = 844, content: @Composable () -> Unit) {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(typography = GlowlyTypography) {
                    Surface(color = Bg, modifier = Modifier.fillMaxSize()) { content() }
                }
            }
        }
        runCatching { rule.waitForIdle() }
        dump(name, rule.activity.findViewById(android.R.id.content), 390, height, strip = false)
    }

    private fun shotReal(name: String, height: Int = 844, content: @Composable () -> Unit) {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(typography = GlowlyTypography) {
                    Surface(color = Bg, modifier = Modifier.fillMaxSize()) { content() }
                }
            }
        }
        runCatching { rule.waitForIdle() }
        dump(name, rule.activity.findViewById(android.R.id.content), 390, height, strip = false)
    }

    private fun shotNoIdle(name: String, height: Int = 844, content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(typography = GlowlyTypography) {
                    Surface(color = Bg, modifier = Modifier.fillMaxSize()) { content() }
                }
            }
        }
        runCatching { rule.mainClock.advanceTimeBy(300) }
        dump(name, rule.activity.findViewById(android.R.id.content), 390, height)
        rule.mainClock.autoAdvance = true
    }

    @Test
    fun cancelDialog() {
        val store = SessionStore(rule.activity)
        shotFull("33-cancel-dialog", 520) {
            Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                CancelOrderBody(busy = false, error = "", onDismiss = {}, onConfirm = {})
            }
        }
    }

    @Test
    fun shipDialog() {
        val store = SessionStore(rule.activity)
        shotNoIdle("34-ship-dialog", 620) {
            Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                ShipDetailsBody(
                    initialCourier = "أرامكس", initialTracking = "AWB-77120",
                    busy = false, error = "", onDismiss = {}, onSave = { _, _ -> }
                )
            }
        }
    }

    @Test
    fun storeUpToDate() {
        shotFull("35-store-uptodate", 1150) {
            StoreDataScreen(
                store = null,
                previewRelease = JSONObject().put("version_code", BuildConfig.VERSION_CODE)
                    .put("version_name", BuildConfig.VERSION_NAME)
                    .put("apk_path", "releases/glowly-admin.apk"),
                ordersCount = sample.size, productsCount = products.size, customersCount = 6,
                costsCount = 3, versionName = BuildConfig.VERSION_NAME, lastSync = "", onBack = {}
            )
        }
    }

    @Test
    fun storeNewer() {
        shotFull("36-store-newer", 1150) {
            StoreDataScreen(
                store = null,
                previewRelease = JSONObject().put("version_code", BuildConfig.VERSION_CODE + 1)
                    .put("version_name", "2.6.0")
                    .put("apk_path", "releases/glowly-admin.apk"),
                ordersCount = sample.size, productsCount = products.size, customersCount = 6,
                costsCount = 3, versionName = BuildConfig.VERSION_NAME, lastSync = "", onBack = {}
            )
        }
    }

    @Test
    fun ideasReal() = shotReal("31-ideas-real-empty", 844) { IdeasScreen(null) }

    @Test
    fun ideasFixture() = shotFull("32-ideas", 900) {
        fun idea(id: String, t: String, b: String, st: String) = JSONObject()
            .put("id", id).put("title", t).put("body", b).put("status", st)
        IdeasScreen(
            null,
            preview = listOf(
                idea("1", "سلسلة بالاسم بالعربي", "الطلب عليها كتير في التعليقات، نجربها بخط عربي.", "working"),
                idea("2", "بوكس هدية للعيد", "بوكس فيه سلسلة + كارت مكتوب، سعر 450.", "new"),
                idea("3", "عرض اتنين بواحد على الحلق", "اتعمل في يوليو وجاب أوردرات.", "done")
            )
        )
    }

    @Test
    fun appearanceScreen() = shotReal("27-appearance", 1120) { AppearanceScreen({}) }

    @Test
    fun appearanceDarkScreen() {
        Pal.dark = true
        Pal.accent = 2
        shotReal("28-appearance-dark", 1120) { AppearanceScreen({}) }
        Pal.dark = false
        Pal.accent = 0
    }

    @Test
    fun helpScreen() = shotReal("29-help", 1250) { HelpScreen({}) }

    @Test
    fun todayRealEmpty() = shotReal("30-today-real-empty", 844) {
        Column(Modifier.fillMaxSize()) {
            TodayScreen(orders = emptyList(), products = emptyList(), loading = false, error = null, onTab = {}, onRetry = {})
        }
    }

    @Test
    fun orderDetail() {
        val store = SessionStore(rule.activity)
        shotFull("05-order-detail", 1500) { OrderDetailScreen(sample[0], store, onBack = {}, onChanged = {}) }
    }

    @Test
    fun searchScreen() = shotFull("15-search", 1000) {
        SearchScreen(sample, products, {}, {}, {}, {})
    }

    @Test
    fun customerFile() = shotFull("16-customer-file", 1000) {
        CustomerFileScreen(
            buildCustomers(sample).first { it.name == "سارة عبد الرحمن" },
            sample, {}, {}
        )
    }

    @Test
    fun settingsScreen() = shotFull("17-settings", 1300) {
        SettingsScreen(sample.size, products.size, buildCustomers(sample).size, BuildConfig.VERSION_NAME, {}, {}, {}, {})
    }

    @Test
    fun notificationsScreen() = shotFull("18-notifications", 1000) {
        NotificationsScreen(sample, products, {}, {}, {})
    }

    private val couponsFixture = listOf(
        JSONObject().put("id", "c1").put("code", "GLOW10").put("kind", "percent").put("value", 10)
            .put("min_order", 300).put("max_uses", 50).put("used_count", 12).put("active", true)
            .put("expires_at", "2027-01-31"),
        JSONObject().put("id", "c2").put("code", "WELCOME50").put("kind", "fixed").put("value", 50)
            .put("min_order", 400).put("used_count", 3).put("active", true),
        JSONObject().put("id", "c3").put("code", "EID25").put("kind", "percent").put("value", 25)
            .put("used_count", 0).put("active", false).put("expires_at", "2026-12-01")
    )

    private val reviewsFixture = listOf(
        JSONObject().put("id", "r1").put("rating", 5).put("customer_name", "سارة عبد الرحمن")
            .put("body", "السلسلة أحلى من الصور بكتير، والتغليف كان جميل 🤍").put("approved", false)
            .put("created_at", "2026-12-27T10:00:00Z"),
        JSONObject().put("id", "r2").put("rating", 4).put("customer_name", "مي محمود")
            .put("body", "وصلت بسرعة بس المقاس صغير شوية").put("approved", false)
            .put("created_at", "2026-12-26T10:00:00Z")
    )

    @Test
    fun summaryScreen() = shotFull("24-summary", 1500) {
        SummaryScreen(sample, emptyMap(), {})
    }

    @Test
    fun waMessagesScreen() = shotFull("25-wa-messages", 1000) {
        WaMessagesScreen({})
    }

    @Test
    fun storeScreen() = shotFull("26-store", 1000) {
        StoreDataScreen(
            store = null,
            ordersCount = sample.size,
            productsCount = products.size,
            customersCount = 6,
            costsCount = 3,
            versionName = BuildConfig.VERSION_NAME,
            lastSync = "النهاردة 4:12 م",
            onBack = {}
        )
    }

    @Test
    fun paymentsScreen() = shotFull("23-payments", 900) {
        PaymentsScreen(sample, {})
    }

    @Test
    fun couponsScreen() = shotFull("21-coupons", 900) {
        CouponsScreen(null, {}, couponsFixture)
    }

    @Test
    fun reviewsScreen() = shotFull("22-reviews", 900) {
        ReviewsScreen(null, {}, reviewsFixture)
    }

    @Test
    fun shippingScreen() = shotFull("20-shipping", 1000) {
        ShippingScreen(sample, {}, {})
    }

    @Test
    fun syncScreen() = shotFull("19-sync", 900) {
        SyncScreen(sample.size, products.size, buildCustomers(sample).size, "4:11 م", false, {}, {})
    }

    @Test
    fun addProduct() = shotFull("14-add-product", 1100) {
        AddProductScreen(
            store = SessionStore(rule.activity),
            categories = listOf("boxes" to "علب", "rings" to "خواتم", "bracelets" to "إسوارات"),
            onBack = {},
            onSaved = {}
        )
    }

    @Test
    fun orderDetailNulls() = shotFull("13-order-detail-nulls", 1500) {
        OrderDetailScreen(nullOrder, SessionStore(rule.activity), onBack = {}, onChanged = {})
    }

    @Test
    fun ordersEmpty() {
        val store = SessionStore(rule.activity)
        shot("04-orders-empty", "orders") { OrdersScreen(store, emptyList(), false, null) {} }
    }

    private fun product(id: String, name: String, price: Double, stock: Int, hidden: Boolean, photo: String): ProductRow {
        val j = JSONObject()
        j.put("id", id); j.put("title", name); j.put("price", price); j.put("stock_qty", stock)
        j.put("hidden", hidden); j.put("photo_src", photo)
        return ProductRow(id, name, price, stock, hidden, photo, j)
    }

    private val products = listOf(
        product("new-1797376037805", "طقم Pandora", 299.0, 4, false, ""),
        product("n-insial-eyes", "انسيال عيون", 0.0, 0, false, ""),
        product("n-wallet-savfox", "محفظة savfox", 0.0, 12, true, "")
    )

    // فيكسشر ببيانات مصطنعة — للاختبار بس (مش في التطبيق)
    @Test
    fun productsWithCosts() = shotFull("11-products-costs", 1100) {
        ProductsScreen(
            store = SessionStore(rule.activity),
            initial = products,
            costs = mapOf("new-1797376037805" to 150.0),
            categories = listOf("boxes" to "علب", "rings" to "خواتم", "bracelets" to "إسوارات")
        )
    }

    @Test
    fun productEditWithCategories() = shotFull("12-product-edit-cat", 1500) {
        ProductEditScreen(
            product = products[0],
            store = SessionStore(rule.activity),
            cost = 150.0,
            categories = listOf("boxes" to "علب", "rings" to "خواتم", "bracelets" to "إسوارات"),
            onBack = {},
            onSaved = {}
        )
    }

    @Test
    fun productEdit() {
        val store = SessionStore(rule.activity)
        shot("07-product-edit", "products", 0, 2300) {
            ProductEditScreen(product = products[0], store = store, cost = 120.0, onBack = {}, onSaved = {})
        }
    }

    @Test
    fun productsTab() {
        val store = SessionStore(rule.activity)
        shot("06-products", "products") { ProductsScreen(store, initial = products) }
    }

    @Test
    fun customers() = shot("08-customers", "customers") { CustomersScreen(SessionStore(rule.activity), sample, false) {} }

    @Test
    fun more() {
        val store = SessionStore(rule.activity)
        shot("05-more", "more", 0, 1180) { MoreScreen(store, {}) {} }
    }
}
