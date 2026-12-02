package vn.edu.d2cfb.customer.merchant

import android.media.AudioManager
import android.media.ToneGenerator
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import vn.edu.d2cfb.core.format.formatVnd
import vn.edu.d2cfb.customer.LocalizedText as Text
import vn.edu.d2cfb.customer.LocalAppLanguage
import vn.edu.d2cfb.customer.OrderStatusBadge
import vn.edu.d2cfb.customer.PushSettings
import vn.edu.d2cfb.customer.localizedUi
import vn.edu.d2cfb.customer.isScreenResumed
import vn.edu.d2cfb.customer.ui.theme.Danger
import vn.edu.d2cfb.customer.ui.theme.DangerSoft
import vn.edu.d2cfb.customer.ui.theme.Gold
import vn.edu.d2cfb.customer.ui.theme.GoldSoft
import vn.edu.d2cfb.customer.ui.theme.Ink
import vn.edu.d2cfb.customer.ui.theme.Success
import vn.edu.d2cfb.customer.ui.theme.SuccessSoft

@Composable
internal fun MerchantScreen(model: MerchantViewModel, modifier: Modifier,
    notificationsEnabled: Boolean, lateDeliveryMinutes: Int,
    onSettings: () -> Unit, onLogout: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val language = LocalAppLanguage.current
    var section by rememberSaveable { mutableStateOf("orders") }
    var orderFilter by rememberSaveable { mutableStateOf("ALL") }
    val visibleOrders = state.orders.filter { order -> when (orderFilter) {
        "NEW" -> order.status == "PENDING"
        "ACTIVE" -> order.status in setOf("PREPARING", "SEARCHING_DRIVER", "DRIVER_ASSIGNED",
            "DRIVER_ARRIVED", "PICKED_UP", "DELIVERING")
        "DONE" -> order.status in setOf("COMPLETED", "REJECTED", "DELIVERY_FAILED")
        else -> true
    } }
    val resumed = isScreenResumed()
    LaunchedEffect(resumed) {
        if (resumed) while (true) {
            model.refreshOrders()
            delay(12_000)
        }
    }
    LaunchedEffect(resumed) {
        if (resumed) PushSettings.orderEvents.collect { model.refreshOrders() }
    }
    val hasPending = state.orders.any { it.status == "PENDING" }
    LaunchedEffect(resumed, notificationsEnabled, hasPending) {
        if (!resumed || !notificationsEnabled || !hasPending) return@LaunchedEffect
        val tone = runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70) }
            .onFailure { Log.w("D2CFood", "Không mở được âm báo đơn mới", it) }.getOrNull()
            ?: return@LaunchedEffect
        try {
            while (true) {
                if (runCatching { tone.startTone(ToneGenerator.TONE_PROP_BEEP, 250) }
                    .onFailure { Log.w("D2CFood", "Không phát được âm báo đơn mới", it) }.isFailure) break
                delay(12_000)
            }
        } finally {
            tone.release()
        }
    }
    var seenOrders by remember { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(state.orders, state.busy) {
        val current = state.orders.map { it.id }.toSet()
        if (seenOrders == null && state.busy) return@LaunchedEffect
        if (notificationsEnabled && seenOrders != null && (current - seenOrders.orEmpty()).isNotEmpty()) {
            Toast.makeText(context, localizedUi("Có đơn mới", language), Toast.LENGTH_SHORT).show()
        }
        seenOrders = current
    }
    var editWeekday by rememberSaveable { mutableIntStateOf(-1) }
    var editOverrideDate by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteOverrideDate by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteDish by remember { mutableStateOf<Dish?>(null) }
    var deleteCategory by remember { mutableStateOf<Category?>(null) }
    var deleteVoucherCode by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("D2C FOOD · CHỦ QUÁN", style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val shopName = state.shop?.name
                        if (shopName == null) Text("Quản lý quán", style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold)
                        else MaterialText(shopName, style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold)
                    }
                    val settingsLabel = if (LocalAppLanguage.current == "EN") "Settings" else "Cài đặt"
                    IconButton(onClick = onSettings,
                        modifier = Modifier.semantics { contentDescription = settingsLabel }) { Text("⚙") }
                    TextButton(onClick = onLogout, enabled = !state.busy) { Text("Đăng xuất") }
                }
            }
            item {
                var busyMenu by remember { mutableStateOf(false) }
                val activity = state.activityStatus
                val (dotBg, dotFg) = when (activity?.status) {
                    "OPEN" -> SuccessSoft to Success
                    "BUSY" -> GoldSoft to Ink
                    "CLOSED" -> DangerSoft to Danger
                    else -> Color(0xFF2B2825) to Color.White
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF1A1614), Color(0xFF0E0D0C))))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text("TRẠNG THÁI QUÁN", Modifier.weight(1f),
                                style = MaterialTheme.typography.labelLarge, color = Color(0xFFCBC6BF))
                            Surface(color = dotBg, shape = RoundedCornerShape(999.dp)) {
                                Text(when (activity?.status) {
                                    "OPEN" -> "● Đang mở cửa"
                                    "BUSY" -> "● Quán đang bận"
                                    "CLOSED" -> "● Đã đóng cửa"
                                    else -> "Đang tải trạng thái"
                                }, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    color = dotFg, style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold)
                            }
                        }
                        activity?.busyUntil?.let { until ->
                            val localTime = runCatching { Instant.parse(until).atZone(ZoneId.systemDefault())
                                .format(DateTimeFormatter.ofPattern("HH:mm dd/MM")) }.getOrDefault(until)
                            Text("Bận đến $localTime", color = Gold, style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { model.setShopStatus("OPEN") },
                                enabled = !state.busy,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                            ) { Text("Theo lịch", fontWeight = FontWeight.Bold) }
                            Box(Modifier.weight(1f)) {
                                OutlinedButton(
                                    onClick = { busyMenu = true },
                                    enabled = !state.busy,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                                ) { Text("Bận ▾") }
                                DropdownMenu(expanded = busyMenu, onDismissRequest = { busyMenu = false }) {
                                    listOf(15 to "15 phút", 30 to "30 phút", 60 to "1 giờ", 1440 to "1 ngày").forEach { (minutes, label) ->
                                        DropdownMenuItem(text = { Text(label) }, onClick = {
                                            busyMenu = false
                                            model.setShopStatus("BUSY", minutes)
                                        })
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = { model.setShopStatus("CLOSED") },
                                enabled = !state.busy,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFFB4AB))
                            ) { Text("Đóng cửa") }
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Triple("orders", "Đơn hàng", state.orders.count { it.status == "PENDING" }),
                        Triple("menu", "Thực đơn", state.shop?.items?.size ?: 0),
                        Triple("vouchers", "Ưu đãi", state.vouchers.size),
                        Triple("schedule", "Lịch", state.overrides.size)).forEach { (key, title, count) ->
                        FilterChip(selected = section == key, onClick = { section = key },
                            label = { Text("$title $count") })
                    }
                }
            }
        if (state.editing == null && state.editingCategory == null) item { state.message?.let { Text(it) } }
        if (state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (state.signedIn && section == "orders") {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Đơn hàng", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = model::refreshOrders, enabled = !state.busy) { Text("Tải đơn mới") }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ALL" to "Tất cả", "NEW" to "Mới", "ACTIVE" to "Đang làm",
                        "DONE" to "Đã xong").forEach { (key, label) ->
                        FilterChip(selected = orderFilter == key, onClick = { orderFilter = key },
                            label = { Text(label) })
                    }
                }
                if (visibleOrders.isEmpty()) Text(if (state.orders.isEmpty())
                    "Chưa có đơn. Bấm Tải đơn mới để cập nhật." else "Không có đơn trong nhóm này.")
            }
            items(visibleOrders, key = { "order-${it.id}" }) { order ->
                val overdue = isDeliveryOverdue(order.status, order.deliveryStartedAt, lateDeliveryMinutes)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text("Đơn #${order.id.take(8)}", Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            OrderStatusBadge(order.status, orderStatusLabel(order.status))
                        }
                        val orderTime = runCatching { Instant.parse(order.createdAt).atZone(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")) }.getOrDefault(order.createdAt)
                        Text("Đặt lúc: $orderTime", color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                        if (overdue) Surface(color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                            Text("GIAO LÂU QUÁ $lateDeliveryMinutes PHÚT · KIỂM TRA TÀI XẾ",
                                Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text("${order.customerName} · ${order.customerPhone}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        MaterialText(order.address, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (order.deliveryNote.isNotBlank()) Text("Giao hàng: ${order.deliveryNote}")
                        HorizontalDivider()
                        order.items.forEach { line ->
                            Text("${line.quantity} × ${line.itemName}", style = MaterialTheme.typography.titleMedium)
                            Text(line.options.joinToString { it.name },
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (line.note.isNotBlank()) Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                                Text("LƯU Ý BẾP · ${line.note}", Modifier.padding(14.dp),
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold)
                            }
                        }
                        HorizontalDivider()
                        Text(when {
                            order.paymentMethod == "WALLET" && order.paid ->
                                "Đã thanh toán Ví ảo · Thu hộ 0đ"
                            order.paymentMethod == "PREPAID_DEMO" ->
                                "Đã trả trước (giả lập) · Thu hộ 0đ"
                            else -> "Thu hộ COD · ${formatVnd(order.total.toLong())}"
                        }, style = MaterialTheme.typography.titleMedium)
                        order.rejectReason?.takeIf { it.isNotBlank() }?.let {
                            Text("Lý do từ chối: $it", color = MaterialTheme.colorScheme.error)
                        }
                        if (order.refunded) Text(if (order.paymentMethod == "WALLET")
                            "Đã hoàn tiền vào ví ảo · ${formatVnd(order.total.toLong())}"
                            else "Đã hoàn tiền (giả lập) · ${formatVnd(order.total.toLong())}")
                        if (order.driverName != null) {
                            Text("Tài xế: ${order.driverName} · ${order.driverPhone.orEmpty()}")
                            order.plate?.takeIf { it.isNotBlank() }?.let { Text("Biển số: $it") }
                        }
                        if (order.status == "PENDING" || order.status == "PREPARING") {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (order.status == "PENDING") Button(
                                    onClick = { model.acceptOrder(order.id) },
                                    enabled = !state.busy,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(20.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                                ) { Text("Xác nhận nhận đơn", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { model.showRejectDialog(order.id) },
                                    enabled = !state.busy,
                                    shape = RoundedCornerShape(20.dp)
                                ) { Text("Từ chối", color = Danger) }
                            }
                            if (order.status == "PREPARING") Button(
                                onClick = { model.callShipper(order.id) },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(24.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
                                enabled = !state.busy
                            ) {
                                Text("Gọi shipper", fontWeight = FontWeight.Bold)
                            }
                        }
                        val demoStep = when (order.status) {
                            "SEARCHING_DRIVER" -> "Tài xế nhận đơn"
                            "DRIVER_ASSIGNED" -> "Tài xế đến quán"
                            "DRIVER_ARRIVED" -> "Tài xế lấy món"
                            "PICKED_UP" -> "Bắt đầu giao"
                            "DELIVERING" -> "Giao thành công"
                            else -> null
                        }
                        if (order.deliveryPartner == "DEMO" && demoStep != null) Button(
                            onClick = { model.advanceDemoDelivery(order.id) },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = RoundedCornerShape(23.dp),
                            enabled = !state.busy
                        ) {
                            Text("Demo · $demoStep")
                        }
                    }
                }
            }
        }
        if (section == "menu") {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Thực đơn", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = model::refresh, enabled = !state.busy) { Text("Tải lại") }
                }
                Row {
                    TextButton(onClick = { model.showCategoryForm(true) }, enabled = !state.busy) { Text("Thêm nhóm") }
                    TextButton(onClick = { model.showItemForm(true) },
                        enabled = !state.busy && state.categories.isNotEmpty()) { Text("Thêm món") }
                }
                Text("Nhóm món", style = MaterialTheme.typography.titleMedium)
                if (state.categories.isEmpty()) Text("Chưa có nhóm món.")
            }
            items(state.categories, key = { "cat-${it.id}" }) { cat ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            MaterialText(cat.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("${cat.itemCount} món", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { model.editCategory(cat) }, enabled = !state.busy) { Text("Sửa") }
                        TextButton(onClick = { deleteCategory = cat }, enabled = !state.busy) { Text("Xóa", color = Danger) }
                    }
                }
            }
            item {
                Text("Danh sách món", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (state.shop?.items.isNullOrEmpty()) Text("Chưa có món ăn.")
            }
        items(state.shop?.items.orEmpty(), key = { it.id }) { dish ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Row(
                    Modifier.padding(14.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!dish.imageUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = dish.imageUrl,
                            contentDescription = dish.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(60.dp).clip(RoundedCornerShape(14.dp))
                        )
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.size(60.dp)
                        ) {
                            Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                                MaterialText(dish.name.take(1).uppercase(),
                                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        MaterialText(dish.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (dish.category.isNotEmpty()) MaterialText(dish.category,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                        Text(formatVnd(dish.price.toLong()), fontWeight = FontWeight.Bold)
                        Text("${dish.sizes.size} cỡ · ${dish.toppings.size} topping (tối đa ${dish.maxToppings})",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Column {
                        TextButton(onClick = { model.edit(dish) }, enabled = !state.busy) { Text("Sửa món") }
                        TextButton(onClick = { deleteDish = dish }, enabled = !state.busy) { Text("Xóa", color = Danger) }
                    }
                }
            }
        }
        }
        if (state.signedIn && section == "vouchers") {
            item {
                Row {
                    Text("Mã giảm giá", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { model.showVoucherForm(true) }, enabled = !state.busy) { Text("Tạo mã") }
                }
            }
            items(state.vouchers, key = { "voucher-${it.code}" }) { voucher ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Surface(color = GoldSoft, shape = RoundedCornerShape(10.dp)) {
                                MaterialText(voucher.code,
                                    Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    color = Ink, fontWeight = FontWeight.Bold)
                            }
                            Box(Modifier.weight(1f))
                            Text(if (voucher.type == "PERCENT") "Giảm ${voucher.value}%"
                                else "Giảm ${formatVnd(voucher.value.toLong())}",
                                color = Success, fontWeight = FontWeight.Bold)
                        }
                        Text("Đơn từ ${formatVnd(voucher.minOrder.toLong())} · ${voucher.startsOn} đến ${voucher.expiresOn}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Đã dùng ${voucher.usedCount}/${voucher.maxUses}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row {
                            TextButton(onClick = { model.editVoucher(voucher) }, enabled = !state.busy) {
                                Text("Sửa")
                            }
                            TextButton(onClick = { deleteVoucherCode = voucher.code }, enabled = !state.busy) {
                                Text("Xóa", color = Danger)
                            }
                        }
                    }
                }
            }
        }
        if (state.signedIn && section == "schedule") {
            item {
                Text("Lịch thường ngày", style = MaterialTheme.typography.titleLarge)
                Text("Chọn giờ theo từng thứ. Ngày chưa cài lịch mặc định mở cả ngày.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items((0..6).toList(), key = { "weekday-$it" }) { weekday ->
                val saved = state.schedule.find { it.weekday == weekday }
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(weekdayName(weekday), style = MaterialTheme.typography.titleMedium)
                            Text(saved?.let { hoursLabel(it.isOpen, it.openTime, it.closeTime) }
                                ?: "Mặc định · mở cả ngày",
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { editWeekday = weekday }, enabled = !state.busy) { Text("Chỉnh") }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Ngày đặc biệt", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { editOverrideDate = "" }, enabled = !state.busy) { Text("Thêm ngày") }
                }
                if (state.overrides.isEmpty()) Text("Chưa có ngày tùy chỉnh.")
            }
            items(state.overrides, key = { "override-${it.date}" }) { entry ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.date, style = MaterialTheme.typography.titleMedium)
                            Text(hoursLabel(entry.isOpen, entry.openTime, entry.closeTime),
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { editOverrideDate = entry.date }, enabled = !state.busy) { Text("Sửa") }
                        TextButton(onClick = { deleteOverrideDate = entry.date }, enabled = !state.busy) { Text("Xóa") }
                    }
                }
            }
        }
    }
    if (editWeekday >= 0) ScheduleDialog(editWeekday, state.schedule.find { it.weekday == editWeekday },
        state.busy, onDismiss = { editWeekday = -1 }, onSave = { model.saveSchedule(it); editWeekday = -1 })
    editOverrideDate?.let { date ->
        OverrideDialog(state.overrides.find { it.date == date }, state.busy,
            onDismiss = { editOverrideDate = null }, onSave = { model.saveOverride(it); editOverrideDate = null })
    }
    deleteOverrideDate?.let { date ->
        AlertDialog(onDismissRequest = { deleteOverrideDate = null },
            title = { Text("Xóa lịch ngày $date?") },
            text = { Text("Ngày này sẽ dùng lại lịch thường ngày.") },
            confirmButton = { Button(onClick = { model.deleteOverride(date); deleteOverrideDate = null }) { Text("Xóa") } },
            dismissButton = { TextButton(onClick = { deleteOverrideDate = null }) { Text("Hủy") } })
    }
    deleteCategory?.let { cat ->
        AlertDialog(onDismissRequest = { if (!state.busy) deleteCategory = null },
            title = { Text("Xóa nhóm ${cat.name}?") },
            text = { Text(if (cat.itemCount > 0)
                "Nhóm đang có ${cat.itemCount} món. Hãy xóa hoặc chuyển món sang nhóm khác trước khi xóa nhóm."
                else "Nhóm sẽ bị ẩn khỏi thực đơn. Đơn đã đặt vẫn giữ nguyên.") },
            confirmButton = { Button(onClick = { model.deleteCategory(cat.id); deleteCategory = null },
                enabled = !state.busy && cat.itemCount == 0) { Text("Xóa nhóm") } },
            dismissButton = { TextButton(onClick = { deleteCategory = null }, enabled = !state.busy) { Text("Hủy") } })
    }
    deleteDish?.let { dish ->
        AlertDialog(onDismissRequest = { if (!state.busy) deleteDish = null },
            title = { Text("Xóa món ${dish.name}?") },
            text = { Text("Món sẽ biến mất khỏi thực đơn. Đơn đã đặt vẫn giữ nguyên; giỏ có món này cần chọn lại.") },
            confirmButton = { Button(onClick = { model.deleteItem(dish.id); deleteDish = null },
                enabled = !state.busy) { Text("Xóa món") } },
            dismissButton = { TextButton(onClick = { deleteDish = null }, enabled = !state.busy) { Text("Hủy") } })
    }
    state.editing?.let { dish ->
        EditItemDialog(dish, state.categories, state.busy, state.message,
            onDismiss = { model.edit(null) }, onSave = model::save)
    }
    if (state.creatingVoucher) VoucherDialog(null, state.busy, state.message,
        onDismiss = { model.showVoucherForm(false) }, onSave = model::createVoucher)
    state.editingVoucher?.let { voucher ->
        VoucherDialog(voucher, state.busy, state.message,
            onDismiss = { model.editVoucher(null) }, onSave = model::updateVoucher)
    }
    deleteVoucherCode?.let { code ->
        AlertDialog(onDismissRequest = { if (!state.busy) deleteVoucherCode = null },
            title = { Text("Xóa mã $code?") },
            text = { Text("Mã sẽ không thể áp dụng cho đơn mới. Đơn đã đặt vẫn giữ nguyên.") },
            confirmButton = { Button(onClick = { model.deleteVoucher(code); deleteVoucherCode = null },
                enabled = !state.busy) { Text("Xóa mã") } },
            dismissButton = { TextButton(onClick = { deleteVoucherCode = null }, enabled = !state.busy) {
                Text("Hủy")
            } })
    }
    if (state.creatingCategory) CategoryDialog(null, state.busy, state.message,
        onDismiss = { model.showCategoryForm(false) }, onSave = model::createCategory)
    state.editingCategory?.let { cat ->
        CategoryDialog(cat, state.busy, state.message,
            onDismiss = { model.editCategory(null) }, onSave = model::updateCategory)
    }
    if (state.creatingItem) ItemDialog(state.categories, state.busy, state.message,
        onDismiss = { model.showItemForm(false) }, onCreate = model::createItem)
    state.rejectingOrder?.let { id ->
        var reason by rememberSaveable(id) { mutableStateOf("") }
        AlertDialog(onDismissRequest = { model.showRejectDialog(null) },
            title = { Text("Từ chối đơn ${id.take(8)}") },
            text = {
                Column {
                    OutlinedTextField(reason, { reason = it }, Modifier.fillMaxWidth(),
                        label = { Text("Lý do") }, enabled = !state.busy)
                    state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = { Button(onClick = { model.rejectOrder(id, reason) },
                enabled = reason.trim().length in 1..200 && !state.busy) { Text("Từ chối đơn") } },
            dismissButton = { TextButton(onClick = { model.showRejectDialog(null) },
                enabled = !state.busy) { Text("Hủy") } })
    }
}

private fun orderStatusLabel(status: String) = when (status) {
    "PENDING" -> "Mới"
    "PREPARING" -> "Đang chuẩn bị"
    "REJECTED" -> "Đã từ chối"
    "SEARCHING_DRIVER" -> "Đang tìm tài xế"
    "DRIVER_ASSIGNED" -> "Đã có tài xế"
    "DRIVER_ARRIVED" -> "Tài xế đến quán"
    "PICKED_UP" -> "Đã lấy món"
    "DELIVERING" -> "Đang giao"
    "COMPLETED" -> "Hoàn thành"
    "DELIVERY_FAILED" -> "Giao thất bại"
    else -> status
}

private fun weekdayName(day: Int) = listOf("Chủ nhật", "Thứ hai", "Thứ ba", "Thứ tư",
    "Thứ năm", "Thứ sáu", "Thứ bảy")[day]

private fun hoursLabel(isOpen: Boolean, start: String?, end: String?) =
    if (isOpen) "Mở $start–$end" else "Nghỉ"

private fun validHours(isOpen: Boolean, start: String, end: String): Boolean {
    val time = Regex("""([01]\d|2[0-3]):[0-5]\d""")
    return !isOpen || (time.matches(start) && time.matches(end) && start < end)
}

@Composable
private fun ScheduleDialog(
    weekday: Int, initial: ShopSchedule?, busy: Boolean,
    onDismiss: () -> Unit, onSave: (ShopSchedule) -> Unit
) {
    var isOpen by rememberSaveable(weekday) { mutableStateOf(initial?.isOpen ?: true) }
    var start by rememberSaveable(weekday) { mutableStateOf(initial?.openTime ?: "08:00") }
    var end by rememberSaveable(weekday) { mutableStateOf(initial?.closeTime ?: "20:00") }
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(weekdayName(weekday)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Mở cửa", Modifier.weight(1f))
                    Switch(checked = isOpen, onCheckedChange = { isOpen = it }, enabled = !busy)
                }
                if (isOpen) {
                    OutlinedTextField(start, { start = it }, Modifier.fillMaxWidth(),
                        label = { Text("Giờ mở · HH:mm") }, singleLine = true, enabled = !busy)
                    OutlinedTextField(end, { end = it }, Modifier.fillMaxWidth(),
                        label = { Text("Giờ đóng · HH:mm") }, singleLine = true, enabled = !busy)
                }
            }
        },
        confirmButton = { Button(onClick = {
            onSave(ShopSchedule(weekday, isOpen, start.takeIf { isOpen }, end.takeIf { isOpen }))
        }, enabled = !busy && validHours(isOpen, start, end)) { Text("Lưu lịch") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Hủy") } })
}

@Composable
private fun OverrideDialog(
    initial: ShopOverride?, busy: Boolean,
    onDismiss: () -> Unit, onSave: (ShopOverride) -> Unit
) {
    var date by rememberSaveable(initial?.date) {
        mutableStateOf(initial?.date ?: LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1).toString())
    }
    var isOpen by rememberSaveable(initial?.date) { mutableStateOf(initial?.isOpen ?: false) }
    var start by rememberSaveable(initial?.date) { mutableStateOf(initial?.openTime ?: "08:00") }
    var end by rememberSaveable(initial?.date) { mutableStateOf(initial?.closeTime ?: "20:00") }
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Ngày đặc biệt") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(date, { date = it }, Modifier.fillMaxWidth(),
                    label = { Text("Ngày · YYYY-MM-DD") }, singleLine = true,
                    enabled = !busy && initial == null)
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Mở cửa", Modifier.weight(1f))
                    Switch(checked = isOpen, onCheckedChange = { isOpen = it }, enabled = !busy)
                }
                if (isOpen) {
                    OutlinedTextField(start, { start = it }, Modifier.fillMaxWidth(),
                        label = { Text("Giờ mở · HH:mm") }, singleLine = true, enabled = !busy)
                    OutlinedTextField(end, { end = it }, Modifier.fillMaxWidth(),
                        label = { Text("Giờ đóng · HH:mm") }, singleLine = true, enabled = !busy)
                }
            }
        },
        confirmButton = { Button(onClick = {
            onSave(ShopOverride(date, isOpen, start.takeIf { isOpen }, end.takeIf { isOpen }))
        }, enabled = !busy && runCatching { LocalDate.parse(date) }.isSuccess && validHours(isOpen, start, end)) {
            Text("Lưu ngày")
        } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Hủy") } })
}

