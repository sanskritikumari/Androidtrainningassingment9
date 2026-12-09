package com.example.jetpackshop

import androidx.lifecycle.ViewModel
import com.example.jetpackshop.data.Order
import com.example.jetpackshop.data.ShopState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * SHARED STATE between all screens (one instance for the Activity).
 * Every screen READS `state` and WRITES only through these functions (unidirectional data flow),
 * so a change made on one screen (rating, name, cart) instantly shows on every other screen.
 * It survives configuration changes such as rotation.
 */
class ShopViewModel : ViewModel() {

    private val _state = MutableStateFlow(ShopState())
    val state: StateFlow<ShopState> = _state.asStateFlow()

    private var nextOrderId = 1001

    fun setUserName(name: String) = _state.update { it.copy(userName = name) }

    fun addToCart(itemId: Int) = _state.update { s ->
        s.copy(cart = s.cart + (itemId to (s.cart[itemId] ?: 0) + 1))
    }

    fun removeFromCart(itemId: Int) = _state.update { s ->
        val qty = (s.cart[itemId] ?: 0) - 1
        s.copy(cart = if (qty <= 0) s.cart - itemId else s.cart + (itemId to qty))
    }

    fun setRating(itemId: Int, rating: Int) = _state.update { s ->
        s.copy(items = s.items.map { if (it.id == itemId) it.copy(rating = rating.coerceIn(0, 5)) else it })
    }

    fun renameItem(itemId: Int, newName: String) = _state.update { s ->
        s.copy(items = s.items.map { if (it.id == itemId) it.copy(name = newName.trim()) else it })
    }

    /** Turns the cart into an order, empties the cart, and returns the new order id. */
    fun placeOrder(): Int {
        val id = nextOrderId++
        _state.update { s -> s.copy(lastOrder = Order(id, s.cartLines), cart = emptyMap()) }
        return id
    }
}
