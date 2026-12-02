package vn.edu.d2cfb.customer

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import vn.edu.d2cfb.core.network.ApiClient

private val Context.cartStore by preferencesDataStore(name = "customer_cart")
private val cartKey = stringPreferencesKey("lines")
private val lastOrderIdKey = stringPreferencesKey("last_order_id")
private val cartOwnerKey = stringPreferencesKey("account_id")

@Serializable
internal data class CartLine(
    val itemId: String,
    val itemName: String,
    val basePrice: Long,
    val size: MenuOption,
    val toppings: List<MenuOption>,
    val note: String,
    val quantity: Int = 1,
    val shopId: String = "quan-bun"
) {
    val total: Long get() = quantity * (basePrice + size.extraPrice + toppings.sumOf { it.extraPrice })

    fun matches(other: CartLine): Boolean =
        shopId == other.shopId && itemId == other.itemId && size.id == other.size.id && note == other.note &&
            toppings.map { it.id }.toSet() == other.toppings.map { it.id }.toSet()
}

internal fun List<CartLine>.addLine(line: CartLine): List<CartLine> {
    val index = indexOfFirst { it.matches(line) }
    if (index == -1) return this + line
    return toMutableList().apply {
        this[index] = line.copy(quantity = (this[index].quantity + line.quantity).coerceAtMost(99))
    }
}

internal fun List<CartLine>.updateQuantity(index: Int, delta: Int): List<CartLine> {
    val line = getOrNull(index) ?: return this
    val next = line.quantity + delta
    if (next > 99) return this
    return toMutableList().apply {
        if (next <= 0) removeAt(index) else this[index] = line.copy(quantity = next)
    }
}

internal data class CartState(val lines: List<CartLine>? = null, val error: String? = null)
@Serializable internal data class VoucherCheck(val shopId: String, val code: String, val subtotal: Long)
@Serializable internal data class VoucherDiscount(val discount: Long)
@Serializable internal data class VoucherError(val error: String)
@Serializable internal data class QuoteRequest(
    val shopId: String, val address: String, val codSubtotal: Long, val prepaid: Boolean = false
)
@Serializable internal data class DeliveryQuote(val quoteId: String, val shippingFee: Long, val expiresAt: String, val simulated: Boolean)
@Serializable internal data class ShopVoucher(
    val code: String, val type: String, val value: Long, val minOrder: Long,
    val startsOn: String, val expiresOn: String, val maxUses: Int, val usedCount: Int = 0
)
@Serializable internal data class WalletTransaction(
    val id: String, val orderId: String? = null, val type: String,
    val amount: Long, val balanceAfter: Long, val note: String = "", val createdAt: String
)
@Serializable internal data class WalletResponse(
    val balance: Long, val transactions: List<WalletTransaction> = emptyList()
)
@Serializable internal data class TopupRequest(val amount: Long)
@Serializable internal data class TopupResponse(val balance: Long, val transaction: WalletTransaction)
@Serializable internal data class OrderItemRequest(
    val itemId: String, val sizeId: String, val toppingIds: List<String>, val quantity: Int, val note: String
)
@Serializable internal data class OrderRequest(
    val shopId: String, val quoteId: String, val address: String, val customerName: String,
    val customerPhone: String, val deliveryNote: String, val expectedTotal: Long,
    val voucherCode: String?, val lines: List<OrderItemRequest>, val paymentMethod: String = "COD"
)
@Serializable internal data class PlacedOrder(
    val id: String, val status: String, val subtotal: Long, val discount: Long,
    val shippingFee: Long, val total: Long, val paymentMethod: String = "COD",
    val paid: Boolean = false, val refunded: Boolean = false, val walletBalance: Long? = null
)
@Serializable internal data class OrderDetailItem(
    val itemName: String, val unitPrice: Long = 0, val quantity: Int,
    val note: String = "", val options: List<MenuOption> = emptyList()
)
@Serializable internal data class OrderStatus(
    val id: String, val status: String, val total: Long, val shopName: String = "",
    val address: String = "", val deliveryNote: String = "",
    val subtotal: Long = 0, val discount: Long = 0, val shippingFee: Long = 0,
    val rejectReason: String? = null,
    val driverName: String? = null, val driverPhone: String? = null, val plate: String? = null,
    val paymentMethod: String = "COD", val paid: Boolean = false, val refunded: Boolean = false,
    val refundNote: String? = null,
    val items: List<OrderDetailItem> = emptyList()
)
@Serializable internal data class CustomerOrder(
    val id: String, val shopId: String, val shopName: String, val status: String,
    val total: Long, val createdAt: String, val rejectReason: String? = null,
    val rating: Int? = null, val reviewComment: String? = null,
    val driverName: String? = null, val driverPhone: String? = null, val plate: String? = null,
    val paymentMethod: String = "COD", val paid: Boolean = false, val refunded: Boolean = false,
    val refundNote: String? = null
)
@Serializable internal data class ReviewRequest(val rating: Int, val comment: String)
@Serializable internal data class ReviewResult(val rating: Int, val comment: String)
@Serializable internal data class ReorderResult(val shopId: String, val lines: List<CartLine>)