@Composable
private fun CategoryDialog(initial: Category?, busy: Boolean, message: String?,
    onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (initial == null) "Thêm nhóm món" else "Sửa nhóm ${initial.name}") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Tên nhóm") },
                    singleLine = true, enabled = !busy)
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name) }, enabled = name.trim().length in 1..80 && !busy) { Text("Lưu nhóm") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Hủy") } }
    )
}

private data class OptionDraft(val name: String = "", val price: String = "0", val id: String? = null) {
    fun valid() = name.trim().length in 1..60 && price.toIntOrNull()?.let { it >= 0 } == true
    fun asOption() = NewOption(name.trim(), price.toInt())
    fun asEditableOption() = EditableOption(id, name.trim(), price.toInt())
}

@Composable
private fun EditItemDialog(
    dish: Dish, categories: List<Category>, busy: Boolean, message: String?,
    onDismiss: () -> Unit, onSave: (DishUpdate) -> Unit
) {
    val initialCatId = dish.categoryId.takeIf { id -> categories.any { it.id == id } }
        ?: categories.find { it.name == dish.category }?.id.orEmpty()
    var categoryId by rememberSaveable(dish.id) { mutableStateOf(initialCatId) }
    var expanded by remember { mutableStateOf(false) }
    var name by rememberSaveable(dish.id) { mutableStateOf(dish.name) }
    var description by rememberSaveable(dish.id) { mutableStateOf(dish.description) }
    var input by rememberSaveable(dish.id) { mutableStateOf(dish.price.toString()) }
    var imageUrl by rememberSaveable(dish.id) { mutableStateOf(dish.imageUrl.orEmpty()) }
    var maxToppings by rememberSaveable(dish.id) { mutableStateOf(dish.maxToppings.toString()) }
    val sizes = remember(dish.id) {
        mutableStateListOf<OptionDraft>().apply {
            if (dish.sizes.isNotEmpty()) addAll(dish.sizes.map { OptionDraft(it.name, it.extraPrice.toString(), it.id) })
            else add(OptionDraft())
        }
    }
    val toppings = remember(dish.id) {
        mutableStateListOf<OptionDraft>().apply {
            addAll(dish.toppings.map { OptionDraft(it.name, it.extraPrice.toString(), it.id) })
        }
    }
    val price = input.toIntOrNull()?.takeIf { it >= 0 }
    val max = maxToppings.toIntOrNull()?.takeIf { it in 0..10 }
    val valid = name.trim().length in 1..80 && description.trim().length <= 500 && price != null &&
        validImageUrl(imageUrl) && max != null && sizes.isNotEmpty() &&
        sizes.all { it.valid() } && toppings.all { it.valid() }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Sửa món ${dish.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (categories.isNotEmpty()) Box {
                    TextButton(onClick = { expanded = true }, enabled = !busy) {
                        Text("Nhóm: ${categories.find { it.id == categoryId }?.name ?: "Chọn nhóm"}")
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        categories.forEach { category ->
                            DropdownMenuItem(text = { MaterialText(category.name) }, onClick = {
                                categoryId = category.id
                                expanded = false
                            })
                        }
                    }
                }
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true,
                    enabled = !busy, label = { Text("Tên món") })
                OutlinedTextField(description, { description = it }, Modifier.fillMaxWidth(),
                    enabled = !busy, label = { Text("Mô tả") })
                OutlinedTextField(imageUrl, { imageUrl = it }, Modifier.fillMaxWidth(), singleLine = true,
                    enabled = !busy, label = { Text("URL ảnh HTTPS (tùy chọn)") })
                OutlinedTextField(maxToppings, { maxToppings = it }, Modifier.fillMaxWidth(), singleLine = true,
                    enabled = !busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text("Tối đa topping (0–10)") })
                OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(), singleLine = true, enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text("Giá (VND)") }, isError = price == null)
                if (price == null) Text("Nhập số nguyên từ 0 đến 2147483647.")
                OptionFields("Kích cỡ (bắt buộc)", sizes, busy, required = true)
                OptionFields("Topping", toppings, busy)
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (valid) onSave(DishUpdate(
                    categoryId = categoryId.takeIf { it.isNotBlank() },
                    name = name.trim(),
                    description = description.trim(),
                    price = price!!,
                    imageUrl = imageUrl.trim().ifBlank { null },
                    maxToppings = max!!,
                    sizes = sizes.map { it.asEditableOption() },
                    toppings = toppings.map { it.asEditableOption() }
                ))
            }, enabled = valid && !busy) { Text("Lưu món") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Hủy") } }
    )
}

