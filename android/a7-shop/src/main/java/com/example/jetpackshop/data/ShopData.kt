package com.example.jetpackshop.data

/** Immutable models: Compose re-renders when a NEW instance arrives (never mutate in place). */
data class Category(val id: String, val name: String, val emoji: String)

data class Item(
    val id: Int,
    val categoryId: String,
    val name: String,
    val price: Double,
    val description: String,
    val rating: Int = 0
)

data class CartLine(val item: Item, val quantity: Int) {
    val total get() = item.price * quantity
}

data class Order(val id: Int, val lines: List<CartLine>) {
    val total get() = lines.sumOf { it.total }
}

/** The whole app state in one immutable object, exposed by ShopViewModel as a StateFlow. */
data class ShopState(
    val userName: String = "Android",
    val categories: List<Category> = Catalog.categories,
    val items: List<Item> = Catalog.items,
    val cart: Map<Int, Int> = emptyMap(),           // itemId → quantity
    val lastOrder: Order? = null
) {
    fun item(id: Int) = items.first { it.id == id }
    fun itemsIn(categoryId: String) = items.filter { it.categoryId == categoryId }
    fun category(id: String) = categories.first { it.id == id }
    val cartLines get() = cart.map { (id, qty) -> CartLine(item(id), qty) }.sortedBy { it.item.id }
    val cartCount get() = cart.values.sum()
    val cartTotal get() = cartLines.sumOf { it.total }
}

/** Sample data (an in-memory "repository"). */
object Catalog {
    val categories = listOf(
        Category("fruits", "Fruits", "🍎"),
        Category("vegetables", "Vegetables", "🥕"),
        Category("bakery", "Bakery", "🥐")
    )
    val items = listOf(
        Item(1, "fruits", "Apple", 0.50, "Crisp and sweet, picked this week."),
        Item(2, "fruits", "Banana", 0.25, "Ripe, great for smoothies."),
        Item(3, "fruits", "Mango", 1.20, "Alphonso, juicy and fragrant."),
        Item(4, "vegetables", "Carrot", 0.30, "Crunchy orange carrots."),
        Item(5, "vegetables", "Tomato", 0.40, "Vine-ripened tomatoes."),
        Item(6, "vegetables", "Spinach", 1.00, "Fresh leaves, washed."),
        Item(7, "bakery", "Croissant", 1.50, "Buttery and flaky."),
        Item(8, "bakery", "Sourdough", 3.00, "Slow-fermented loaf."),
        Item(9, "bakery", "Muffin", 1.10, "Blueberry muffin.")
    )
}

fun Double.money(): String = "₹" + "%.2f".format(this * 80)   // prices shown in rupees