internal interface CartApi {
    @GET("shops/{id}/vouchers")
    suspend fun shopVouchers(@Path("id") shopId: String): List<ShopVoucher>

    @GET("wallet")
    suspend fun wallet(): WalletResponse

    @POST("wallet/topup")
    suspend fun topup(@Body request: TopupRequest): TopupResponse

    @POST("vouchers/validate")
    suspend fun validate(@Body check: VoucherCheck): VoucherDiscount

    @POST("quotes")
    suspend fun quote(@Body request: QuoteRequest): DeliveryQuote

    @POST("orders")
    suspend fun order(@Body request: OrderRequest): PlacedOrder

    @GET("orders/{id}")
    suspend fun orderStatus(@Path("id") id: String): OrderStatus

    @GET("orders")
    suspend fun orders(): List<CustomerOrder>

    @POST("orders/{id}/review")
    suspend fun review(@Path("id") id: String, @Body request: ReviewRequest): ReviewResult

    @POST("orders/{id}/reorder")
    suspend fun reorder(@Path("id") id: String): ReorderResult
}

internal data class VoucherState(
    val code: String = "", val subtotal: Long = -1, val discount: Long = 0,
    val busy: Boolean = false, val message: String? = null
)
internal data class CheckoutState(
    val quote: DeliveryQuote? = null, val address: String = "", val prepaidQuote: Boolean = false,
    val order: PlacedOrder? = null,
    val tracking: OrderStatus? = null, val busy: Boolean = false, val message: String? = null
)
internal data class WalletState(
    val balance: Long? = null, val transactions: List<WalletTransaction> = emptyList(),
    val busy: Boolean = false, val message: String? = null
)
internal data class HistoryState(
    val orders: List<CustomerOrder>? = null, val message: String? = null,
    val busyOrderId: String? = null, val reorderReady: Boolean = false,
    val reorderShopId: String? = null, val selectedOrder: OrderStatus? = null,
    val detailBusy: Boolean = false
)

