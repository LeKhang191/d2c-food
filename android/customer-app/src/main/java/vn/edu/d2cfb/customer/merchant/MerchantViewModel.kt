package vn.edu.d2cfb.customer.merchant

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.messaging.FirebaseMessaging
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import vn.edu.d2cfb.core.network.ApiClient
import vn.edu.d2cfb.customer.BuildConfig
import vn.edu.d2cfb.customer.DeviceToken
import vn.edu.d2cfb.customer.PushApi
import vn.edu.d2cfb.customer.PushSettings

@Serializable internal data class Login(val phone: String, val password: String, val role: String)
@Serializable internal data class Registration(
    val phone: String, val password: String, val name: String, val role: String,
    val shopName: String? = null, val shopAddress: String? = null
)
@Serializable internal data class Session(
    val token: String, val userId: String, val role: String, val shopId: String? = null
)
@Serializable internal data class UserProfile(
    val phone: String, val name: String, val birthday: String? = null, val walletBalance: Long? = null
)
@Serializable internal data class PickupAddress(val address: String)
@Serializable internal data class BirthdayUpdate(val birthday: String?)
@Serializable internal data class PasswordChange(val currentPassword: String, val newPassword: String)
@Serializable internal data class PasswordChanged(val ok: Boolean)
@Serializable internal data class DishOption(val id: String, val name: String, val extraPrice: Int)
@Serializable internal data class EditableOption(val id: String? = null, val name: String, val extraPrice: Int)
@Serializable internal data class Dish(
    val id: String, val name: String, val price: Int,
    val categoryId: String = "", val category: String = "", val description: String = "",
    val imageUrl: String? = null, val maxToppings: Int = 10,
    val sizes: List<DishOption> = emptyList(), val toppings: List<DishOption> = emptyList()
)
@Serializable internal data class Shop(val name: String, val items: List<Dish>)
@Serializable internal data class DishUpdate(
    val categoryId: String? = null, val name: String, val description: String, val price: Int,
    val imageUrl: String?, val maxToppings: Int,
    val sizes: List<EditableOption>? = null, val toppings: List<EditableOption>? = null
)
@Serializable internal data class DeletedItem(val id: String)
@Serializable internal data class Category(val id: String, val name: String, val itemCount: Int = 0)
@Serializable internal data class NewCategory(val name: String)
@Serializable internal data class DeletedCategory(val id: String)
@Serializable internal data class NewOption(val name: String, val extraPrice: Int)
@Serializable internal data class NewDish(
    val categoryId: String, val name: String, val description: String, val price: Int,
    val sizes: List<NewOption>, val toppings: List<NewOption>, val imageUrl: String? = null,
    val maxToppings: Int = 10
)
@Serializable internal data class ApiMessage(val error: String)
@Serializable internal data class ShopActivityStatus(val status: String, val busyUntil: String? = null)
@Serializable internal data class SetShopStatus(val status: String, val minutes: Int? = null)
@Serializable internal data class ShopSchedule(
    val weekday: Int, val isOpen: Boolean, val openTime: String? = null, val closeTime: String? = null
)
@Serializable internal data class ShopOverride(
    val date: String, val isOpen: Boolean, val openTime: String? = null, val closeTime: String? = null
)
@Serializable internal data class DeletedOverride(val date: String)
@Serializable internal data class OrderOption(val id: String, val name: String, val extraPrice: Int)
@Serializable internal data class OrderItem(val itemName: String, val quantity: Int, val note: String, val options: List<OrderOption>)
@Serializable internal data class MerchantOrder(
    val id: String, val status: String, val rejectReason: String? = null,
    val customerName: String, val customerPhone: String,
    val address: String, val deliveryNote: String = "", val total: Int, val createdAt: String,
    val deliveryStartedAt: String? = null, val items: List<OrderItem>,
    val driverName: String? = null, val driverPhone: String? = null, val plate: String? = null,
    val deliveryPartner: String = "",
    val paymentMethod: String = "COD", val paid: Boolean = false, val refunded: Boolean = false,
    val refundNote: String? = null
)
@Serializable internal data class RejectReason(val reason: String)
@Serializable internal data class OrderActionResult(
    val id: String, val status: String, val rejectReason: String? = null,
    val simulated: Boolean = false, val refunded: Boolean = false, val refundNote: String? = null
)
@Serializable internal data class Voucher(
    val code: String, val type: String, val value: Int, val minOrder: Int,
    val startsOn: String, val expiresOn: String, val maxUses: Int, val usedCount: Int = 0
)
@Serializable internal data class NewVoucher(
    val code: String, val type: String, val value: Int, val minOrder: Int,
    val startsOn: String, val expiresOn: String, val maxUses: Int
)

