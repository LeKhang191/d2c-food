package vn.edu.d2cfb.customer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.edu.d2cfb.customer.LocalizedText as Text
import vn.edu.d2cfb.customer.ui.theme.Gold
import vn.edu.d2cfb.customer.ui.theme.Ink

@Composable
internal fun RoleScreen(modifier: Modifier, onSelect: (String) -> Unit) {
    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Hero food-delivery showcase card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(32.dp))
                .background(
                    Brush.verticalGradient(listOf(Color(0xFF1A1614), Color(0xFF0E0D0C)))
                )
                .padding(22.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(color = Gold, shape = RoundedCornerShape(999.dp)) {
                        Text(
                            "D2C FOOD",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            color = Ink,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            letterSpacing = 1.sp
                        )
                    }
                    Text(
                        "Giao nóng từ quán",
                        color = Color(0xFFD6D0C8),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.bun_rieu),
                        contentDescription = "Bún riêu",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1.25f)
                            .height(172.dp)
                            .clip(RoundedCornerShape(22.dp))
                    )
                    Image(
                        painter = painterResource(R.drawable.bun_cha_ca),
                        contentDescription = "Bún chả cá",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .height(172.dp)
                            .clip(RoundedCornerShape(22.dp))
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Món ngon gần bạn,\ngiao tận cửa.",
                        color = Color.White,
                        fontSize = 28.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Đặt món trực tiếp từ quán, chọn topping theo ý thích, tự động báo phí ship và theo dõi tài xế.",
                        color = Color(0xFFCBC6BF),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Phí theo km", "Voucher quán", "Ví ảo hoàn tiền").forEach { tag ->
                        Surface(
                            color = Color(0xFF282320),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                tag,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                color = Gold,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        Button(
            onClick = { onSelect("CUSTOMER") },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
        ) {
            Text(
                "Đặt món ngay",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        Card(
            onClick = { onSelect("MERCHANT") },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        ) {
            Row(
                Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("★", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Dành cho chủ quán",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Nhận đơn, màn bếp, quản lý thực đơn & gọi shipper",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text("→", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

@Composable
internal fun AuthScreen(
    role: String, registering: Boolean, busy: Boolean, message: String?, modifier: Modifier,
    onBack: () -> Unit, onModeChange: (Boolean) -> Unit,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String, String, String, String) -> Unit
) {
    var phone by rememberSaveable(role) { mutableStateOf("") }
    var password by rememberSaveable(role, registering) { mutableStateOf("") }
    var showPassword by rememberSaveable(role, registering) { mutableStateOf(false) }
    var name by rememberSaveable(role) { mutableStateOf("") }
    var shopName by rememberSaveable(role) { mutableStateOf("") }
    var shopAddress by rememberSaveable(role) { mutableStateOf("") }
    val merchant = role == "MERCHANT"
    val cleanPhone = phone.trim()
    val validRegistration = name.trim().length in 1..80 && (!merchant ||
        (shopName.trim().length in 1..80 && shopAddress.trim().length in 10..200))
    val canSubmit = cleanPhone.matches(Regex("0[0-9]{9}")) &&
        (if (registering) password.length in 8..72 && validRegistration else password.isNotEmpty())

    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        TextButton(onClick = onBack, enabled = !busy) { Text("← Đổi vai trò") }

        Surface(
            color = Color(0xFF161412),
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Image(
                    painter = painterResource(if (merchant) R.drawable.bun_cha_ca else R.drawable.bun_rieu),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(18.dp))
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(color = Gold, shape = RoundedCornerShape(999.dp)) {
                        Text(
                            if (merchant) "CHỦ QUÁN" else "KHÁCH HÀNG",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            color = Ink,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        if (registering) "Tạo tài khoản mới" else "Chào mừng trở lại",
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (merchant) "Quản lý thực đơn và đơn hàng của quán"
                        else "Đặt món nhanh và theo dõi đơn theo thời gian thực",
                        color = Color(0xFFC9C4BC),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        // Segmented Login / Register switcher
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(false to "Đăng nhập", true to "Đăng ký").forEach { (isRegisterTab, title) ->
                    val selected = registering == isRegisterTab
                    Surface(
                        onClick = { if (!busy && !selected) onModeChange(isRegisterTab) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent
                    ) {
                        Box(Modifier.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                            Text(
                                title,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    label = { Text("Số điện thoại (10 số)") },
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    label = { Text("Mật khẩu${if (registering) " (8–72 ký tự)" else ""}") },
                    singleLine = true,
                    enabled = !busy,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { showPassword = !showPassword }) {
                            Text(if (showPassword) "Ẩn" else "Hiện")
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
                if (registering) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        label = { Text("Tên của bạn") },
                        singleLine = true,
                        enabled = !busy
                    )
                    if (merchant) {
                        OutlinedTextField(
                            value = shopName,
                            onValueChange = { shopName = it },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            label = { Text("Tên quán") },
                            singleLine = true,
                            enabled = !busy
                        )
                        OutlinedTextField(
                            value = shopAddress,
                            onValueChange = { shopAddress = it },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            label = { Text("Địa chỉ lấy hàng") },
                            enabled = !busy
                        )
                    }
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Spacer(Modifier.height(2.dp))
                Button(
                    onClick = {
                        if (registering) onRegister(cleanPhone, password, name, shopName, shopAddress)
                        else onLogin(cleanPhone, password)
                    },
                    enabled = canSubmit && !busy,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(27.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                ) {
                    Text(
                        if (busy) "Đang xử lý…" else if (registering) "Tạo tài khoản" else "Đăng nhập",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