internal class CartViewModel(application: Application) : AndroidViewModel(application) {
    private val store = application.cartStore
    @Volatile private var token: String? = null
    private val api = ApiClient(BuildConfig.BASE_URL) { token }.create<CartApi>()
    private val _addState = MutableStateFlow<AddState>(AddState.Ready)
    val addState = _addState.asStateFlow()
    private val _voucher = MutableStateFlow(VoucherState())
    val voucher = _voucher.asStateFlow()
    private val _checkout = MutableStateFlow(CheckoutState())
    val checkout = _checkout.asStateFlow()
    private val _history = MutableStateFlow(HistoryState())
    val history = _history.asStateFlow()
    private val _wallet = MutableStateFlow(WalletState())
    val wallet = _wallet.asStateFlow()
    private val _shopVouchers = MutableStateFlow<List<ShopVoucher>>(emptyList())
    val shopVouchers = _shopVouchers.asStateFlow()
    val cart = store.data.map { CartState(lines = decodeCart(it[cartKey])) }
        .catch { error ->
            if (error !is IOException && error !is SerializationException) throw error
            emit(CartState(error = "Không thể đọc giỏ hàng. Hãy mở lại ứng dụng để thử lại."))
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, CartState())
    val lastOrderId = store.data.map { it[lastOrderIdKey] }
        .catch { error -> if (error is IOException) emit(null) else throw error }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    suspend fun prepareAccount(userId: String, sessionToken: String): Boolean = try {
        store.edit { preferences ->
            if (preferences[cartOwnerKey] != userId) {
                preferences.remove(cartKey)
                preferences.remove(lastOrderIdKey)
                preferences[cartOwnerKey] = userId
            }
        }
        _addState.value = AddState.Ready
        _voucher.value = VoucherState()
        _checkout.value = CheckoutState()
        _history.value = HistoryState()
        _wallet.value = WalletState()
        _shopVouchers.value = emptyList()
        token = sessionToken
        refreshWallet()
        true
    } catch (_: IOException) {
        false
    }

    fun closeAccount() {
        token = null
        _history.value = HistoryState()
        _wallet.value = WalletState()
        _shopVouchers.value = emptyList()
    }

    fun refreshWallet() {
        val activeToken = token ?: return
        if (_wallet.value.busy) return
        _wallet.value = _wallet.value.copy(busy = true, message = null)
        viewModelScope.launch {
            val result = try {
                val res = api.wallet()
                WalletState(balance = res.balance, transactions = res.transactions)
            } catch (e: HttpException) {
                _wallet.value.copy(busy = false, message = apiError(e))
            } catch (_: IOException) {
                _wallet.value.copy(busy = false, message = "Không kết nối được API để tải ví ảo.")
            } catch (_: SerializationException) {
                _wallet.value.copy(busy = false, message = "Dữ liệu ví ảo không hợp lệ.")
            }
            if (token == activeToken) _wallet.value = result
        }
    }

    fun topupWallet(amount: Long) {
        val activeToken = token ?: return
        if (_wallet.value.busy) return
        _wallet.value = _wallet.value.copy(busy = true, message = null)
        viewModelScope.launch {
            val result = try {
                val res = api.topup(TopupRequest(amount))
                WalletState(
                    balance = res.balance,
                    transactions = listOf(res.transaction) + _wallet.value.transactions,
                    message = "Đã nạp tiền vào ví ảo thành công."
                )
            } catch (e: HttpException) {
                _wallet.value.copy(busy = false, message = apiError(e))
            } catch (_: IOException) {
                _wallet.value.copy(busy = false, message = "Không kết nối được API để nạp ví.")
            } catch (_: SerializationException) {
                _wallet.value.copy(busy = false, message = "Dữ liệu nạp ví không hợp lệ.")
            }
            if (token == activeToken) _wallet.value = result
        }
    }

    fun loadShopVouchers(shopId: String) {
        viewModelScope.launch {
            runCatching { api.shopVouchers(shopId) }
                .onSuccess { _shopVouchers.value = it }
        }
    }

    suspend fun clearForNewShop(): Boolean = try {
        store.edit { it.remove(cartKey) }
        _voucher.value = VoucherState()
        _checkout.value = CheckoutState()
        true
    } catch (_: IOException) {
        false
    }

