package vn.edu.d2cfb.customer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import vn.edu.d2cfb.core.format.formatVnd
import vn.edu.d2cfb.customer.LocalizedText as Text
import vn.edu.d2cfb.customer.merchant.MerchantViewModel

@Composable
internal fun SettingsScreen(
    accountModel: MerchantViewModel,
    settings: AppSettings,
    settingsModel: AppSettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val account by accountModel.state.collectAsStateWithLifecycle()
    val settingsError by settingsModel.error.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf("home") }
    var birthday by rememberSaveable { mutableStateOf("") }
    var pickupAddress by rememberSaveable { mutableStateOf("") }
    var currentPassword by rememberSaveable { mutableStateOf("") }
    var newPassword by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }

    BackHandler { if (page == "home") onBack() else page = "home" }
    LaunchedEffect(page) {
        accountModel.clearMessage()
        if (page == "profile") accountModel.loadProfile()
    }
    LaunchedEffect(account.profile?.birthday) { birthday = account.profile?.birthday.orEmpty() }
    LaunchedEffect(account.pickupAddress) { pickupAddress = account.pickupAddress.orEmpty() }
    LaunchedEffect(account.message) {
        if (account.message == "Đã đổi mật khẩu.") {
            currentPassword = ""; newPassword = ""; confirmPassword = ""
        }
    }

    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        TextButton(onClick = { if (page == "home") onBack() else page = "home" }) {
            Text("← Quay lại")
        }
        Text(when (page) {
            "profile" -> "Thông tin người dùng"
            "app" -> "Cài đặt app"
            "support" -> "Hỗ trợ"
            "about" -> "Giới thiệu ứng dụng"
            "password" -> "Đổi mật khẩu"
            "privacy" -> "Chính sách quyền riêng tư"
            else -> "Cài đặt"
        }, style = MaterialTheme.typography.headlineMedium)

        when (page) {
            "home" -> {
                SettingsRow("Thông tin người dùng", "Số điện thoại, sinh nhật") { page = "profile" }
                SettingsRow("Cài đặt app", "Thông báo, giao diện, ngôn ngữ") { page = "app" }
                SettingsRow("Hỗ trợ", "Giới thiệu, mật khẩu, quyền riêng tư") { page = "support" }
            }
            "profile" -> {
                account.profile?.name?.takeIf { it.isNotBlank() }?.let {
                    Text("Tên", style = MaterialTheme.typography.labelLarge)
                    Text(it, style = MaterialTheme.typography.titleMedium)
                }
                Text("Số điện thoại", style = MaterialTheme.typography.labelLarge)
                Text(account.profile?.phone ?: "Đang tải…", style = MaterialTheme.typography.titleMedium)
                if (account.role == "CUSTOMER") account.profile?.walletBalance?.let { bal ->
                    Text("Số dư ví ảo", style = MaterialTheme.typography.labelLarge)
                    Text(formatVnd(bal), style = MaterialTheme.typography.titleMedium)
                }
                if (account.profile == null && !account.busy) {
                    TextButton(onClick = accountModel::loadProfile) { Text("Thử lại") }
                }
                OutlinedTextField(birthday, { birthday = it }, Modifier.fillMaxWidth(),
                    label = { Text("Sinh nhật (YYYY-MM-DD)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    supportingText = { Text("Để trống nếu không muốn lưu ngày sinh") })
                val validBirthday = birthday.isBlank() || runCatching {
                    val date = LocalDate.parse(birthday)
                    !date.isBefore(LocalDate.of(1900, 1, 1)) && !date.isAfter(LocalDate.now())
                }.getOrDefault(false)
                Button(onClick = { accountModel.updateBirthday(birthday.ifBlank { null }) },
                    enabled = validBirthday && !account.busy && account.profile != null) { Text("Lưu") }
                if (!validBirthday) Text("Ngày sinh không hợp lệ", color = MaterialTheme.colorScheme.error)
                if (account.role == "MERCHANT") {
                    OutlinedTextField(pickupAddress, { pickupAddress = it }, Modifier.fillMaxWidth(),
                        label = { Text("Địa chỉ lấy hàng của quán") },
                        supportingText = { Text("AhaMove cần số nhà, đường, phường, quận, thành phố; ngăn bằng dấu phẩy.") })
                    Button(onClick = { accountModel.savePickupAddress(pickupAddress) },
                        enabled = pickupAddress.trim().length in 10..200 && !account.busy) {
                        Text("Lưu địa chỉ lấy hàng")
                    }
                }
                account.message?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            "app" -> {
                SettingsToggle("Thông báo đẩy",
                    "Nhận thông báo đơn khi app ở nền nếu đã cấp quyền hệ thống.",
                    settings.notifications, settingsModel::setNotifications)
                SettingsToggle("Chế độ tối", "Đổi giao diện toàn bộ ứng dụng.",
                    settings.darkMode, settingsModel::setDarkMode)
                Text("Ngôn ngữ", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = settings.language == "VN", onClick = { settingsModel.setLanguage("VN") },
                        label = { MaterialText("VN") })
                    FilterChip(selected = settings.language == "EN", onClick = { settingsModel.setLanguage("EN") },
                        label = { MaterialText("EN") })
                }
                if (account.role == "MERCHANT") {
                    Text("Cảnh báo giao lâu", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(30, 45, 60).forEach { minutes ->
                            FilterChip(selected = settings.lateDeliveryMinutes == minutes,
                                onClick = { settingsModel.setLateDeliveryMinutes(minutes) },
                                label = { Text("$minutes phút") })
                        }
                    }
                }
                settingsError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
            "support" -> {
                SettingsRow("Giới thiệu ứng dụng", "Phiên bản hiện tại") { page = "about" }
                SettingsRow("Đổi mật khẩu", "Xác nhận mật khẩu hiện tại") { page = "password" }
                SettingsRow("Chính sách quyền riêng tư", "Dữ liệu được sử dụng trong bản demo") {
                    page = "privacy"
                }
            }
            "about" -> {
                Text("D2C Food", style = MaterialTheme.typography.titleLarge)
                Text("Phiên bản ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                Text("Ứng dụng đặt món và quản lý quán trong đồ án cuối kỳ.")
            }
            "password" -> {
                OutlinedTextField(currentPassword, { currentPassword = it }, Modifier.fillMaxWidth(),
                    label = { Text("Mật khẩu hiện tại") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                OutlinedTextField(newPassword, { newPassword = it }, Modifier.fillMaxWidth(),
                    label = { Text("Mật khẩu mới (8–72 ký tự)") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                OutlinedTextField(confirmPassword, { confirmPassword = it }, Modifier.fillMaxWidth(),
                    label = { Text("Nhập lại mật khẩu mới") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                Button(onClick = { accountModel.changePassword(currentPassword, newPassword) },
                    enabled = !account.busy && currentPassword.isNotBlank() &&
                        newPassword.length in 8..72 && newPassword != currentPassword &&
                        newPassword == confirmPassword) { Text("Đổi mật khẩu") }
                account.message?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            "privacy" -> {
                val english = LocalAppLanguage.current == "EN"
                MaterialText(if (english)
                    "D2C Food is a coursework demo. Your phone number, name, optional birthday, orders, delivery address and restaurant details are stored on the project server to provide sign-in, ordering and restaurant management. The app stores your cart and display settings on this device. When enabled, Firebase Cloud Messaging delivers order notifications and AhaMove staging estimates or dispatches deliveries. Contact the project team to request a correction or deletion before using this outside the demo environment."
                else
                    "D2C Food là ứng dụng minh họa cho đồ án. Số điện thoại, tên, ngày sinh tùy chọn, đơn hàng, địa chỉ giao và thông tin quán được lưu trên máy chủ dự án để đăng nhập, đặt món và quản lý quán. Giỏ hàng và tùy chọn giao diện được lưu trên thiết bị này. Khi được bật, Firebase Cloud Messaging gửi thông báo đơn hàng và AhaMove staging báo giá hoặc tạo đơn giao. Hãy liên hệ nhóm thực hiện để yêu cầu sửa hoặc xóa dữ liệu trước khi sử dụng ngoài môi trường demo.")
            }
        }
    }
}

@Composable
private fun SettingsRow(title: String, subtitle: String, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium)
            }
            Text("→", style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun SettingsToggle(title: String, subtitle: String, checked: Boolean,
    onCheckedChange: (Boolean) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
