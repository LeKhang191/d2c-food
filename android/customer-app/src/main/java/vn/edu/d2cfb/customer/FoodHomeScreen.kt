package vn.edu.d2cfb.customer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import vn.edu.d2cfb.customer.LocalizedText as Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import vn.edu.d2cfb.core.format.formatVnd
import vn.edu.d2cfb.customer.ui.theme.Danger
import vn.edu.d2cfb.customer.ui.theme.DangerSoft
import vn.edu.d2cfb.customer.ui.theme.Gold
import vn.edu.d2cfb.customer.ui.theme.Ink

private object FoodHomeTokens {
    val pagePadding = 16.dp
    val gap = 14.dp
    val radius = 28.dp
    val ink: Color @Composable get() = MaterialTheme.colorScheme.onSurface
    val muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val canvas: Color @Composable get() = MaterialTheme.colorScheme.background
    val surface: Color @Composable get() = MaterialTheme.colorScheme.surface
    val banner = Color(0xFF111111)
    val onBanner = Color.White
    val gold = Gold
}

@Composable
internal fun FoodHomeScreen(
    menu: MenuState,
    refresh: () -> Unit,
    cartCount: Int,
    onLogout: () -> Unit,
    openHistory: () -> Unit,
    openSettings: () -> Unit,
    openCart: () -> Unit,
    onSelectShop: (String) -> Unit,
    openItem: (MenuItem) -> Unit
) {
    var search by rememberSaveable { mutableStateOf("") }
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf("Tất cả") }
    var favorites by remember { mutableStateOf(setOf<String>()) }
    val loaded = menu as? MenuState.Loaded
    val dishes = loaded?.shop?.items.orEmpty()
    val categories = listOf("Tất cả") + dishes.map { it.category }.distinct()
    val selectedCategory = category.takeIf { it in categories } ?: "Tất cả"
    val visible = dishes.filter {
        (selectedCategory == "Tất cả" || it.category == selectedCategory) &&
            (search.isBlank() || it.name.contains(search.trim(), ignoreCase = true))
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().background(FoodHomeTokens.canvas),
        contentPadding = PaddingValues(
            start = FoodHomeTokens.pagePadding,
            end = FoodHomeTokens.pagePadding,
            top = 12.dp,
            bottom = 24.dp
        ),
        horizontalArrangement = Arrangement.spacedBy(FoodHomeTokens.gap),
        verticalArrangement = Arrangement.spacedBy(FoodHomeTokens.gap)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            FoodTopBar(
                shopName = loaded?.shop?.name ?: "D2C Food",
                onSearch = { searchVisible = !searchVisible; if (!searchVisible) search = "" },
                openHistory = openHistory,
                onLogout = onLogout
            )
        }
        if (searchVisible) item(span = { GridItemSpan(maxLineSpan) }) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Tìm món ăn") }
            )
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Hôm nay ăn gì?",
                    modifier = Modifier.weight(1f),
                    color = FoodHomeTokens.ink,
                    fontSize = 29.sp,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.SemiBold
                )
                val settingsLabel = if (LocalAppLanguage.current == "EN") "Settings" else "Cài đặt"
                IconButton(onClick = openSettings) {
                    Text("⚙", color = FoodHomeTokens.ink, fontSize = 26.sp,
                        modifier = Modifier.semantics { contentDescription = settingsLabel })
                }
            }
        }
        when (menu) {
            MenuState.Loading -> item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Đang tải thực đơn…", modifier = Modifier.padding(vertical = 24.dp))
            }
            is MenuState.Error -> item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(menu.message)
                    Button(onClick = refresh) { Text("Thử lại") }
                }
            }
            is MenuState.Loaded -> {
                if (menu.shops.size > 1) item(span = { GridItemSpan(maxLineSpan) }) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(menu.shops) { shop ->
                            FilterChip(selected = shop.id == menu.shop.id,
                                onClick = { onSelectShop(shop.id) }, label = { MaterialText(shop.name) })
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categories) { name ->
                            FoodCategoryChip(
                                name = name,
                                selected = selectedCategory == name,
                                preview = dishes.firstOrNull { it.category == name },
                                onClick = { category = name }
                            )
                        }
                    }
                }
                if (dishes.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    FoodPromoBanner(menu.shop.name, dishes.first(), openItem)
                }
                if (menu.status.status == "BUSY" || menu.status.status == "CLOSED") item(span = { GridItemSpan(maxLineSpan) }) {
                    val busyTime = menu.status.busyUntil?.let { until ->
                        runCatching {
                            Instant.parse(until).atZone(ZoneId.systemDefault())
                                .format(DateTimeFormatter.ofPattern("HH:mm dd/MM"))
                        }.getOrNull()
                    }
                    Surface(
                        color = DangerSoft,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            when {
                                menu.status.status == "BUSY" && busyTime != null ->
                                    "Quán đang bận đến $busyTime · vui lòng quay lại sau"
                                menu.status.status == "BUSY" -> "Quán đang bận · vui lòng quay lại sau"
                                else -> "Quán đang đóng cửa"
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            color = Danger,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Thực đơn", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        TextButton(onClick = refresh) { Text("Tải lại", color = FoodHomeTokens.muted) }
                    }
                }
                if (dishes.isEmpty() || visible.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(if (dishes.isEmpty()) "Quán chưa có món." else "Không tìm thấy món phù hợp.")
                }
                items(visible, key = { it.id }) { dish ->
                    FoodDishCard(
                        item = dish,
                        favorite = dish.id in favorites,
                        onFavorite = {
                            favorites = if (dish.id in favorites) favorites - dish.id else favorites + dish.id
                        },
                        onClick = { openItem(dish) }
                    )
                }
                if (cartCount > 0) item(span = { GridItemSpan(maxLineSpan) }) {
                    Button(
                        onClick = openCart,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(26.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                    ) {
                        Text(
                            "Xem giỏ hàng · $cartCount món",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}


@Composable
private fun FoodTopBar(
    shopName: String,
    onSearch: () -> Unit,
    openHistory: () -> Unit,
    onLogout: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onSearch, modifier = Modifier.size(44.dp)) {
            val ink = FoodHomeTokens.ink
            val searchLabel = if (LocalAppLanguage.current == "EN") "Search dishes" else "Tìm món"
            Canvas(Modifier.size(23.dp).semantics { contentDescription = searchLabel }) {
                val stroke = 2.dp.toPx()
                drawCircle(ink, radius = size.minDimension * .29f,
                    center = center.copy(x = center.x - 2.dp.toPx(), y = center.y - 2.dp.toPx()),
                    style = Stroke(stroke))
                drawLine(ink,
                    start = center.copy(x = center.x + 3.dp.toPx(), y = center.y + 3.dp.toPx()),
                    end = center.copy(x = center.x + 9.dp.toPx(), y = center.y + 9.dp.toPx()),
                    strokeWidth = stroke)
            }
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("ĐẶT TẠI", color = FoodHomeTokens.muted, fontSize = 10.sp, letterSpacing = 1.sp)
            MaterialText(shopName, color = FoodHomeTokens.ink, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box {
            Surface(
                modifier = Modifier.size(44.dp).clickable { menuOpen = true },
                shape = CircleShape,
                color = FoodHomeTokens.surface
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("Tôi", color = FoodHomeTokens.ink, fontWeight = FontWeight.SemiBold)
                }
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(text = { Text("Đơn hàng") }, onClick = {
                    menuOpen = false; openHistory()
                })
                DropdownMenuItem(text = { Text("Đăng xuất") }, onClick = {
                    menuOpen = false; onLogout()
                })
            }
        }
    }
}

@Composable
private fun FoodCategoryChip(name: String, selected: Boolean, preview: MenuItem?, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(30.dp),
        color = FoodHomeTokens.surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp,
            if (selected) FoodHomeTokens.ink else FoodHomeTokens.surface)
    ) {
        Row(
            Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (preview == null) Text("◉", fontSize = 20.sp, color = FoodHomeTokens.ink)
            else FoodDishImage(preview, Modifier.size(width = 27.dp, height = 23.dp))
            if (name == "Tất cả") Text(name, color = FoodHomeTokens.ink,
                fontSize = 14.sp, fontWeight = FontWeight.Medium)
            else MaterialText(name, color = FoodHomeTokens.ink,
                fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun FoodPromoBanner(shopName: String, featured: MenuItem, openItem: (MenuItem) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(FoodHomeTokens.radius))
            .background(FoodHomeTokens.banner)
            .clickable { openItem(featured) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        FoodDishImage(featured, Modifier.fillMaxWidth(.45f).height(122.dp), ContentScale.Crop)
        Column(Modifier.weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Món ngon mỗi ngày", color = FoodHomeTokens.onBanner,
                fontSize = 21.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
            Text("Khám phá $shopName", color = Color(0xFFE3E3E3),
                fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2)
        }
    }
}

@Composable
private fun FoodDishCard(item: MenuItem, favorite: Boolean, onFavorite: () -> Unit, onClick: () -> Unit) {
    val favoriteLabel = if (LocalAppLanguage.current == "EN") {
        if (favorite) "Remove ${item.name} from favorites" else "Favorite ${item.name}"
    } else if (favorite) "Bỏ yêu thích ${item.name}" else "Yêu thích ${item.name}"
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(FoodHomeTokens.radius),
        colors = CardDefaults.cardColors(containerColor = FoodHomeTokens.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            TextButton(
                onClick = onFavorite,
                modifier = Modifier.size(30.dp).semantics { contentDescription = favoriteLabel },
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(if (favorite) "♥" else "♡", color = FoodHomeTokens.ink,
                    fontSize = 26.sp, lineHeight = 28.sp)
            }
            FoodDishImage(item, Modifier.fillMaxWidth().height(105.dp), ContentScale.Fit)
            MaterialText(item.name, color = FoodHomeTokens.ink, fontSize = 17.sp,
                lineHeight = 21.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(formatVnd(item.price), Modifier.weight(1f), color = FoodHomeTokens.ink,
                    fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.size(28.dp).clip(CircleShape).background(FoodHomeTokens.gold),
                    contentAlignment = Alignment.Center) {
                    Text("+", fontSize = 20.sp, lineHeight = 20.sp, color = Color.Black)
                }
            }
        }
    }
}

@Composable
internal fun FoodDishImage(item: MenuItem, modifier: Modifier, scale: ContentScale = ContentScale.Fit) {
    if (!item.imageUrl.isNullOrBlank()) {
        AsyncImage(model = item.imageUrl, contentDescription = item.name,
            modifier = modifier, contentScale = scale)
        return
    }
    val image = when (item.id) {
        "bun-rieu" -> R.drawable.bun_rieu
        "bun-cha-ca" -> R.drawable.bun_cha_ca
        else -> null
    }
    if (image != null) {
        Image(painterResource(image), contentDescription = item.name,
            modifier = modifier, contentScale = scale)
    } else {
        Box(modifier.background(FoodHomeTokens.canvas), contentAlignment = Alignment.Center) {
            MaterialText(item.name.take(1).uppercase(), color = FoodHomeTokens.muted,
                style = MaterialTheme.typography.headlineMedium)
        }
    }
}