    fun refreshHistory() {
        val activeToken = token ?: return
        if (_history.value.busyOrderId != null) return
        val currentDetail = _history.value.selectedOrder
        _history.value = _history.value.copy(message = null)
        viewModelScope.launch {
            val result = try {
                val orders = api.orders()
                val refreshedDetail = currentDetail?.let { runCatching { api.orderStatus(it.id) }.getOrDefault(it) }
                _history.value.copy(orders = orders, selectedOrder = refreshedDetail, message = null)
            } catch (e: HttpException) {
                _history.value.copy(message = apiError(e))
            } catch (_: IOException) {
                _history.value.copy(message = "Không kết nối được API để tải lịch sử đơn.")
            } catch (_: SerializationException) {
                _history.value.copy(message = "Dữ liệu lịch sử đơn không hợp lệ.")
            }
            if (token == activeToken) _history.value = result
        }
    }

    fun openOrderDetail(id: String) {
        val activeToken = token ?: return
        if (_history.value.detailBusy) return
        _history.value = _history.value.copy(detailBusy = true, message = null)
        viewModelScope.launch {
            val result = try {
                _history.value.copy(selectedOrder = api.orderStatus(id), detailBusy = false)
            } catch (e: HttpException) {
                _history.value.copy(message = apiError(e), detailBusy = false)
            } catch (_: IOException) {
                _history.value.copy(message = "Không kết nối được API để theo dõi đơn.", detailBusy = false)
            } catch (_: SerializationException) {
                _history.value.copy(message = "API trả về trạng thái đơn không hợp lệ.", detailBusy = false)
            }
            if (token == activeToken) _history.value = result
        }
    }

    fun closeOrderDetail() {
        _history.value = _history.value.copy(selectedOrder = null)
    }

    fun submitReview(id: String, rating: Int, comment: String) {
        val activeToken = token ?: return
        if (_history.value.busyOrderId != null) return
        _history.value = _history.value.copy(busyOrderId = id, message = null)
        viewModelScope.launch {
            val result = try {
                val saved = api.review(id, ReviewRequest(rating, comment.trim()))
                _history.value.copy(orders = _history.value.orders?.map {
                    if (it.id == id) it.copy(rating = saved.rating, reviewComment = saved.comment) else it
                }, message = "Đã gửi đánh giá.")
            } catch (e: HttpException) {
                _history.value.copy(message = apiError(e))
            } catch (_: IOException) {
                _history.value.copy(message = "Không kết nối được API để gửi đánh giá.")
            } catch (_: SerializationException) {
                _history.value.copy(message = "API trả về đánh giá không hợp lệ.")
            }
            if (token == activeToken) _history.value = result.copy(busyOrderId = null)
        }
    }

    fun reorder(id: String) {
        val activeToken = token ?: return
        if (_history.value.busyOrderId != null) return
        _history.value = _history.value.copy(busyOrderId = id, message = null)
        viewModelScope.launch {
            val result = try {
                val restored = api.reorder(id)
                if (token != activeToken) return@launch
                store.edit { preferences ->
                    preferences[cartKey] = Json.encodeToString(restored.lines.map { it.copy(shopId = restored.shopId) })
                    preferences.remove(lastOrderIdKey)
                }
                _voucher.value = VoucherState()
                _checkout.value = CheckoutState()
                _history.value.copy(reorderReady = true, reorderShopId = restored.shopId)
            } catch (e: HttpException) {
                _history.value.copy(message = apiError(e))
            } catch (_: IOException) {
                _history.value.copy(message = "Không kết nối được API để đặt lại đơn.")
            } catch (_: SerializationException) {
                _history.value.copy(message = "API trả về giỏ hàng không hợp lệ.")
            }
            if (token == activeToken) _history.value = result.copy(busyOrderId = null)
        }
    }

    fun consumeReorder() { _history.value = _history.value.copy(reorderReady = false) }