@Composable
private fun OptionFields(label: String, options: SnapshotStateList<OptionDraft>, busy: Boolean, required: Boolean = false) {
    Text(label, style = MaterialTheme.typography.titleMedium)
    options.forEachIndexed { index, option ->
        Column {
            OutlinedTextField(option.name, { options[index] = option.copy(name = it) }, Modifier.fillMaxWidth(),
                label = { Text("Tên") }, singleLine = true, enabled = !busy)
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                OutlinedTextField(option.price, { options[index] = option.copy(price = it) }, Modifier.weight(1f),
                    label = { Text("Phụ thu (VND)") }, singleLine = true, enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                if (!required || options.size > 1) {
                    TextButton(onClick = { options.removeAt(index) }, enabled = !busy) { Text("Xóa") }
                }
            }
        }
    }
    TextButton(onClick = { options.add(OptionDraft()) }, enabled = !busy && options.size < 10) {
        Text("+ $label")
    }
}

@Composable
private fun ItemDialog(categories: List<Category>, busy: Boolean, message: String?,
    onDismiss: () -> Unit, onCreate: (NewDish) -> Unit) {
    var categoryId by rememberSaveable { mutableStateOf(categories.firstOrNull()?.id.orEmpty()) }
    var expanded by remember { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    var imageUrl by rememberSaveable { mutableStateOf("") }
    var maxToppings by rememberSaveable { mutableStateOf("") }
    val sizes = remember { mutableStateListOf(OptionDraft()) }
    val toppings = remember { mutableStateListOf<OptionDraft>() }
    val amount = price.toIntOrNull()
    val max = if (maxToppings.isBlank()) toppings.size else maxToppings.toIntOrNull()
    val valid = categoryId.isNotEmpty() && name.trim().length in 1..80 && description.length <= 500 &&
        amount != null && amount >= 0 && validImageUrl(imageUrl) && sizes.isNotEmpty() &&
        max != null && max in 0..10 && sizes.all { it.valid() } && toppings.all { it.valid() }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Thêm món") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    TextButton(onClick = { expanded = true }, enabled = !busy) {
                        Text("Nhóm: ${categories.find { it.id == categoryId }?.name ?: "Chọn nhóm"}")
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        categories.forEach { category ->
                            DropdownMenuItem(text = { Text(category.name) }, onClick = {
                                categoryId = category.id
                                expanded = false
                            })
                        }
                    }
                }
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Tên món") },
                    singleLine = true, enabled = !busy)
                OutlinedTextField(description, { description = it }, Modifier.fillMaxWidth(),
                    label = { Text("Mô tả") }, enabled = !busy)
                OutlinedTextField(imageUrl, { imageUrl = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("URL ảnh HTTPS (tùy chọn)") }, enabled = !busy)
                OutlinedTextField(maxToppings, { maxToppings = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Tối đa topping (trống = ${toppings.size})") }, enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(price, { price = it }, Modifier.fillMaxWidth(), label = { Text("Giá gốc (VND)") },
                    singleLine = true, enabled = !busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OptionFields("Kích cỡ (bắt buộc)", sizes, busy, required = true)
                OptionFields("Topping", toppings, busy)
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (valid) onCreate(NewDish(categoryId, name.trim(), description.trim(), amount!!,
                    sizes.map { it.asOption() }, toppings.map { it.asOption() },
                    imageUrl.trim().ifBlank { null }, max!!))
            }, enabled = valid && !busy) { Text("Lưu món") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Hủy") } }
    )
}

