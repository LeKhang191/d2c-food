package vn.edu.d2cfb.customer

import kotlinx.serialization.Serializable

@Serializable
internal data class MenuOption(val id: String, val name: String, val extraPrice: Long)

@Serializable
internal data class MenuItem(
    val id: String,
    val name: String,
    val description: String,
    val category: String,
    val price: Long,
    val sizes: List<MenuOption>,
    val toppings: List<MenuOption>,
    val imageUrl: String? = null,
    val maxToppings: Int = 10
)

@Serializable
internal data class ShopMenu(val id: String, val name: String, val items: List<MenuItem>)