    fun add(shopId: String, item: MenuItem, size: MenuOption, toppings: List<MenuOption>, note: String) {
        if (_addState.value == AddState.Saving) return
        require(size in item.sizes && toppings.all { it in item.toppings } &&
            toppings.distinct().size <= item.maxToppings)
        val line = CartLine(item.id, item.name, item.price, size, toppings.distinct(), note, shopId = shopId)
        _addState.value = AddState.Saving
        viewModelScope.launch {
            try {
                store.edit { preferences ->
                    val existing = decodeCart(preferences[cartKey])
                    check(existing.all { it.shopId == shopId }) { "Giỏ đang chứa món của quán khác" }
                    preferences[cartKey] = Json.encodeToString(existing.addLine(line))
                }
                _voucher.value = VoucherState()
                _checkout.value = CheckoutState()
                _addState.value = AddState.Saved
            } catch (_: IOException) {
                _addState.value = AddState.Failed
            } catch (_: SerializationException) {
                _addState.value = AddState.Failed
            } catch (_: IllegalStateException) {
                _addState.value = AddState.Failed
            }
        }
    }

    fun acknowledgeSave() {
        _addState.value = AddState.Ready
    }

    fun updateLineQuantity(index: Int, delta: Int) {
        if (_checkout.value.busy || _checkout.value.order != null) return
        viewModelScope.launch {
            try {
                store.edit { preferences ->
                    val updated = decodeCart(preferences[cartKey]).updateQuantity(index, delta)
                    if (updated.isEmpty()) preferences.remove(cartKey)
                    else preferences[cartKey] = Json.encodeToString(updated)
                }
                _voucher.value = VoucherState()
                _checkout.value = CheckoutState()
            } catch (_: IOException) {
                _checkout.value = _checkout.value.copy(message = "Không thể cập nhật giỏ hàng. Hãy thử lại.")
            }
        }
    }

    fun clearCart() {
        viewModelScope.launch {
            try {
                store.edit { it.remove(cartKey) }
                _voucher.value = VoucherState()
                _checkout.value = CheckoutState()
            } catch (_: IOException) {
                _checkout.value = _checkout.value.copy(message = "Không thể xóa giỏ hàng. Hãy thử lại.")
            }
        }
    }

    fun clearVoucher() {
        _voucher.value = VoucherState()
        if (_checkout.value.order == null) _checkout.value = CheckoutState()
    }

    fun applyVoucher(code: String) {
        if (_voucher.value.busy) return
        val lines = cart.value.lines.orEmpty()
        val shopId = lines.firstOrNull()?.shopId ?: return
        val subtotal = lines.sumOf { it.total }
        _voucher.value = VoucherState(busy = true)
        viewModelScope.launch {
            try {
                val normalized = code.trim().uppercase()
                val result = api.validate(VoucherCheck(shopId, normalized, subtotal))
                _voucher.value = VoucherState(normalized, subtotal, result.discount)
                // Discount changes COD total, so clear any previous shipping quote cleanly.
                if (_checkout.value.order == null) _checkout.value = CheckoutState()
            } catch (e: HttpException) {
                _voucher.value = VoucherState(message = apiError(e))
            } catch (_: IOException) {
                _voucher.value = VoucherState(message = "Không kết nối được API để kiểm tra mã.")
            } catch (_: SerializationException) {
                _voucher.value = VoucherState(message = "API trả về dữ liệu không hợp lệ.")
            }
        }
    }

    fun requestQuote(address: String, prepaid: Boolean) {
        if (_checkout.value.busy || _checkout.value.order != null) return
        val shopId = cart.value.lines?.firstOrNull()?.shopId ?: return
        val trimmed = address.trim()
        _checkout.value = CheckoutState(busy = true)
        viewModelScope.launch {
            try {
                val subtotal = cart.value.lines.orEmpty().sumOf { it.total }
                val discount = if (_voucher.value.subtotal == subtotal) _voucher.value.discount else 0
                _checkout.value = CheckoutState(
                    quote = api.quote(QuoteRequest(shopId, trimmed, if (prepaid) 0L else subtotal - discount, prepaid)),
                    address = trimmed, prepaidQuote = prepaid
                )
            } catch (e: HttpException) {
                _checkout.value = CheckoutState(message = apiError(e))
            } catch (_: IOException) {
                _checkout.value = CheckoutState(message = "Không kết nối được API để báo giá.")
            } catch (_: SerializationException) {
                _checkout.value = CheckoutState(message = "API trả về báo giá không hợp lệ.")
            }
        }
    }

