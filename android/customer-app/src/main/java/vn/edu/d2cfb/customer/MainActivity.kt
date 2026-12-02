package vn.edu.d2cfb.customer

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import vn.edu.d2cfb.customer.LocalizedText as Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import vn.edu.d2cfb.core.format.formatVnd
import vn.edu.d2cfb.customer.merchant.MerchantScreen
import vn.edu.d2cfb.customer.merchant.MerchantViewModel
import vn.edu.d2cfb.customer.ui.theme.D2CFoodTheme
import vn.edu.d2cfb.customer.ui.theme.Danger
import vn.edu.d2cfb.customer.ui.theme.DangerSoft
import vn.edu.d2cfb.customer.ui.theme.Gold
import vn.edu.d2cfb.customer.ui.theme.GoldSoft
import vn.edu.d2cfb.customer.ui.theme.Ink
import vn.edu.d2cfb.customer.ui.theme.Success
import vn.edu.d2cfb.customer.ui.theme.SuccessSoft

class MainActivity : ComponentActivity() {
    private var canReadMenu by mutableStateOf(false)
    private var resumeTick by mutableIntStateOf(0)
    private var notificationPermissionAsked = false
    private val permissionRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        canReadMenu = hasNetworkPermission()
    }
    private val notificationPermissionRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        resumeTick++
    }

    private fun hasNetworkPermission() = Build.VERSION.SDK_INT < 37 ||
        checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED

    override fun onResume() {
        super.onResume()
        canReadMenu = hasNetworkPermission()
        resumeTick++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settingsModel: AppSettingsViewModel = viewModel()
            val settings by settingsModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(settings.notifications, settings.language) {
                PushSettings.setPreferences(this@MainActivity, settings.notifications, settings.language)
            }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !settings.darkMode
                    isAppearanceLightNavigationBars = !settings.darkMode
                }
            }
            CompositionLocalProvider(LocalAppLanguage provides settings.language) {
                D2CFoodTheme(darkTheme = settings.darkMode) {
                    Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
                        CustomerApp(Modifier.padding(padding).imePadding(), canReadMenu,
                            settingsModel, settings, requestPermission = {
                                if (Build.VERSION.SDK_INT >= 37) permissionRequest.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                            }, resumeTick = resumeTick,
                            hasNotificationPermission = { Build.VERSION.SDK_INT < 33 ||
                                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED },
                            requestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= 33 && !notificationPermissionAsked) {
                                    notificationPermissionAsked = true
                                    notificationPermissionRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            })
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerApp(
    modifier: Modifier,
    canReadMenu: Boolean,
    settingsModel: AppSettingsViewModel,
    settings: AppSettings,
    requestPermission: () -> Unit,
    resumeTick: Int,
    hasNotificationPermission: () -> Boolean,
    requestNotificationPermission: () -> Unit,
    accountModel: MerchantViewModel = viewModel(),
    cartViewModel: CartViewModel = viewModel(),
    menuViewModel: MenuViewModel = viewModel()
) {
    var selectedRole by rememberSaveable { mutableStateOf<String?>(null) }
    var registering by rememberSaveable { mutableStateOf(false) }
    var merchantSettings by rememberSaveable { mutableStateOf(false) }
    var cartReadyFor by remember { mutableStateOf<String?>(null) }
    var cartPreparationFailed by remember { mutableStateOf(false) }
    var cartRetry by remember { mutableStateOf(0) }
    val account by accountModel.state.collectAsStateWithLifecycle()
    val pushToken by PushSettings.tokenUpdates.collectAsStateWithLifecycle()
    LaunchedEffect(account.userId, settings.notifications, resumeTick, pushToken) {
        if (account.signedIn) {
            val allowed = hasNotificationPermission()
            if (settings.notifications && !allowed) requestNotificationPermission()
            accountModel.syncPush(settings.notifications && allowed)
        }
    }
    LaunchedEffect(account.signedIn) { if (!account.signedIn) merchantSettings = false }
    LaunchedEffect(account.userId, account.role, cartRetry) {
        cartReadyFor = null
        cartPreparationFailed = false
        val userId = account.userId
        val token = accountModel.customerToken()
        if (account.role == "CUSTOMER" && userId != null && token != null) {
            if (cartViewModel.prepareAccount(userId, token)) cartReadyFor = userId
            else cartPreparationFailed = true
        }
    }
    when {
        selectedRole == null -> RoleScreen(modifier) {
            accountModel.clearMessage()
            selectedRole = it
            registering = false
        }
        !canReadMenu -> Column(modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Cho phép truy cập mạng cục bộ để kết nối với API trên laptop.")
            Button(onClick = requestPermission) { Text("Cấp quyền") }
            TextButton(onClick = { selectedRole = null }) { Text("Đổi vai trò") }
        }
        !account.signedIn -> AuthScreen(
            role = selectedRole!!, registering = registering, busy = account.busy,
            message = account.message, modifier = modifier,
            onBack = { accountModel.clearMessage(); selectedRole = null },
            onModeChange = { accountModel.clearMessage(); registering = it },
            onLogin = { phone, password -> accountModel.login(selectedRole!!, phone, password) },
            onRegister = { phone, password, name, shopName, shopAddress ->
                accountModel.register(selectedRole!!, phone, password, name, shopName, shopAddress)
            }
        )
        account.role == "MERCHANT" -> if (merchantSettings) {
            SettingsScreen(accountModel, settings, settingsModel,
                onBack = { merchantSettings = false }, modifier = modifier)
        } else MerchantScreen(accountModel, modifier,
            notificationsEnabled = settings.notifications,
            lateDeliveryMinutes = settings.lateDeliveryMinutes,
            onSettings = { merchantSettings = true },
            onLogout = { merchantSettings = false; accountModel.logout() })
        cartReadyFor == account.userId -> CustomerFlow(modifier, cartViewModel, menuViewModel,
            accountModel, settingsModel, settings,
            onLogout = { cartViewModel.closeAccount(); accountModel.logout() })
        else -> Column(modifier.fillMaxSize().padding(16.dp)) {
            Text(if (cartPreparationFailed) "Không thể mở giỏ hàng. Hãy thử lại." else "Đang mở tài khoản…")
            if (cartPreparationFailed) Button(onClick = { cartRetry++ }) { Text("Thử lại") }
        }
    }
}

@Composable
private fun CustomerFlow(
    modifier: Modifier,
    cartViewModel: CartViewModel,
    menuViewModel: MenuViewModel,
    accountModel: MerchantViewModel,
    settingsModel: AppSettingsViewModel,
    settings: AppSettings,
    onLogout: () -> Unit
) {
    val nav = rememberNavController()
    val back: () -> Unit = { nav.popBackStack() }
    val openTop: (String) -> Unit = { destination ->
        nav.navigate(destination) {
            popUpTo("menu") { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val account by accountModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(account.userId) {
        if (account.profile == null) accountModel.loadProfile()
    }
    val menu by menuViewModel.state.collectAsStateWithLifecycle()
    val cartState by cartViewModel.cart.collectAsStateWithLifecycle()
    LaunchedEffect(cartState.lines?.firstOrNull()?.shopId) {
        cartState.lines?.firstOrNull()?.shopId?.let(menuViewModel::selectShop)
    }
    val checkout by cartViewModel.checkout.collectAsStateWithLifecycle()
    val lastOrderId by cartViewModel.lastOrderId.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var pendingShopId by rememberSaveable { mutableStateOf<String?>(null) }
    var observedOrder by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(checkout.order?.id, checkout.tracking?.status) {
        val id = checkout.order?.id ?: lastOrderId ?: return@LaunchedEffect
        val status = checkout.tracking?.status ?: return@LaunchedEffect
        if (observedOrder?.first == id && observedOrder?.second != status && settings.notifications) {
            snackbar.showSnackbar(localizedUi(orderStatusLabel(status), settings.language))
        }
        observedOrder = id to status
    }
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    Scaffold(modifier = modifier.fillMaxSize(), bottomBar = {
        if (route != null && !route.startsWith("menu/") && route != "settings") {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                listOf(
                    Triple("menu", "Khám phá", "⌂"),
                    Triple("cart", "Giỏ (${cartState.lines.orEmpty().sumOf { it.quantity }})", "▣"),
                    Triple("wallet", "Ví ảo", "◈"),
                    Triple("orders", "Đơn hàng", "≡")
                ).forEach { (destination, label, symbol) ->
                    NavigationBarItem(selected = route == destination, onClick = {
                        if (route != destination) {
                            if (destination == "menu") nav.popBackStack("menu", inclusive = false)
                            else openTop(destination)
                        }
                    }, icon = { Text(symbol) }, label = { Text(label) })
                }
            }
        }
    }, snackbarHost = { SnackbarHost(snackbar) }) { innerPadding ->
    NavHost(nav, startDestination = "menu", modifier = Modifier.padding(innerPadding).fillMaxSize()) {
        composable("menu") {
            LaunchedEffect(Unit) { menuViewModel.refresh() }
            val cart by cartViewModel.cart.collectAsStateWithLifecycle()
            FoodHomeScreen(
                menu, menuViewModel::refresh,
                cartCount = cart.lines.orEmpty().sumOf { it.quantity },
                onLogout = onLogout,
                openHistory = { openTop("orders") },
                openSettings = { nav.navigate("settings") },
                openCart = { openTop("cart") },
                onSelectShop = { id ->
                    if (cartState.lines.orEmpty().any { it.shopId != id }) pendingShopId = id
                    else menuViewModel.selectShop(id)
                },
                openItem = { nav.navigate("menu/${Uri.encode(it.id)}") }
            )
        }
        composable("settings") {
            SettingsScreen(accountModel, settings, settingsModel, back)
        }
        composable("menu/{itemId}") { entry ->
            val addState by cartViewModel.addState.collectAsStateWithLifecycle()
            LaunchedEffect(addState) {
                if (addState == AddState.Saved) {
                    cartViewModel.acknowledgeSave()
                    nav.navigate("cart") { popUpTo("menu") }
                }
            }
            val itemId = entry.arguments?.getString("itemId")
            val item = (menu as? MenuState.Loaded)?.shop?.items?.find { it.id == itemId }
            if (item == null) {
                // After process recreation the menu must be fetched again.
                LaunchedEffect(Unit) { nav.popBackStack("menu", inclusive = false) }
            } else {
                ItemScreen(item, addState, onBack = {
                    cartViewModel.acknowledgeSave()
                    back()
                }) { size, toppings, note ->
                    cartViewModel.add((menu as MenuState.Loaded).shop.id, item, size, toppings, note)
                }
            }
        }
        composable("cart") {
            val cart by cartViewModel.cart.collectAsStateWithLifecycle()
            val voucher by cartViewModel.voucher.collectAsStateWithLifecycle()
            val shopVouchers by cartViewModel.shopVouchers.collectAsStateWithLifecycle()
            val wallet by cartViewModel.wallet.collectAsStateWithLifecycle()
            val checkout by cartViewModel.checkout.collectAsStateWithLifecycle()
            val lastOrderId by cartViewModel.lastOrderId.collectAsStateWithLifecycle()
            val cartShopId = cart.lines?.firstOrNull()?.shopId
            LaunchedEffect(cartShopId) {
                if (cartShopId != null) cartViewModel.loadShopVouchers(cartShopId)
            }
            LaunchedEffect(Unit) { cartViewModel.refreshWallet() }
            CartScreen(cart, voucher, shopVouchers, wallet, checkout,
                defaultName = account.profile?.name.orEmpty(),
                defaultPhone = account.profile?.phone.orEmpty(),
                applyVoucher = cartViewModel::applyVoucher,
                clearVoucher = cartViewModel::clearVoucher,
                requestQuote = cartViewModel::requestQuote,
                placeOrder = cartViewModel::placeOrder,
                updateQuantity = cartViewModel::updateLineQuantity,
                clearCart = cartViewModel::clearCart,
                lastOrderId = lastOrderId,
                refreshOrder = cartViewModel::refreshOrder,
                openWallet = { openTop("wallet") },
                openHistory = { openTop("orders") },
                onBack = back)
        }
        composable("wallet") {
            LaunchedEffect(Unit) { cartViewModel.refreshWallet() }
            val wallet by cartViewModel.wallet.collectAsStateWithLifecycle()
            WalletScreen(wallet, cartViewModel::refreshWallet, cartViewModel::topupWallet, back)
        }
        composable("orders") {
            LaunchedEffect(Unit) { cartViewModel.refreshHistory() }
            val history by cartViewModel.history.collectAsStateWithLifecycle()
            LaunchedEffect(history.reorderReady) {
                if (history.reorderReady) {
                    history.reorderShopId?.let(menuViewModel::selectShop)
                    cartViewModel.consumeReorder()
                    openTop("cart")
                }
            }
            OrderHistoryScreen(history, back, cartViewModel::refreshHistory,
                cartViewModel::openOrderDetail, cartViewModel::closeOrderDetail,
                cartViewModel::submitReview, cartViewModel::reorder)
        }
    }
    }
    pendingShopId?.let { id ->
        AlertDialog(onDismissRequest = { pendingShopId = null },
            title = { Text("Đổi quán?") },
            text = { Text("Giỏ hiện tại sẽ được xóa trước khi mở quán khác.") },
            confirmButton = { Button(onClick = {
                pendingShopId = null
                scope.launch {
                    if (cartViewModel.clearForNewShop()) menuViewModel.selectShop(id)
                    else snackbar.showSnackbar("Không thể xóa giỏ. Hãy thử lại.")
                }
            }) { Text("Đổi quán") } },
            dismissButton = { TextButton(onClick = { pendingShopId = null }) { Text("Hủy") } })
    }
}

private fun dialDriver(context: Context, phone: String) {
    val clean = phone.trim()
    if (clean.isEmpty()) return
    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean"))) }
}

@Composable
internal fun OrderStatusBadge(status: String?, label: String = orderStatusLabel(status)) {
    val (bg, fg) = when (status) {
        "COMPLETED" -> SuccessSoft to Success
        "REJECTED", "DELIVERY_FAILED" -> DangerSoft to Danger
        else -> GoldSoft to Ink
    }
    Surface(color = bg, shape = RoundedCornerShape(999.dp)) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun DriverInfoBlock(driverName: String, driverPhone: String?, plate: String?) {
    val context = LocalContext.current
    val phone = driverPhone?.trim().orEmpty()
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Tài xế: $driverName${if (phone.isNotEmpty()) " · $phone" else ""}",
                    fontWeight = FontWeight.Medium)
                plate?.takeIf { it.isNotBlank() }?.let {
                    Text("Biển số: $it", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (phone.isNotEmpty()) {
                Button(
                    onClick = { dialDriver(context, phone) },
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                ) { Text("Gọi tài xế", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
private fun OrderHistoryScreen(
    history: HistoryState, onBack: () -> Unit, onRefresh: () -> Unit,
    onOpenDetail: (String) -> Unit, onCloseDetail: () -> Unit,
    onReview: (String, Int, String) -> Unit, onReorder: (String) -> Unit
) {
    var reviewingId by rememberSaveable { mutableStateOf<String?>(null) }
    var reorderId by rememberSaveable { mutableStateOf<String?>(null) }
    var rating by rememberSaveable { mutableStateOf(5) }
    var comment by rememberSaveable { mutableStateOf("") }
    val resumed = isScreenResumed()
    LaunchedEffect(resumed) {
        if (resumed) PushSettings.orderEvents.collect { onRefresh() }
    }
    LaunchedEffect(history.orders) {
        if (history.orders?.any { it.id == reviewingId && it.rating != null } == true) reviewingId = null
    }
    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) { Text("← Thực đơn") }
                    Text("Lịch sử đơn", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onRefresh) { Text("Tải lại") }
            }
            history.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (history.orders == null && history.message == null) Text("Đang tải đơn…")
            if (history.orders?.isEmpty() == true) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                ) {
                    Text("Bạn chưa có đơn hàng.", Modifier.padding(20.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(history.orders.orEmpty(), key = { it.id }) { order ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            MaterialText(order.shopName, style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold)
                            val created = runCatching { Instant.parse(order.createdAt).atZone(ZoneId.systemDefault())
                                .format(DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")) }.getOrDefault(order.createdAt)
                            Text("#${order.id.take(8)} · $created",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OrderStatusBadge(order.status)
                    }
                    order.rejectReason?.takeIf { it.isNotBlank() }?.let {
                        Surface(color = DangerSoft, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                            Text("Lý do từ chối: $it", Modifier.padding(10.dp), color = Danger)
                        }
                    }
                    Text(when (order.paymentMethod) {
                        "WALLET" -> "Đã thanh toán Ví ảo · ${formatVnd(order.total)}"
                        "PREPAID_DEMO" -> "Đã thanh toán trước (giả lập) · ${formatVnd(order.total)}"
                        else -> "Tổng COD: ${formatVnd(order.total)}"
                    }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (order.refunded) Surface(color = SuccessSoft, shape = RoundedCornerShape(12.dp)) {
                        Text(
                            if (order.paymentMethod == "WALLET")
                                "Đã hoàn tiền vào ví ảo · ${formatVnd(order.total)}"
                            else "Đã hoàn tiền (giả lập) · ${formatVnd(order.total)}",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            color = Success,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    order.driverName?.let { DriverInfoBlock(it, order.driverPhone, order.plate) }
                    if (order.status == "COMPLETED" && order.rating != null) {
                        Text("Đã đánh giá ${order.rating}/5 sao${order.reviewComment?.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onOpenDetail(order.id) },
                            enabled = !history.detailBusy,
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) { Text("Xem chi tiết") }
                        if (order.status == "COMPLETED") {
                            if (order.rating == null) OutlinedButton(
                                onClick = {
                                    rating = 5
                                    comment = ""
                                    reviewingId = order.id
                                },
                                enabled = history.busyOrderId == null,
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) { Text("Đánh giá") }
                            Button(
                                onClick = { reorderId = order.id },
                                enabled = history.busyOrderId == null,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) { Text("Đặt lại đơn", fontWeight = FontWeight.SemiBold) }
                        }
                    }
                }
            }
        }
    }
    history.selectedOrder?.let { detail ->
        AlertDialog(
            onDismissRequest = onCloseDetail,
            title = { Text("Đơn #${detail.id.take(8)}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (detail.shopName.isNotBlank()) MaterialText(detail.shopName, style = MaterialTheme.typography.titleMedium)
                    Text("Trạng thái: ${orderStatusLabel(detail.status)}")
                    DeliveryTimeline(detail.status)
                    detail.rejectReason?.takeIf { it.isNotBlank() }?.let {
                        Text("Lý do từ chối: $it", color = MaterialTheme.colorScheme.error)
                    }
                    if (detail.refunded) Text(if (detail.paymentMethod == "WALLET")
                        "Đã hoàn tiền vào ví ảo · ${formatVnd(detail.total)}"
                        else "Đã hoàn tiền (giả lập) · ${formatVnd(detail.total)}")
                    detail.driverName?.let { DriverInfoBlock(it, detail.driverPhone, detail.plate) }
                    if (detail.address.isNotBlank()) {
                        Text("Địa chỉ nhận hàng", style = MaterialTheme.typography.labelLarge)
                        MaterialText(detail.address)
                    }
                    if (detail.deliveryNote.isNotBlank()) Text("Giao hàng: ${detail.deliveryNote}")
                    if (detail.items.isNotEmpty()) {
                        HorizontalDivider()
                        detail.items.forEach { line ->
                            Text("${line.quantity} × ${line.itemName}", style = MaterialTheme.typography.titleSmall)
                            if (line.options.isNotEmpty()) {
                                MaterialText(line.options.joinToString { it.name },
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (line.note.isNotBlank()) Text("Ghi chú: ${line.note}")
                        }
                    }
                    HorizontalDivider()
                    if (detail.subtotal > 0) Text("Tiền món: ${formatVnd(detail.subtotal)}")
                    if (detail.discount > 0) Text("Giảm ${formatVnd(detail.discount)}")
                    if (detail.shippingFee > 0) Text("Phí giao hàng: ${formatVnd(detail.shippingFee)}")
                    Text("Tổng thanh toán: ${formatVnd(detail.total)}", style = MaterialTheme.typography.titleMedium)
                }
            },
            confirmButton = { TextButton(onClick = onRefresh) { Text("Cập nhật tiến độ") } },
            dismissButton = { TextButton(onClick = onCloseDetail) { Text("Đóng") } }
        )
    }
    reviewingId?.let { id ->
        AlertDialog(onDismissRequest = { if (history.busyOrderId == null) reviewingId = null },
            title = { Text("Đánh giá đơn #${id.take(8)}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Chọn số sao")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..5).forEach { star ->
                            FilterChip(selected = rating == star, onClick = { rating = star },
                                label = { Text("$star") }, enabled = history.busyOrderId == null)
                        }
                    }
                    OutlinedTextField(comment, { comment = it }, Modifier.fillMaxWidth(),
                        label = { Text("Nhận xét (không bắt buộc)") }, maxLines = 4,
                        enabled = history.busyOrderId == null)
                    if (comment.length > 500) Text("Tối đa 500 ký tự", color = MaterialTheme.colorScheme.error)
                    history.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = { Button(onClick = { onReview(id, rating, comment) },
                enabled = history.busyOrderId == null && comment.length <= 500) { Text("Gửi đánh giá") } },
            dismissButton = { TextButton(onClick = { reviewingId = null },
                enabled = history.busyOrderId == null) { Text("Hủy") } })
    }
    reorderId?.let { id ->
        AlertDialog(onDismissRequest = { reorderId = null },
            title = { Text("Đặt lại đơn #${id.take(8)}?") },
            text = { Text("Giỏ hiện tại sẽ được thay bằng các món trong đơn này, theo giá và tùy chọn hiện tại.") },
            confirmButton = { Button(onClick = { reorderId = null; onReorder(id) }) { Text("Đặt lại") } },
            dismissButton = { TextButton(onClick = { reorderId = null }) { Text("Hủy") } })
    }
}

internal fun orderStatusLabel(status: String?): String = when (status) {
    "PENDING" -> "Chờ quán xác nhận"
    "PREPARING" -> "Quán đang chuẩn bị món"
    "REJECTED" -> "Quán đã từ chối"
    "SEARCHING_DRIVER" -> "Đang tìm tài xế"
    "DRIVER_ASSIGNED" -> "Đã có tài xế"
    "DRIVER_ARRIVED" -> "Tài xế đã đến quán"
    "PICKED_UP" -> "Tài xế đã lấy món"
    "DELIVERING" -> "Đang giao hàng"
    "COMPLETED" -> "Giao hàng hoàn thành"
    "DELIVERY_FAILED" -> "Giao hàng thất bại"
    else -> "Đang tải"
}

@Composable
private fun DeliveryTimeline(status: String?) {
    if (status == "DELIVERY_FAILED") {
        Text("Giao hàng thất bại. Vui lòng liên hệ quán để được hỗ trợ.",
            color = MaterialTheme.colorScheme.error)
        return
    }
    val steps = listOf(
        "PENDING" to "Quán nhận đơn", "PREPARING" to "Đang chuẩn bị",
        "SEARCHING_DRIVER" to "Tìm tài xế", "DRIVER_ASSIGNED" to "Đã có tài xế",
        "DRIVER_ARRIVED" to "Tài xế đến quán", "PICKED_UP" to "Đã lấy món",
        "DELIVERING" to "Đang giao", "COMPLETED" to "Giao thành công"
    )
    val current = steps.indexOfFirst { it.first == status }
    if (current < 0) return
    Surface(color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("TIẾN ĐỘ ĐƠN HÀNG", style = MaterialTheme.typography.labelLarge)
            steps.forEachIndexed { index, (_, label) ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (index <= current) "●" else "○",
                        color = if (index <= current) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(label, fontWeight = if (index == current) FontWeight.Bold else FontWeight.Normal,
                        color = if (index <= current) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ItemScreen(
    item: MenuItem,
    addState: AddState,
    onBack: () -> Unit,
    onAdd: (MenuOption, List<MenuOption>, String) -> Unit
) {
    var sizeId by rememberSaveable(item.id) { mutableStateOf(item.sizes.firstOrNull()?.id) }
    var toppingIds by rememberSaveable(item.id) { mutableStateOf(arrayListOf<String>()) }
    var note by rememberSaveable(item.id) { mutableStateOf("") }
    val size = item.sizes.firstOrNull { it.id == sizeId }
    val toppings = item.toppings.filter { it.id in toppingIds }
    val itemTotal = item.price + (size?.extraPrice ?: 0) + toppings.sumOf { it.extraPrice }
    val saving = addState == AddState.Saving
    BackHandler {
        if (!saving) onBack()
    }

    Column(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        TextButton(onClick = onBack, enabled = !saving, contentPadding = PaddingValues(0.dp)) {
            Text("← Thực đơn")
        }
        Surface(
            color = Color(0xFF161412),
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FoodDishImage(
                    item = item,
                    modifier = Modifier.fillMaxWidth().height(196.dp).clip(RoundedCornerShape(20.dp)),
                    scale = ContentScale.Crop
                )
                Surface(color = Gold, shape = RoundedCornerShape(999.dp)) {
                    MaterialText(
                        item.category.uppercase(),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        color = Ink,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                MaterialText(item.name, color = Color.White,
                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                if (item.description.isNotBlank()) {
                    MaterialText(item.description, color = Color(0xFFD0CBC4))
                }
                Text("Từ ${formatVnd(item.price)}", color = Gold,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(Modifier.padding(16.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Kích cỡ (bắt buộc)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                item.sizes.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth().selectable(
                            selected = option.id == sizeId,
                            enabled = !saving,
                            role = Role.RadioButton,
                            onClick = { sizeId = option.id }
                        ).padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = option.id == sizeId, onClick = null)
                        OptionLabel(option)
                    }
                }
            }
        }

        if (item.toppings.isNotEmpty() && item.maxToppings > 0) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Topping (tùy chọn)", Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Chọn tối đa ${item.maxToppings}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    item.toppings.forEach { option ->
                        val checked = option.id in toppingIds
                        Row(
                            Modifier.fillMaxWidth().toggleable(
                                value = checked,
                                enabled = !saving && (checked || toppingIds.size < item.maxToppings),
                                role = Role.Checkbox,
                                onValueChange = {
                                    toppingIds = ArrayList(
                                        if (it) toppingIds + option.id else toppingIds - option.id
                                    )
                                }
                            ).padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            OptionLabel(option)
                        }
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Ghi chú cho bếp", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    shape = RoundedCornerShape(16.dp),
                    label = { Text("Ghi chú") },
                    placeholder = { Text("VD: Không hành, ít cay, mắm tôm riêng…") },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (addState == AddState.Failed) {
            Text("Không thể lưu giỏ. Hãy thử lại.", color = MaterialTheme.colorScheme.error)
        }
        Button(
            onClick = { size?.let { onAdd(it, toppings, note) } },
            enabled = size != null && !saving,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(27.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
        ) {
            Text(
                if (saving) "Đang lưu…" else "Thêm vào giỏ · ${formatVnd(itemTotal)}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun OptionLabel(option: MenuOption) {
    val label = if (option.extraPrice == 0L) option.name
        else "${option.name} (+${formatVnd(option.extraPrice)})"
    Text(label, Modifier.padding(start = 12.dp))
}

@Composable
private fun WalletScreen(
    wallet: WalletState, onRefresh: () -> Unit, onTopup: (Long) -> Unit, onBack: () -> Unit
) {
    val resumed = isScreenResumed()
    LaunchedEffect(resumed) {
        if (resumed) PushSettings.orderEvents.collect { onRefresh() }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) { Text("← Thực đơn") }
                    Text("Ví ảo D2C Food", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onRefresh, enabled = !wallet.busy) { Text("Tải lại") }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF1A1614), Color(0xFF0E0D0C))))
                    .padding(22.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(color = Gold, shape = RoundedCornerShape(999.dp)) {
                        Text(
                            "SỐ DƯ KHẢ DỤNG",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            color = Ink,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        wallet.balance?.let(::formatVnd) ?: "Đang tải…",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text("Dùng để thanh toán đơn hàng và nhận hoàn tiền tự động khi quán từ chối đơn.",
                        color = Color(0xFFCBC6BF),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Nạp tiền nhanh (mô phỏng)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(100_000L to "+100k", 200_000L to "+200k", 500_000L to "+500k").forEach { (amount, label) ->
                            Button(
                                onClick = { onTopup(amount) },
                                enabled = !wallet.busy,
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
                                modifier = Modifier.weight(1f).height(46.dp)
                            ) { MaterialText(label, fontWeight = FontWeight.Bold) }
                        }
                    }
                    wallet.message?.let { Text(it, color = Success, fontWeight = FontWeight.Medium) }
                }
            }
            Text("Lịch sử giao dịch", Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (wallet.transactions.isEmpty() && !wallet.busy) {
                Text("Chưa có giao dịch ví nào.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(wallet.transactions, key = { it.id }) { tx ->
            val sign = if (tx.type == "PAYMENT") "−" else "+"
            val label = when (tx.type) {
                "TOPUP" -> "Nạp ví ảo"
                "PAYMENT" -> "Thanh toán đơn"
                "REFUND" -> "Hoàn tiền đơn bị hủy"
                else -> tx.type
            }
            val (badgeBg, badgeFg) = if (tx.type == "PAYMENT") DangerSoft to Danger else SuccessSoft to Success
            val created = runCatching { Instant.parse(tx.createdAt).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")) }.getOrDefault(tx.createdAt)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = badgeBg, shape = RoundedCornerShape(999.dp)) {
                            Text(
                                label,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                color = badgeFg,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Box(Modifier.weight(1f))
                        MaterialText("$sign${formatVnd(tx.amount)}", color = badgeFg,
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    if (tx.note.isNotBlank()) MaterialText(tx.note, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Số dư sau: ${formatVnd(tx.balanceAfter)} · $created",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun CartScreen(
    cart: CartState, voucher: VoucherState, shopVouchers: List<ShopVoucher>,
    wallet: WalletState, checkout: CheckoutState,
    defaultName: String, defaultPhone: String,
    applyVoucher: (String) -> Unit, clearVoucher: () -> Unit,
    requestQuote: (String, Boolean) -> Unit,
    placeOrder: (String, String, String, String, String) -> Unit,
    updateQuantity: (Int, Int) -> Unit, clearCart: () -> Unit,
    lastOrderId: String?, refreshOrder: () -> Unit,
    openWallet: () -> Unit, openHistory: () -> Unit, onBack: () -> Unit
) {
    var code by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf(defaultName) }
    var phone by rememberSaveable { mutableStateOf(defaultPhone) }
    var address by rememberSaveable { mutableStateOf("") }
    var deliveryNote by rememberSaveable { mutableStateOf("") }
    var paymentMethod by rememberSaveable { mutableStateOf("COD") }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    var confirmWalletPay by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(defaultName) { if (name.isBlank() && defaultName.isNotBlank()) name = defaultName }
    LaunchedEffect(defaultPhone) { if (phone.isBlank() && defaultPhone.isNotBlank()) phone = defaultPhone }
    val subtotal = cart.lines.orEmpty().sumOf { it.total }
    val discount = if (voucher.subtotal == subtotal) voucher.discount else 0
    val prepaidSelected = paymentMethod != "COD"
    val quote = checkout.quote.takeIf {
        checkout.address == address.trim() && checkout.prepaidQuote == prepaidSelected
    }
    val orderId = checkout.order?.id ?: lastOrderId
    val trackedStatus by rememberUpdatedState(checkout.tracking?.status)
    val showTrackingCard = checkout.order != null ||
        (cart.lines.orEmpty().isEmpty() && orderId != null && trackedStatus != "COMPLETED")
    val resumed = isScreenResumed()
    LaunchedEffect(resumed, orderId) {
        if (resumed && orderId != null) while (trackedStatus !in setOf("COMPLETED", "REJECTED", "DELIVERY_FAILED")) {
            refreshOrder()
            delay(12_000)
        }
    }
    LaunchedEffect(resumed, orderId) {
        if (resumed && orderId != null) PushSettings.orderEvents.collect { event ->
            if (event.orderId == orderId) refreshOrder()
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) { Text("← Thực đơn") }
                    Text("Giỏ hàng", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                }
                if (cart.lines?.isNotEmpty() == true && checkout.order == null) {
                    TextButton(onClick = { confirmClear = true }, enabled = !checkout.busy) {
                        Text("Xóa giỏ hàng", color = Danger)
                    }
                }
            }
            when {
                cart.error != null -> Text(cart.error, color = MaterialTheme.colorScheme.error)
                cart.lines == null -> Text("Đang tải giỏ hàng…")
                checkout.order != null -> Surface(
                    color = SuccessSoft,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Đặt đơn thành công #${checkout.order.id.take(8)}",
                            color = Success, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(when (checkout.order.paymentMethod) {
                            "WALLET" -> "Đã thanh toán Ví ảo · ${formatVnd(checkout.order.total)}"
                            "PREPAID_DEMO" -> "Đã thanh toán trước (giả lập) · ${formatVnd(checkout.order.total)}"
                            else -> "Tổng COD: ${formatVnd(checkout.order.total)}"
                        }, color = Ink)
                    }
                }
                cart.lines.isEmpty() && !showTrackingCard -> Card(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Giỏ hàng đang trống.", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onBack,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                            ) { Text("Chọn món ngay", fontWeight = FontWeight.Bold) }
                            OutlinedButton(onClick = openHistory, shape = RoundedCornerShape(999.dp)) {
                                Text("Lịch sử đơn")
                            }
                        }
                    }
                }
            }
            if (showTrackingCard && orderId != null) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Theo dõi đơn #${orderId.take(8)}", Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            OrderStatusBadge(checkout.tracking?.status ?: checkout.order?.status)
                        }
                        DeliveryTimeline(checkout.tracking?.status ?: checkout.order?.status)
                        checkout.tracking?.rejectReason?.let {
                            Surface(color = DangerSoft, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                Text("Lý do từ chối: $it", Modifier.padding(10.dp), color = Danger)
                            }
                        }
                        if (checkout.tracking?.refunded == true) {
                            Surface(color = SuccessSoft, shape = RoundedCornerShape(12.dp)) {
                                Text(
                                    if (checkout.tracking.paymentMethod == "WALLET")
                                        "Đã hoàn tiền vào ví ảo · ${formatVnd(checkout.tracking.total)}"
                                    else "Đã hoàn tiền (giả lập) · ${formatVnd(checkout.tracking.total)}",
                                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    color = Success, fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        checkout.tracking?.driverName?.let { driver ->
                            DriverInfoBlock(driver, checkout.tracking.driverPhone, checkout.tracking.plate)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = refreshOrder,
                                enabled = !checkout.busy,
                                shape = RoundedCornerShape(999.dp)
                            ) { Text("Cập nhật tiến độ") }
                            TextButton(onClick = openHistory) { Text("Lịch sử đơn") }
                        }
                        checkout.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
        itemsIndexed(cart.lines.orEmpty()) { index, line ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        MaterialText(line.itemName, Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(formatVnd(line.total), style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold)
                    }
                    Text("Kích cỡ: ${line.size.name}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (line.toppings.isNotEmpty()) {
                        Text("Topping: ${line.toppings.joinToString { it.name }}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (line.note.isNotBlank()) {
                        Surface(color = GoldSoft, shape = RoundedCornerShape(10.dp)) {
                            Text("Ghi chú: ${line.note}",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                color = Ink, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Số lượng: ${line.quantity}", Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (checkout.order == null) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(
                                        onClick = { updateQuantity(index, -1) },
                                        enabled = !checkout.busy,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                                    ) { MaterialText(if (line.quantity == 1) "✕" else "−", fontWeight = FontWeight.Bold) }
                                    MaterialText("${line.quantity}", fontWeight = FontWeight.Bold)
                                    TextButton(
                                        onClick = { updateQuantity(index, 1) },
                                        enabled = !checkout.busy && line.quantity < 99,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                                    ) { MaterialText("+", fontWeight = FontWeight.Bold) }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (cart.lines?.isNotEmpty() == true) item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Ưu đãi của quán", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (shopVouchers.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(shopVouchers, key = { it.code }) { itemVoucher ->
                                val applied = voucher.code == itemVoucher.code && discount > 0
                                val eligible = subtotal >= itemVoucher.minOrder
                                val benefit = if (itemVoucher.type == "PERCENT") "Giảm ${itemVoucher.value}%"
                                    else "Giảm ${formatVnd(itemVoucher.value)}"
                                Surface(
                                    onClick = {
                                        code = itemVoucher.code
                                        applyVoucher(itemVoucher.code)
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (applied) GoldSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    border = BorderStroke(
                                        if (applied) 2.dp else 1.dp,
                                        if (applied) Gold else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                    )
                                ) {
                                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        MaterialText(itemVoucher.code, fontWeight = FontWeight.Bold,
                                            color = if (applied) Ink else MaterialTheme.colorScheme.onSurface)
                                        Text(benefit, style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (eligible) Success else MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("Đơn từ ${formatVnd(itemVoucher.minOrder)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(code, { code = it }, Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            label = { Text("Mã giảm giá") }, singleLine = true)
                        Button(
                            onClick = { applyVoucher(code) },
                            enabled = code.isNotBlank() && !voucher.busy,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.height(54.dp)
                        ) { Text(if (voucher.busy) "…" else "Áp dụng mã") }
                    }
                    voucher.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (discount > 0) {
                        Surface(color = SuccessSoft, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Mã ${voucher.code}: −${formatVnd(discount)}", Modifier.weight(1f),
                                    color = Success, fontWeight = FontWeight.Bold)
                                TextButton(onClick = { code = ""; clearVoucher() }) { Text("Bỏ mã") }
                            }
                        }
                    }
                }
            }
        }
        if (cart.lines?.isNotEmpty() == true && checkout.order == null) item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Giao hàng & Thanh toán", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("COD" to "COD", "WALLET" to "Ví ảo").forEach { (key, label) ->
                            val selected = paymentMethod == key
                            Surface(
                                onClick = { paymentMethod = key },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) GoldSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = BorderStroke(if (selected) 2.dp else 1.dp,
                                    if (selected) Gold else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                            ) {
                                Box(Modifier.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                    Text(label, fontWeight = FontWeight.Bold,
                                        color = if (selected) Ink else MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                    if (paymentMethod == "WALLET") {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Số dư ví ảo: ${wallet.balance?.let(::formatVnd) ?: "Đang tải…"}",
                                    Modifier.weight(1f),
                                    fontWeight = FontWeight.Medium
                                )
                                TextButton(onClick = openWallet) { Text("Nạp ví") }
                            }
                        }
                    }
                    OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        label = { Text("Tên người nhận") }, singleLine = true)
                    OutlinedTextField(phone, { phone = it }, Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        label = { Text("Số điện thoại (10 số)") }, singleLine = true)
                    OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        label = { Text("Địa chỉ nhận hàng") },
                        placeholder = { Text("Số nhà/đường, phường, quận, TP") })
                    OutlinedTextField(deliveryNote, { deliveryNote = it }, Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        label = { Text("Ghi chú giao hàng (không bắt buộc)") })
                    OutlinedButton(
                        onClick = { requestQuote(address, prepaidSelected) },
                        enabled = address.trim().length >= 10 && !checkout.busy,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Text(if (checkout.busy) "Đang xử lý…" else "Báo phí ship", fontWeight = FontWeight.SemiBold)
                    }
                    quote?.let {
                        val grandTotal = subtotal - discount + it.shippingFee
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth()) {
                                    Text("Tiền món", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(formatVnd(subtotal))
                                }
                                if (discount > 0) Row(Modifier.fillMaxWidth()) {
                                    Text("Mã ${voucher.code}", Modifier.weight(1f), color = Success)
                                    Text("−${formatVnd(discount)}", color = Success, fontWeight = FontWeight.SemiBold)
                                }
                                Row(Modifier.fillMaxWidth()) {
                                    Text(if (it.simulated) "Phí ship giả lập" else "Phí ship AhaMove staging",
                                        Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(formatVnd(it.shippingFee))
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                                Row(Modifier.fillMaxWidth()) {
                                    Text("Tổng thanh toán", Modifier.weight(1f),
                                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(formatVnd(grandTotal),
                                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                                Text("Báo giá có hiệu lực 10 phút", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Button(
                            onClick = {
                                if (paymentMethod == "WALLET") confirmWalletPay = true
                                else placeOrder(name, phone, address, deliveryNote, paymentMethod)
                            },
                            enabled = name.isNotBlank() && phone.trim().matches(Regex("0[0-9]{9}")) &&
                                deliveryNote.length <= 200 && !checkout.busy,
                            modifier = Modifier.fillMaxWidth().height(54.dp),
                            shape = RoundedCornerShape(27.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                        ) {
                            Text(
                                if (checkout.busy) "Đang đặt…" else if (paymentMethod == "COD")
                                    "Đặt đơn COD · ${formatVnd(grandTotal)}"
                                else "Thanh toán Ví ảo · ${formatVnd(grandTotal)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    checkout.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
    if (confirmWalletPay && quote != null) {
        val grandTotal = subtotal - discount + quote.shippingFee
        val currentBalance = wallet.balance
        val enough = currentBalance != null && currentBalance >= grandTotal
        AlertDialog(
            onDismissRequest = { if (!checkout.busy) confirmWalletPay = false },
            title = { Text("Xác nhận thanh toán Ví ảo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Tổng thanh toán: ${formatVnd(grandTotal)}", style = MaterialTheme.typography.titleMedium)
                    Text("Số dư ví hiện tại: ${currentBalance?.let(::formatVnd) ?: "Đang tải…"}")
                    if (currentBalance != null) {
                        if (enough) Text("Số dư sau thanh toán: ${formatVnd(currentBalance - grandTotal)}")
                        else Text("Số dư ví không đủ. Hãy nạp thêm tiền vào ví ảo.",
                            color = MaterialTheme.colorScheme.error)
                    }
                    Text("Nếu quán từ chối đơn, hệ thống tự động hoàn đủ tiền về ví ảo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                if (enough) Button(onClick = {
                    confirmWalletPay = false
                    placeOrder(name, phone, address, deliveryNote, "WALLET")
                }, enabled = !checkout.busy) { Text("Xác nhận thanh toán") }
                else Button(onClick = {
                    confirmWalletPay = false
                    openWallet()
                }) { Text("Nạp ví ngay") }
            },
            dismissButton = {
                TextButton(onClick = { confirmWalletPay = false }, enabled = !checkout.busy) { Text("Hủy") }
            }
        )
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Xóa giỏ hàng?") },
        text = { Text("Các món đã chọn sẽ bị xóa. Bạn có thể thêm lại theo giá mới.") },
        confirmButton = { Button(onClick = { clearCart(); confirmClear = false }) { Text("Xóa giỏ") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Hủy") } }
    )
}