private fun validImageUrl(value: String): Boolean {
    val trimmed = value.trim()
    if (trimmed.isEmpty()) return true
    if (trimmed.length > 500) return false
    return runCatching { java.net.URI(trimmed).let {
        it.scheme == "https" && !it.host.isNullOrBlank() && it.userInfo == null
    } }.getOrDefault(false)
}

@Composable
private fun VoucherDialog(initial: Voucher?, busy: Boolean, message: String?,
    onDismiss: () -> Unit, onSave: (NewVoucher) -> Unit) {
    var code by rememberSaveable(initial?.code) { mutableStateOf(initial?.code.orEmpty()) }
    var type by rememberSaveable(initial?.code) { mutableStateOf(initial?.type ?: "PERCENT") }
    var value by rememberSaveable(initial?.code) { mutableStateOf(initial?.value?.toString().orEmpty()) }
    var minOrder by rememberSaveable(initial?.code) { mutableStateOf(initial?.minOrder?.toString() ?: "0") }
    var startsOn by rememberSaveable(initial?.code) { mutableStateOf(initial?.startsOn ?: LocalDate.now().toString()) }
    var expiresOn by rememberSaveable(initial?.code) {
        mutableStateOf(initial?.expiresOn ?: LocalDate.now().plusDays(7).toString())
    }
    var maxUses by rememberSaveable(initial?.code) { mutableStateOf(initial?.maxUses?.toString() ?: "10") }
    val amount = value.toIntOrNull()
    val minimum = minOrder.toIntOrNull()
    val uses = maxUses.toIntOrNull()
    val validDates = runCatching { !LocalDate.parse(expiresOn).isBefore(LocalDate.parse(startsOn)) }.getOrDefault(false)
    val valid = code.matches(Regex("[A-Z0-9_-]{3,20}")) && amount != null && amount > 0 &&
        (type != "PERCENT" || amount <= 100) && minimum != null && minimum >= 0 &&
        uses != null && uses > 0 && uses >= (initial?.usedCount ?: 0) && validDates

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (initial == null) "Tạo mã giảm giá" else "Sửa mã ${initial.code}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(code, { code = it.uppercase() }, Modifier.fillMaxWidth(),
                    label = { Text("Mã (3–20 ký tự)") }, singleLine = true,
                    enabled = !busy && initial == null)
                Row {
                    Row(Modifier.weight(1f)) {
                        RadioButton(type == "PERCENT", onClick = { type = "PERCENT" }, enabled = !busy)
                        Text("Theo %")
                    }
                    Row(Modifier.weight(1f)) {
                        RadioButton(type == "FIXED", onClick = { type = "FIXED" }, enabled = !busy)
                        Text("Số tiền")
                    }
                }
                OutlinedTextField(value, { value = it }, Modifier.fillMaxWidth(),
                    label = { Text(if (type == "PERCENT") "Phần trăm (1–100)" else "Số tiền giảm (VND)") },
                    singleLine = true, enabled = !busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(minOrder, { minOrder = it }, Modifier.fillMaxWidth(),
                    label = { Text("Đơn tối thiểu (VND)") }, singleLine = true, enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(startsOn, { startsOn = it }, Modifier.fillMaxWidth(),
                    label = { Text("Bắt đầu (YYYY-MM-DD)") }, singleLine = true, enabled = !busy)
                OutlinedTextField(expiresOn, { expiresOn = it }, Modifier.fillMaxWidth(),
                    label = { Text("Hết hạn (YYYY-MM-DD)") }, singleLine = true, enabled = !busy)
                OutlinedTextField(maxUses, { maxUses = it }, Modifier.fillMaxWidth(),
                    label = { Text("Số lượt sử dụng") }, singleLine = true, enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                if (initial != null) Text("Đã dùng ${initial.usedCount} lượt; không thể đặt tối đa thấp hơn.")
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (valid) onSave(NewVoucher(code, type, amount!!, minimum!!, startsOn, expiresOn, uses!!))
            }, enabled = valid && !busy) { Text(if (initial == null) "Tạo mã" else "Lưu mã") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Hủy") } }
    )
}
