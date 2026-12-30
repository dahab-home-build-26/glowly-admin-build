package com.glowly.admin

import android.Manifest
import android.content.Context
import android.widget.Toast
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class OrderRow(
    val id: String,
    val ref: String,
    val name: String,
    val phone: String,
    val status: String,
    val total: String,
    val source: String,
    val whenText: String,
    val json: JSONObject
)

/** منصة الأوردر: القيم المعروفة بس بتتحول لعربي، وأي قيمة غريبة بترجع فاضية (تتعرض «غير مسجّل»). */
internal fun platformAr(s: String): String = when (s.trim().lowercase()) {
    "whatsapp", "wa", "واتساب", "واتس اب" -> "واتساب"
    "tiktok", "tik tok", "تيك توك", "تيكتوك" -> "تيك توك"
    "messenger", "mssg", "ماسنجر", "مسنجر" -> "ماسنجر"
    "facebook", "fb", "فيسبوك", "فيس بوك" -> "فيسبوك"
    "instagram", "ig", "انستجرام", "إنستجرام" -> "انستجرام"
    "site", "website", "web", "store", "السايت", "الموقع" -> "السايت"
    else -> ""
}

internal fun sourceAr(s: String): String = platformAr(s)

internal fun parseOrders(arr: JSONArray): List<OrderRow> {
    val out = mutableListOf<OrderRow>()
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val id = o.s("id")
        val ref = o.s("ref").ifBlank {
            o.s("code").ifBlank { if (id.isBlank()) "—" else "GLW-$id" }
        }
        val name = o.s("name").ifBlank { o.s("customer_name") }
        val phone = o.s("phone").ifBlank { o.s("customer_phone") }
        val total = o.d("total")?.let { d ->
            if (d == d.toInt().toDouble()) d.toInt().toString() else d.toString()
        } ?: ""
        out.add(
            OrderRow(
                id = id,
                ref = ref,
                name = name.ifBlank { "بدون اسم" },
                phone = phone,
                status = o.s("status"),
                total = total,
                source = o.s("source_channel").ifBlank { o.s("channel") },
                whenText = o.s("created_at").take(10),
                json = o
            )
        )
    }
    return out
}