internal interface MerchantApi {
    @POST("auth/login")
    suspend fun login(@Body login: Login): Session

    @POST("auth/register")
    suspend fun register(@Body registration: Registration): Session

    @GET("me")
    suspend fun profile(): UserProfile

    @GET("shop/pickup")
    suspend fun pickup(): PickupAddress

    @PUT("shop/pickup")
    suspend fun updatePickup(@Body update: PickupAddress): PickupAddress

    @PATCH("me")
    suspend fun updateBirthday(@Body update: BirthdayUpdate): UserProfile

    @POST("auth/change-password")
    suspend fun changePassword(@Body change: PasswordChange): PasswordChanged

    @GET("shops/{id}/menu")
    suspend fun menu(@Path("id") shopId: String): Shop

    @PATCH("shop/items/{id}")
    suspend fun updateItem(@Path("id") itemId: String, @Body item: DishUpdate): Dish

    @DELETE("shop/items/{id}")
    suspend fun deleteItem(@Path("id") itemId: String): DeletedItem

    @GET("shop/categories")
    suspend fun categories(): List<Category>

    @POST("shop/categories")
    suspend fun createCategory(@Body category: NewCategory): Category

    @PATCH("shop/categories/{id}")
    suspend fun updateCategory(@Path("id") categoryId: String, @Body category: NewCategory): Category

    @DELETE("shop/categories/{id}")
    suspend fun deleteCategory(@Path("id") categoryId: String): DeletedCategory

    @POST("shop/items")
    suspend fun createItem(@Body item: NewDish): Dish

    @GET("shops/{id}/status")
    suspend fun shopStatus(@Path("id") shopId: String): ShopActivityStatus

    @PUT("shop/status")
    suspend fun setShopStatus(@Body status: SetShopStatus): ShopActivityStatus

    @GET("shop/schedule")
    suspend fun schedule(): List<ShopSchedule>

    @PUT("shop/schedule")
    suspend fun saveSchedule(@Body schedule: ShopSchedule): ShopSchedule

    @GET("shop/overrides")
    suspend fun overrides(): List<ShopOverride>

    @PUT("shop/overrides")
    suspend fun saveOverride(@Body override: ShopOverride): ShopOverride

    @DELETE("shop/overrides/{date}")
    suspend fun deleteOverride(@Path("date") date: String): DeletedOverride

    @GET("shop/orders")
    suspend fun orders(): List<MerchantOrder>

    @POST("orders/{id}/accept")
    suspend fun acceptOrder(@Path("id") id: String): OrderActionResult

    @POST("orders/{id}/reject")
    suspend fun rejectOrder(@Path("id") id: String, @Body reason: RejectReason): OrderActionResult

    @POST("orders/{id}/call-shipper")
    suspend fun callShipper(@Path("id") id: String): OrderActionResult

    @POST("orders/{id}/demo-next")
    suspend fun advanceDemoDelivery(@Path("id") id: String): OrderActionResult

    @GET("shop/vouchers")
    suspend fun vouchers(): List<Voucher>

    @POST("shop/vouchers")
    suspend fun createVoucher(@Body voucher: NewVoucher): Voucher

    @PATCH("shop/vouchers/{code}")
    suspend fun updateVoucher(@Path("code") code: String, @Body voucher: NewVoucher): Voucher

    @DELETE("shop/vouchers/{code}")
    suspend fun deleteVoucher(@Path("code") code: String): DeletedVoucher
}

@Serializable internal data class DeletedVoucher(val code: String)

internal data class MerchantState(
    val signedIn: Boolean = false,
    val userId: String? = null,
    val role: String? = null,
    val profile: UserProfile? = null,
    val pickupAddress: String? = null,
    val shop: Shop? = null,
    val categories: List<Category> = emptyList(),
    val activityStatus: ShopActivityStatus? = null,
    val schedule: List<ShopSchedule> = emptyList(),
    val overrides: List<ShopOverride> = emptyList(),
    val orders: List<MerchantOrder> = emptyList(),
    val rejectingOrder: String? = null,
    val vouchers: List<Voucher> = emptyList(),
    val busy: Boolean = false,
    val editing: Dish? = null,
    val creatingCategory: Boolean = false,
    val editingCategory: Category? = null,
    val creatingItem: Boolean = false,
    val creatingVoucher: Boolean = false,
    val editingVoucher: Voucher? = null,
    val message: String? = null
)

