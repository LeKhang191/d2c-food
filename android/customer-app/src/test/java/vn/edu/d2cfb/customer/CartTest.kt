package vn.edu.d2cfb.customer

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class CartTest {
    private val item = MenuItem(
        "bun-rieu", "Bún riêu", "", "Món chính", 35_000L,
        listOf(MenuOption("regular", "Tô thường", 0), MenuOption("large", "Tô lớn", 10_000)),
        listOf(MenuOption("cha", "Thêm chả", 8_000), MenuOption("gio", "Thêm giò", 12_000))
    )
    private val large = item.sizes.first { it.id == "large" }
    private val withoutOnion = CartLine(
        item.id, item.name, item.price, large, item.toppings.take(2), "không hành"
    )

    @Test
    fun differentNotesSplitAndMatchingSelectionsMergeRegardlessOfToppingOrder() {
        val extraOnion = withoutOnion.copy(note = "nhiều hành")
        val cart = emptyList<CartLine>()
            .addLine(withoutOnion)
            .addLine(extraOnion)
            .addLine(withoutOnion.copy(toppings = withoutOnion.toppings.reversed()))

        assertEquals(listOf("không hành", "nhiều hành"), cart.map { it.note })
        assertEquals(listOf(2, 1), cart.map { it.quantity })
        assertEquals(listOf(130_000L, 65_000L), cart.map { it.total })
    }

    @Test
    fun differentSizesOrToppingsSplit() {
        val cart = listOf(withoutOnion)
            .addLine(withoutOnion.copy(size = item.sizes.first()))
            .addLine(withoutOnion.copy(toppings = emptyList()))

        assertEquals(listOf(65_000L, 55_000L, 45_000L), cart.map { it.total })
    }

    @Test
    fun sameDishIdsFromDifferentShopsNeverMerge() {
        val cart = listOf(withoutOnion).addLine(withoutOnion.copy(shopId = "quan-khac"))
        assertEquals(2, cart.size)
    }

    @Test
    fun savedCartRetainsSelectionsNotesAndQuantity() {
        val cart = listOf(withoutOnion.copy(quantity = 2))
        assertEquals(cart, Json.decodeFromString<List<CartLine>>(Json.encodeToString(cart)))
    }

    @Test
    fun updateQuantityAdjustsSingleLineAndRemovesAtZero() {
        val extraOnion = withoutOnion.copy(note = "nhiều hành")
        val initial = listOf(withoutOnion, extraOnion)
        val incremented = initial.updateQuantity(0, 1)
        assertEquals(listOf(2, 1), incremented.map { it.quantity })

        val removed = incremented.updateQuantity(1, -1)
        assertEquals(listOf("không hành"), removed.map { it.note })
        assertEquals(listOf(2), removed.map { it.quantity })
    }
}