internal suspend fun fetchOrders(store: SessionStore): List<OrderRow> = withContext(Dispatchers.IO) {
    val acc = store.access
    if (acc.isNullOrEmpty()) throw RuntimeException("مفيش جلسة")
    try {
        parseOrders(Supabase.orders(acc))
    } catch (e: Exception) {
        val rt = store.refresh
        if (rt.isNullOrEmpty()) throw e
        val pair = Supabase.refresh(rt)
        store.access = pair.first
        store.refresh = pair.second
        parseOrders(Supabase.orders(pair.first))
    }
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installCrashHandler()
        Diag.step(this, "onCreate")
        try {
            installSplashScreen()
            Diag.step(this, "splash")
        } catch (e: Throwable) {
            Diag.record(this, "installSplashScreen", e)
        }
        super.onCreate(savedInstanceState)
        Diag.step(this, "super.onCreate")
        try {
            intent?.getStringExtra("open_ref")?.let { Nav.openRef.value = it }
            Pal.dark = Prefs.dark(this)
            Pal.accent = Prefs.accent(this)
            Pal.fontScale = Prefs.fontScale(this)
            Diag.step(this, "prefs")
        } catch (e: Throwable) {
            Diag.record(this, "prefs", e)
        }
        try {
            setContent { GlowlyApp(this) }
            Diag.step(this, "setContent")
        } catch (e: Throwable) {
            Diag.record(this, "setContent", e)
            openCrashScreen(e, "setContent")
        }
    }

    /** نسخة تشخيص: أي استثناء غير متوقع يتكتب في ملف ويتعرض على الشاشة، والتطبيق مبيقفلش. */
    private fun installCrashHandler() {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e ->
            val text = runCatching { Diag.record(applicationContext, null, e) }.getOrDefault(e.toString())
            runCatching {
                startActivity(
                    Intent(this, CrashActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        .putExtra("crash", text)
                )
            }
            if (text.isBlank()) prev?.uncaughtException(Thread.currentThread(), e)
        }
    }

    private fun openCrashScreen(e: Throwable, step: String) {
        runCatching {
            val text = Diag.record(this, step, e)
            startActivity(
                Intent(this, CrashActivity::class.java)
                    .putExtra("crash", text)
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("open_ref")?.let { Nav.openRef.value = it }
    }
}

@Composable
fun GlowlyApp(activity: FragmentActivity) {
    val store = remember { SessionStore(activity) }
    var screen by remember { mutableStateOf(if (store.isLoggedIn) "main" else "login") }
    var lastBackAt by remember { mutableStateOf(0L) }
    var tab by remember { mutableStateOf("today") }
    var overlay by remember { mutableStateOf<String?>(null) }
    var openCustomer by remember { mutableStateOf<Customer?>(null) }
    var lastSync by remember { mutableStateOf("") }
    var productsFilter by remember { mutableStateOf<String?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var orders by remember { mutableStateOf<List<OrderRow>>(emptyList()) }
    var products by remember { mutableStateOf<List<ProductRow>>(emptyList()) }
    var costs by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    var monthExpenses by remember { mutableStateOf<Double?>(0.0) }
    var categories by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var reloadKey by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    // أول ما الشبكة ترجع: الطابور بيتزامن لوحده والتطبيق بيحدّث من غير تدخّل
    LaunchedEffect(Unit) {
        Net.watch(ctx) {
            if (screen == "main" && !syncing && (Cache.pendingCount(ctx) > 0 || orders.isEmpty())) {
                Diag.step(ctx, "net:online:autosync")
                syncing = true
                lastSync = nowClock()
                reloadKey++
            }
        }
    }

    LaunchedEffect(Unit) {
        AndroidOrderNotifier.ensureChannel(ctx)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }

    LaunchedEffect(screen, reloadKey) {
        if (screen != "main") return@LaunchedEffect
        Diag.step(ctx, "main:load:start")
        // تحميل عند الحاجة فقط (N-42): مفيش بولينج كل ٢٠ ثانية.
        loading = true
        try {
            orders = fetchOrders(store)
            runCatching { Cache.put(ctx, "orders", orders.map { it.json }.joinToString(",", "[", "]")) }
            error = null
        } catch (e: Exception) {
            // أوف لاين: نفتح من الكاش المحلي بدل شاشة فاضية
            if (orders.isEmpty()) {
                runCatching {
                    Cache.get(ctx, "orders")?.let { cached ->
                        val arr = org.json.JSONArray(cached)
                        if (arr.length() > 0) { orders = parseOrders(arr); loading = false }
                    }
                }
            }
            error = if (orders.isEmpty()) e.message else null
        }
        // مزامنة أي تعديلات كانت مستنية (بعد ما الشاشة ظهرت)
        runCatching { withContext(Dispatchers.IO) { Cache.flush(ctx, store.access) } }
        try {
            products = fetchProducts(store)
            runCatching {
                val arr = org.json.JSONArray()
                products.forEach { arr.put(it.json) }
                Cache.put(ctx, "products", arr.toString())
            }
        } catch (e: Exception) {
            // المنتجات مش حرجة لشاشة اليوم
        }
        try {
            costs = withContext(Dispatchers.IO) {
                val acc = store.access ?: throw RuntimeException("مفيش جلسة")
                Supabase.costs(acc)
            }
        } catch (e: Exception) {
            // التكاليف اختيارية — من غيرها المكسب يبقى «غير محسوب»
        }
        try {
            monthExpenses = withContext(Dispatchers.IO) {
                val acc = store.access ?: throw RuntimeException("مفيش جلسة")
                val start = java.time.LocalDate.now().withDayOfMonth(1).toString()
                Supabase.expenses(acc, start)
            }
        } catch (e: Exception) {
            monthExpenses = null
        }
        try {
            categories = withContext(Dispatchers.IO) {
                val acc = store.access ?: throw RuntimeException("مفيش جلسة")
                Supabase.categories(acc)
            }
        } catch (e: Exception) {
            categories = emptyList()
        }
        loading = false
        syncing = false
    }

    // رجوع الأندرويد: من أي تبويب → «النهاردة»، ومن النهاردة → ضغطتين للخروج
    androidx.activity.compose.BackHandler(enabled = screen == "main") {
        if (tab != "today") {
            tab = "today"
        } else {
            val now = System.currentTimeMillis()
            if (now - lastBackAt < 2000) {
                activity.finish()
            } else {
                lastBackAt = now
                Toast.makeText(ctx, "دوسي رجوع تاني عشان تقفلي التطبيق", Toast.LENGTH_SHORT).show()
            }
        }
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalDensity provides Density(LocalDensity.current.density, Pal.fontScale)
    ) {
      MaterialTheme(typography = GlowlyTypography) {
        Surface(color = Color.Transparent, modifier = Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Bg, BgMid, BgBottom))
        )) {
            when (screen) {
                "login" -> LoginScreen(store) { Diag.step(ctx, "login:ok"); screen = "main" }
                "lock" -> if (Prefs.lockOnOpen(activity)) {
                    LockScreen(
                        activity,
                        onUnlock = { Diag.step(ctx, "lock:unlocked"); screen = "main" },
                        onPassword = { screen = "login" }
                    )
                } else {
                    // البصمة اختيارية ومقفولة افتراضيًا: أي محاولة قفل بتروح للهوم مباشرة
                    Diag.step(ctx, "lock:skipped")
                    screen = "main"
                    Box(Modifier.fillMaxSize())
                }
                else -> Box(Modifier.fillMaxSize()) {
                    val detailOpen by Nav.detailOpen.collectAsState()
                    val overlayOpen = overlay != null || openCustomer != null
                    LaunchedEffect(overlayOpen) { Nav.detailOpen.value = overlayOpen }
                    if (overlay != null || openCustomer != null) {
                        Column(Modifier.fillMaxSize()) {
                            when (overlay) {
                                "search" -> SearchScreen(
                                    orders = orders,
                                    products = products,
                                    onBack = { overlay = null },
                                    onOpenOrder = { o -> overlay = null; tab = "orders"; Nav.openRef.value = o.ref },
                                    onOpenProduct = { p -> overlay = null; tab = "products" },
                                    onOpenCustomer = { c -> overlay = null; openCustomer = c }
                                )
                                "payments" -> PaymentsScreen(orders, onBack = { overlay = null })
                                "summary" -> SummaryScreen(orders, costs, onBack = { overlay = null })
                                "wa" -> WaMessagesScreen(onBack = { overlay = null })
                                "appearance" -> AppearanceScreen(onBack = { overlay = null })
                                "help" -> HelpScreen(onBack = { overlay = null })
                                "store" -> StoreDataScreen(
                                    store = store,
                                    ordersCount = orders.size,
                                    productsCount = products.size,
                                    customersCount = buildCustomers(orders).size,
                                    costsCount = costs.size,
                                    versionName = BuildConfig.VERSION_NAME,
                                    lastSync = lastSync,
                                    onBack = { overlay = null }
                                )
                                "coupons" -> CouponsScreen(store, onBack = { overlay = null })
                                "reviews" -> ReviewsScreen(store, onBack = { overlay = null })
                                "shipping" -> ShippingScreen(
                                    orders = orders,
                                    onBack = { overlay = null },
                                    onOpenOrder = { o -> overlay = null; tab = "orders"; Nav.openRef.value = o.ref }
                                )
                                "settings" -> SettingsScreen(
                                    ordersCount = orders.size,
                                    productsCount = products.size,
                                    customersCount = buildCustomers(orders).size,
                                    versionName = BuildConfig.VERSION_NAME,
                                    onBack = { overlay = null },
                                    onOpenSync = { overlay = "sync" },
                                    onOpenNotifications = { overlay = "notifications" },
                                    onLogout = { store.clear(); screen = "login"; overlay = null }
                                )
                                "notifications" -> NotificationsScreen(
                                    orders = orders,
                                    products = products,
                                    onBack = { overlay = "settings" },
                                    onOpenOrder = { o -> overlay = null; tab = "orders"; Nav.openRef.value = o.ref },
                                    onOpenProducts = { overlay = null; productsFilter = "noprice"; tab = "products" }
                                )
                                "sync" -> SyncScreen(
                                    ordersCount = orders.size,
                                    productsCount = products.size,
                                    customersCount = buildCustomers(orders).size,
                                    lastSync = lastSync,
                                    syncing = syncing,
                                    onBack = { overlay = "settings" },
                                    onSync = {
                                        syncing = true
                                        reloadKey++
                                        lastSync = nowClock()
                                        MainScope().launch {
                                            delay(1200)
                                            syncing = false
                                        }
                                    }
                                )
                                else -> openCustomer?.let { c ->
                                    CustomerFileScreen(
                                        customer = c,
                                        orders = orders,
                                        onBack = { openCustomer = null },
                                        onOpenOrder = { o -> openCustomer = null; tab = "orders"; Nav.openRef.value = o.ref }
                                    )
                                }
                            }
                        }
                        return@Box
                    }
                    Column(Modifier.fillMaxSize().padding(bottom = if (detailOpen) 0.dp else 96.dp)) {
                        when (tab) {
                            "today" -> TodayScreen(
                                orders = orders,
                                products = products,
                                costs = costs,
                                monthExpenses = monthExpenses,
                                loading = loading,
                                error = error,
                                onTab = { tab = it },
                                onRetry = { reloadKey++ }
                            )
                            "products" -> ProductsScreen(store, costs = costs, categories = categories, initialFilter = productsFilter)
                            "ideas" -> IdeasScreen(store)
                            "categories" -> CategoriesScreen(store, products) { overlay = null }
                            "shipprep" -> ShipPrepScreen(store, orders, onChanged = { orders = it }) { overlay = null }
                            "govprices" -> GovPricesScreen(store, orders) { overlay = null }
                            "profit" -> ProfitScreen(store, orders, costs, onChanged = { orders = it }) { overlay = null }
                            "netdiag" -> NetDiagScreen { overlay = null }
                            "customers" -> CustomersScreen(store, orders, loading) { c -> openCustomer = c }
                            "more" -> MoreScreen(store, onLogout = { store.clear(); screen = "login" }, onOpen = { overlay = it })
                            else -> OrdersScreen(
                                store = store,
                                orders = orders,
                                loading = loading,
                                error = error,
                                costs = costs,
                                products = products,
                                onChanged = { updated -> orders = updated },
                                onRefresh = { reloadKey++ }
                            )
                        }
                    }
                    if (!detailOpen) {
                        FloatingTabBar(
                            tab = tab,
                            newCount = orders.count { it.status.equals("new", true) },
                            onPick = { tab = it },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }
        }
      }
    }
}

@Composable
fun FloatingTabBar(tab: String, newCount: Int, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    // ترتيب وأيقونات ميوز (TABS + TAB_ICONS)
    val tabs = listOf(
        Triple("today", "النهاردة", MuseIcons.tab_home),
        Triple("orders", "الأوردرات", MuseIcons.tab_orders),
        Triple("customers", "العميلات", MuseIcons.tab_customers),
        Triple("products", "المنتجات", MuseIcons.tab_products),
        Triple("ideas", "الأفكار", MuseIcons.tab_ideas),
        Triple("more", "المزيد", MuseIcons.gear)
    )
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 18.dp)
            .height(68.dp)
            .shadow(16.dp, RoundedCornerShape(999.dp), clip = false)
            .background(Surface, RoundedCornerShape(999.dp))
            .border(1.dp, Border, RoundedCornerShape(999.dp))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        tabs.forEach { (key, label, icon) ->
            val on = tab == key
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (on) {
                    Box(
                        Modifier.size(50.dp).background(Accent, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, label, tint = Color.White, modifier = Modifier.size(25.dp))
                    }
                } else {
                    Box(Modifier.size(46.dp).clip(CircleShape).clickable { onPick(key) },
                        contentAlignment = Alignment.Center) {
                        Box {
                            Icon(icon, label, tint = Text1.copy(alpha = 0.72f), modifier = Modifier.size(24.dp))
                            if (key == "orders" && newCount > 0) {
                                Box(
                                    Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-2).dp)
                                        .size(8.dp).background(Color(0xFFD14343), CircleShape)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ScreenHeader(title: String, subtitle: String?, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Text1, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            if (subtitle != null) Text(subtitle, color = Text2, fontSize = 13.sp)
        }
        trailing?.invoke()
    }
}

@Composable
fun EmptyState(title: String, body: String, action: (@Composable () -> Unit)? = null) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier.size(88.dp).background(Surface2, RoundedCornerShape(44.dp)),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.List, contentDescription = null, tint = Text3, modifier = Modifier.size(40.dp)) }
        Spacer(Modifier.height(16.dp))
        Text(title, color = Text1, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(body, color = Text2, fontSize = 14.sp, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            action()
        }
    }
}

@Composable
fun LockScreen(activity: FragmentActivity, onUnlock: () -> Unit, onPassword: () -> Unit) {
    var asked by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }

    fun ask() {
        Diag.step(activity, "lock:ask:start")
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onUnlock()
                }
                override fun onAuthenticationError(code: Int, msg: CharSequence) {
                    note = msg.toString()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("افتحي ببصمتك")
            .setSubtitle("جلوِي")
            .setNegativeButtonText("استخدمي الباسورد")
            .build()
        prompt.authenticate(info)
    }

    LaunchedEffect(Unit) {
        if (!asked) {
            asked = true
            delay(300)
            Diag.step(activity, "lock:shown")
            runCatching { ask() }.onFailure {
                Diag.record(activity, "lock:ask", it)
                note = "البصمة مش متاحة على الجهاز ده"
            }
        }
    }

    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier.size(96.dp).background(Accent, RoundedCornerShape(28.dp)),
            contentAlignment = Alignment.Center
        ) { Text("ج", color = OnAccent, fontSize = 44.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(24.dp))
        Text("أهلاً يا منار", color = Text1, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("افتحي ببصمتك", color = Text2, fontSize = 15.sp)
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = { runCatching { ask() }.onFailure { note = "البصمة مش متاحة" } },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent)
        ) { Text("لمسي الحساس", color = OnAccent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        Spacer(Modifier.height(12.dp))
        Text(
            "أو اكتبي الباسورد",
            color = Text2,
            fontSize = 14.sp,
            modifier = Modifier.clickable { onPassword() }.padding(12.dp)
        )
        note?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = Text3, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun LoginScreen(store: SessionStore, onDone: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var email by remember { mutableStateOf(store.email ?: "") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showDiag by remember { mutableStateOf(false) }

    if (showDiag) {
        NetDiagScreen(onBack = { showDiag = false })
        return
    }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier.size(88.dp).background(Accent, RoundedCornerShape(26.dp)),
            contentAlignment = Alignment.Center
        ) { Text("ج", color = OnAccent, fontSize = 40.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(20.dp))
        Text("أهلاً بيكي يا منار", color = Text1, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text("دخول بحساب المتجر", color = Text2, fontSize = 14.sp)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("الإيميل") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("الباسورد") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                if (busy) return@Button
                busy = true
                error = null
                MainScope().launch {
                    try {
                        val pair = withContext(Dispatchers.IO) { Supabase.login(email.trim(), password) }
                        store.access = pair.first
                        store.refresh = pair.second
                        store.email = email.trim()
                        onDone()
                    } catch (e: Exception) {
                        val msg = (e.message ?: "").lowercase()
                        val netIssue = e is java.net.UnknownHostException ||
                            msg.contains("hostname") || msg.contains("unable to resolve") ||
                            msg.contains("no address associated") || msg.contains("failed to connect") ||
                            msg.contains("timeout") || msg.contains("timed out")
                        if (netIssue) {
                            // مشكلة شبكة/DNS — نعرض التشخيص بدل ما نقفل أو نلفّ وندور
                            Diag.record(ctx, "login:network", e)
                            showDiag = true
                        } else {
                            error = "مش قادر أدخّلك: " + (e.message ?: "")
                        }
                    } finally {
                        busy = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent)
        ) { Text(if (busy) "بيدخل…" else "دخول", color = OnAccent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = StLateFg, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
    }
}