internal class MerchantViewModel(application: Application) : AndroidViewModel(application) {
    @Volatile private var session: Session? = null
    private val api = ApiClient(BuildConfig.BASE_URL) { session?.token }.create<MerchantApi>()
    private val pushApi = ApiClient(BuildConfig.BASE_URL) { null }.create<PushApi>()
    private val current = MutableStateFlow(MerchantState())
    val state = current.asStateFlow()
    fun customerToken(): String? = session?.takeIf { it.role == "CUSTOMER" }?.token

    fun syncPush(enabled: Boolean) {
        val signedIn = session ?: return
        if (!enabled) {
            PushSettings.token(getApplication())?.let { token ->
                viewModelScope.launch {
                    try { pushApi.unregister("Bearer ${signedIn.token}", DeviceToken(token)) }
                    catch (_: Exception) { /* local preference already prevents display */ }
                }
            }
            return
        }
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            if (session?.userId != signedIn.userId) return@addOnSuccessListener
            PushSettings.saveToken(getApplication(), token)
            viewModelScope.launch {
                repeat(3) { attempt ->
                    if (session?.token != signedIn.token ||
                        !PushSettings.accepts(getApplication(), signedIn.userId)) return@launch
                    try {
                        pushApi.register("Bearer ${signedIn.token}", DeviceToken(token))
                        Log.i("D2CFoodPush", "Device registered for ${signedIn.role}")
                        return@launch
                    } catch (error: Exception) {
                        Log.w("D2CFoodPush", "Registration failed: ${error.javaClass.simpleName}")
                        if (error is HttpException && error.code() in 400..499) return@launch
                        if (attempt < 2) delay(2_000L * (attempt + 1))
                    }
                }
            }
        }.addOnFailureListener { error ->
            Log.w("D2CFoodPush", "FCM token unavailable: ${error.javaClass.simpleName}")
        }
    }

    fun clearMessage() { current.value = current.value.copy(message = null) }

    fun loadProfile() = runRequest { if (session != null) {
        current.value = current.value.copy(profile = api.profile())
        if (session?.role == "MERCHANT") {
            current.value = current.value.copy(pickupAddress = api.pickup().address)
        }
    } }

    fun savePickupAddress(address: String) = runRequest {
        if (session?.role == "MERCHANT") {
            val saved = api.updatePickup(PickupAddress(address.trim()))
            current.value = current.value.copy(pickupAddress = saved.address,
                message = "Đã lưu địa chỉ lấy hàng.")
        }
    }

    fun updateBirthday(birthday: String?) = runRequest {
        if (session != null) {
            current.value = current.value.copy(profile = api.updateBirthday(BirthdayUpdate(birthday)),
                message = "Đã lưu ngày sinh.")
        }
    }

    fun changePassword(currentPassword: String, newPassword: String) = runRequest {
        if (session != null) {
            api.changePassword(PasswordChange(currentPassword, newPassword))
            current.value = current.value.copy(message = "Đã đổi mật khẩu.")
        }
    }

    fun login(role: String, phone: String, password: String) = runRequest {
        openSession(api.login(Login(phone.trim(), password, role)), role)
    }

    fun register(role: String, phone: String, password: String, name: String,
        shopName: String, shopAddress: String) = runRequest {
        openSession(api.register(Registration(phone.trim(), password, name.trim(), role,
            shopName.trim().takeIf { role == "MERCHANT" }, shopAddress.trim().takeIf { role == "MERCHANT" })), role)
    }

    private suspend fun openSession(result: Session, expectedRole: String) {
        if (result.role != expectedRole || (result.role == "MERCHANT" && result.shopId == null)) {
            current.value = current.value.copy(message = "Vai trò tài khoản không khớp.")
            return
        }
        session = result
        PushSettings.setUser(getApplication(), result.userId)
        current.value = MerchantState(signedIn = true, userId = result.userId, role = result.role, busy = true)
        result.shopId?.let { if (result.role == "MERCHANT") loadMenu(it) }
    }

    fun refresh() = runRequest { session?.shopId?.let { loadMenu(it) } }

    private suspend fun loadMenu(shopId: String) {
        current.value = current.value.copy(shop = api.menu(shopId), categories = api.categories(),
            vouchers = api.vouchers(), activityStatus = api.shopStatus(shopId), orders = api.orders())
        current.value = current.value.copy(schedule = api.schedule(), overrides = api.overrides())
    }

    fun refreshOrders() = runRequest { current.value = current.value.copy(orders = api.orders()) }

    fun acceptOrder(id: String) = runRequest {
        val result = api.acceptOrder(id)
        current.value = current.value.copy(orders = current.value.orders.map {
            if (it.id == result.id) it.copy(status = result.status) else it
        }, message = "Đã nhận đơn ${id.take(8)}.")
    }

    fun showRejectDialog(id: String?) {
        if (!current.value.busy) current.value = current.value.copy(rejectingOrder = id, message = null)
    }

    fun rejectOrder(id: String, reason: String) = runRequest {
        val result = api.rejectOrder(id, RejectReason(reason.trim()))
        current.value = current.value.copy(orders = current.value.orders.map {
            if (it.id == result.id) it.copy(status = result.status, rejectReason = result.rejectReason,
                refunded = result.refunded, refundNote = result.refundNote) else it
        }, rejectingOrder = null, message = result.refundNote ?: "Đã từ chối đơn ${id.take(8)}.")
    }

    fun callShipper(id: String) = runRequest {
        val result = api.callShipper(id)
        current.value = current.value.copy(orders = current.value.orders.map {
            if (it.id == result.id) it.copy(status = result.status,
                deliveryPartner = if (result.simulated) "DEMO" else "AHAMOVE_STAGING") else it
        },
            message = if (result.simulated) "Đã gọi shipper giả lập cho đơn ${id.take(8)}."
                else "Đã gửi đơn ${id.take(8)} đến AhaMove staging.")
    }

    fun advanceDemoDelivery(id: String) = runRequest {
        api.advanceDemoDelivery(id)
        current.value = current.value.copy(orders = api.orders(),
            message = "Đã cập nhật tiến độ giao hàng giả lập cho đơn ${id.take(8)}.")
    }

    fun edit(dish: Dish?) {
        if (!current.value.busy) current.value = current.value.copy(editing = dish, message = null)
    }

    fun save(item: DishUpdate) = runRequest {
        val dish = current.value.editing ?: return@runRequest
        val updated = api.updateItem(dish.id, item)
        val shop = current.value.shop ?: return@runRequest
        val categories = api.categories()
        current.value = current.value.copy(
            shop = shop.copy(items = shop.items.map {
                if (it.id == updated.id) updated.copy(category = updated.category.ifBlank { it.category }) else it
            }),
            categories = categories,
            editing = null,
            message = "Đã lưu món ${updated.name}."
        )
    }

    fun deleteItem(id: String) = runRequest {
        api.deleteItem(id)
        val categories = api.categories()
        current.value = current.value.copy(
            shop = current.value.shop?.let { it.copy(items = it.items.filterNot { dish -> dish.id == id }) },
            categories = categories,
            message = "Đã xóa món khỏi thực đơn. Đơn cũ vẫn được giữ nguyên."
        )
    }

    fun showVoucherForm(show: Boolean) {
        if (!current.value.busy) current.value = current.value.copy(creatingVoucher = show, message = null)
    }

    fun editVoucher(voucher: Voucher?) {
        if (!current.value.busy) current.value = current.value.copy(editingVoucher = voucher, message = null)
    }

    fun showCategoryForm(show: Boolean) {
        if (!current.value.busy) current.value = current.value.copy(creatingCategory = show, message = null)
    }

    fun editCategory(category: Category?) {
        if (!current.value.busy) current.value = current.value.copy(editingCategory = category, message = null)
    }

    fun showItemForm(show: Boolean) {
        if (!current.value.busy) current.value = current.value.copy(creatingItem = show, message = null)
    }

    fun createCategory(name: String) = runRequest {
        val created = api.createCategory(NewCategory(name.trim()))
        current.value = current.value.copy(
            categories = current.value.categories + created,
            creatingCategory = false,
            message = "Đã tạo nhóm ${created.name}."
        )
    }

    fun updateCategory(name: String) = runRequest {
        val edited = current.value.editingCategory ?: return@runRequest
        val updated = api.updateCategory(edited.id, NewCategory(name.trim()))
        current.value = current.value.copy(
            categories = current.value.categories.map { if (it.id == updated.id) updated else it },
            shop = current.value.shop?.let { shop ->
                shop.copy(items = shop.items.map { dish ->
                    if (dish.categoryId == updated.id || dish.category == edited.name) dish.copy(category = updated.name)
                    else dish
                })
            },
            editingCategory = null,
            message = "Đã lưu nhóm ${updated.name}."
        )
    }

    fun deleteCategory(id: String) = runRequest {
        api.deleteCategory(id)
        current.value = current.value.copy(
            categories = current.value.categories.filterNot { it.id == id },
            message = "Đã xóa nhóm món."
        )
    }

    fun createItem(item: NewDish) = runRequest {
        val created = api.createItem(item)
        val categories = api.categories()
        current.value = current.value.copy(
            shop = current.value.shop?.let { shop -> shop.copy(items = shop.items +
                created.copy(category = categories.find { it.id == item.categoryId }?.name.orEmpty())) },
            categories = categories,
            creatingItem = false,
            message = "Đã tạo món ${created.name}."
        )
    }

    fun setShopStatus(status: String, minutes: Int? = null) = runRequest {
        val result = api.setShopStatus(SetShopStatus(status, minutes))
        current.value = current.value.copy(activityStatus = result, message = "Đã cập nhật trạng thái quán.")
    }

    fun saveSchedule(schedule: ShopSchedule) = runRequest {
        val saved = api.saveSchedule(schedule)
        current.value = current.value.copy(
            schedule = (current.value.schedule.filterNot { it.weekday == saved.weekday } + saved).sortedBy { it.weekday },
            message = "Đã lưu lịch thường ngày.")
        session?.shopId?.let { current.value = current.value.copy(activityStatus = api.shopStatus(it)) }
    }

    fun saveOverride(override: ShopOverride) = runRequest {
        val saved = api.saveOverride(override)
        current.value = current.value.copy(
            overrides = (current.value.overrides.filterNot { it.date == saved.date } + saved).sortedBy { it.date },
            message = "Đã lưu ngày tùy chỉnh.")
        session?.shopId?.let { current.value = current.value.copy(activityStatus = api.shopStatus(it)) }
    }

    fun deleteOverride(date: String) = runRequest {
        api.deleteOverride(date)
        current.value = current.value.copy(overrides = current.value.overrides.filterNot { it.date == date },
            message = "Đã xóa ngày tùy chỉnh.")
        session?.shopId?.let { current.value = current.value.copy(activityStatus = api.shopStatus(it)) }
    }

    fun createVoucher(voucher: NewVoucher) = runRequest {
        val created = api.createVoucher(voucher)
        current.value = current.value.copy(
            vouchers = listOf(created) + current.value.vouchers,
            creatingVoucher = false,
            message = "Đã tạo mã ${created.code}."
        )
    }

    fun updateVoucher(voucher: NewVoucher) = runRequest {
        val edited = current.value.editingVoucher ?: return@runRequest
        val updated = api.updateVoucher(edited.code, voucher)
        current.value = current.value.copy(
            vouchers = current.value.vouchers.map { if (it.code == updated.code) updated else it },
            editingVoucher = null, message = "Đã lưu mã ${updated.code}."
        )
    }

    fun deleteVoucher(code: String) = runRequest {
        api.deleteVoucher(code)
        current.value = current.value.copy(vouchers = current.value.vouchers.filterNot { it.code == code },
            message = "Đã xóa mã $code.")
    }

    fun logout() {
        val signedIn = session
        val token = PushSettings.token(getApplication())
        PushSettings.clearUser(getApplication())
        session = null
        current.value = MerchantState()
        if (signedIn != null && token != null) viewModelScope.launch {
            try { pushApi.unregister("Bearer ${signedIn.token}", DeviceToken(token)) }
            catch (_: Exception) { /* local account check still suppresses old pushes */ }
        }
    }

    private fun runRequest(block: suspend () -> Unit) {
        if (current.value.busy) return
        current.value = current.value.copy(busy = true, message = null)
        viewModelScope.launch {
            try {
                block()
            } catch (e: HttpException) {
                val detail = runCatching {
                    e.response()?.errorBody()?.string()?.let { Json.decodeFromString<ApiMessage>(it).error }
                }.getOrNull()
                val message = when (e.code()) {
                    401 -> if (current.value.signedIn) "Phiên đã hết hạn. Hãy đăng nhập lại."
                           else "Sai số điện thoại hoặc mật khẩu."
                    else -> detail ?: "API trả về lỗi HTTP ${e.code()}."
                }
                if (e.code() == 401) logout()
                current.value = current.value.copy(message = message)
            } catch (_: IOException) {
                current.value = current.value.copy(message = "Không kết nối được API tại ${BuildConfig.BASE_URL}")
            } catch (_: SerializationException) {
                current.value = current.value.copy(message = "API trả về dữ liệu không hợp lệ.")
            } finally {
                current.value = current.value.copy(busy = false)
            }
        }
    }
}
