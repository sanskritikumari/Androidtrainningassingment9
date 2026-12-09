package com.example.jetpackshop.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** Derived values of the immutable ShopState, and the price formatting rule. */
class ShopStateTest {

    private val original = Locale.getDefault()
    @After fun restoreLocale() = Locale.setDefault(original)

    @Test fun catalogue_isConsistent() {
        val s = ShopState()
        assertEquals(listOf("fruits", "vegetables", "bakery"), s.categories.map { it.id })
        assertEquals(9, s.items.size)
        assertEquals(s.items.size, s.items.map { it.id }.distinct().size)                 // unique ids
        assertTrue(s.items.all { item -> s.categories.any { it.id == item.categoryId } })   // no orphan items
        assertTrue(s.items.all { it.price > 0 && it.rating == 0 })
        s.categories.forEach { assertEquals(3, s.itemsIn(it.id).size) }
    }

    @Test fun cartLines_areSortedById_andTotalsAreComputed() {
        val s = ShopState(cart = mapOf(8 to 1, 1 to 3))
        assertEquals(listOf(1, 8), s.cartLines.map { it.item.id })
        assertEquals(1.50, s.cartLines.first().total, 1e-9)               // 3 × 0.50
        assertEquals(4, s.cartCount)
        assertEquals(4.50, s.cartTotal, 1e-9)
    }

    @Test fun emptyCart() {
        val s = ShopState()
        assertEquals(0, s.cartCount); assertEquals(0.0, s.cartTotal, 0.0); assertTrue(s.cartLines.isEmpty())
    }

    @Test fun order_total_isTheSumOfItsLines() {
        val s = ShopState(cart = mapOf(2 to 4, 9 to 1))                    // 4 × 0.25 + 1.10
        assertEquals(2.10, Order(1001, s.cartLines).total, 1e-9)
    }

    @Test(expected = NoSuchElementException::class)
    fun unknownItemId_throws() { ShopState().item(99) }

    @Test(expected = NoSuchElementException::class)
    fun unknownCategory_throws() { ShopState().category("toys") }

    @Test fun money_convertsToRupees_withTwoDecimals() {
        Locale.setDefault(Locale.US)
        assertEquals("₹40.00", 0.50.money())
        assertEquals("₹0.00", 0.0.money())
        assertEquals("₹176.00", 2.20.money())
        assertEquals("₹0.80", 0.01.money())
    }

    /**
     * FINDING: money() uses the device locale for the decimal separator, so the same price reads
     * "₹40,00" on a German phone. This test documents the current behaviour.
     */
    @Test fun money_dependsOnTheDeviceLocale() {
        Locale.setDefault(Locale.GERMANY)
        assertEquals("₹40,00", 0.50.money())
    }
}