    fun placeOrder(name: String, phone: String, address: String, deliveryNote: String, paymentMethod: String) {
        val state = _checkout.value
        val lines = cart.value.lines.orEmpty()
        val shopId = lines.firstOrNull()?.shopId ?: return
        val quote = state.quote ?: return
        val prepaid = paymentMethod != "COD"
        if (state.busy || state.order != null || state.address != address.trim() ||
            state.prepaidQuote != prepaid || lines.any { it.shopId != shopId } ||
            paymentMethod !in setOf("COD", "WALLET", "PREPAID_DEMO")) return
        val subtotal = lines.sumOf { it.total }
        val discount = if (_voucher.value.subtotal == subtotal) _voucher.value.discount else 0
        val voucherCode = _voucher.value.code.takeIf { _voucher.value.subtotal == subtotal && it.isNotEmpty() }
        val request = OrderRequest(shopId, quote.quoteId, state.address, name.trim(), phone.trim(), deliveryNote.trim(),
            subtotal - discount + quote.shippingFee, voucherCode,
            lines.map { OrderItemRequest(it.itemId, it.size.id, it.toppings.map { option -> option.id }, it.quantity, it.note) },
            paymentMethod)
        _checkout.value = state.copy(busy = true, message = null)
        viewModelScope.launch {
            try {
                val order = api.order(request)
                _checkout.value = CheckoutState(order = order)
                order.walletBalance?.let { bal -> _wallet.value = _wallet.value.copy(balance = bal) }
                if (paymentMethod == "WALLET") refreshWallet()
                try {
                    store.edit {
                        it.remove(cartKey)
                        it[lastOrderIdKey] = order.id
                    }
                } catch (_: IOException) {
                    _checkout.value = _checkout.value.copy(message = "Đơn đã tạo nhưng không xóa được giỏ hàng.")
                }
            } catch (e: HttpException) {
                _checkout.value = state.copy(message = apiError(e))
            } catch (_: IOException) {
                _checkout.value = state.copy(message = "Không kết nối được API để đặt đơn. Kiểm tra với quán trước khi thử lại.")
            } catch (_: SerializationException) {
                _checkout.value = state.copy(message = "API trả về đơn hàng không hợp lệ.")
            }
        }
    }

    fun refreshOrder() {
        val id = _checkout.value.order?.id ?: lastOrderId.value ?: return
        if (_checkout.value.busy) return
        _checkout.value = _checkout.value.copy(busy = true, message = null)
        viewModelScope.launch {
            try {
                _checkout.value = _checkout.value.copy(tracking = api.orderStatus(id))
            } catch (e: HttpException) {
                _checkout.value = _checkout.value.copy(message = apiError(e))
            } catch (_: IOException) {
                _checkout.value = _checkout.value.copy(message = "Không kết nối được API để theo dõi đơn.")
            } catch (_: SerializationException) {
                _checkout.value = _checkout.value.copy(message = "API trả về trạng thái đơn không hợp lệ.")
            } finally {
                _checkout.value = _checkout.value.copy(busy = false)
            }
        }
    }

    private fun apiError(error: HttpException): String = runCatching {
        error.response()?.errorBody()?.string()?.let { Json.decodeFromString<VoucherError>(it).error }
    }.getOrNull() ?: "API trả về lỗi HTTP ${error.code()}."

    private fun decodeCart(value: String?): List<CartLine> =
        value?.let { Json.decodeFromString(it) } ?: emptyList()
}

internal enum class AddState { Ready, Saving, Saved, Failed }
