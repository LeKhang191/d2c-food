package vn.edu.d2cfb.customer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import retrofit2.HttpException
import retrofit2.http.GET
import retrofit2.http.Path
import vn.edu.d2cfb.core.network.ApiClient

internal interface MenuApi {
    @GET("shops")
    suspend fun shops(): List<ShopSummary>

    @GET("shops/{id}/menu")
    suspend fun menu(@Path("id") shopId: String): ShopMenu

    @GET("shops/{id}/status")
    suspend fun status(@Path("id") shopId: String): ShopStatusResponse
}

@Serializable internal data class ShopSummary(val id: String, val name: String)
@Serializable internal data class ShopStatusResponse(val status: String, val busyUntil: String? = null)

internal sealed interface MenuState {
    data object Loading : MenuState
    data class Loaded(val shop: ShopMenu, val status: ShopStatusResponse,
        val shops: List<ShopSummary>) : MenuState
    data class Error(val message: String) : MenuState
}

internal class MenuViewModel : ViewModel() {
    private val api = ApiClient(BuildConfig.BASE_URL) { null }.create<MenuApi>()
    private val _state = MutableStateFlow<MenuState>(MenuState.Loading)
    val state = _state.asStateFlow()
    private var request: Job? = null
    private var selectedShopId: String? = null

    fun selectShop(id: String) {
        if (selectedShopId == id) return
        selectedShopId = id
        request?.cancel()
        request = null
        refresh()
    }

    fun refresh() {
        if (request?.isActive == true) return
        request = viewModelScope.launch {
            _state.value = MenuState.Loading
            _state.value = try {
                val shops = api.shops()
                if (shops.isEmpty()) MenuState.Error("Chưa có quán nào để đặt món.") else {
                    val id = selectedShopId?.takeIf { chosen -> shops.any { it.id == chosen } }
                        ?: shops.first().id
                    selectedShopId = id
                    MenuState.Loaded(api.menu(id), api.status(id), shops)
                }
            } catch (e: HttpException) {
                MenuState.Error("API trả về lỗi HTTP ${e.code()}.")
            } catch (_: IOException) {
                MenuState.Error("Không kết nối được API tại ${BuildConfig.BASE_URL}")
            } catch (_: SerializationException) {
                MenuState.Error("Dữ liệu thực đơn không đúng định dạng.")
            }
        }
    }
}
