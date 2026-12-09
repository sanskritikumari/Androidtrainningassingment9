package com.example.jetpackshop

import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The shared state every Compose screen reads. No dispatcher needed: updates are synchronous. */
class ShopViewModelTest {

    private val vm = ShopViewModel()
    private val s get() = vm.state.value

    @Test fun addToCart_countsQuantities() {
        vm.addToCart(1); vm.addToCart(1); vm.addToCart(3)
        assertEquals(mapOf(1 to 2, 3 to 1), s.cart)
        assertEquals(3, s.cartCount)
    }

    @Test fun removeFromCart_decrements_andDropsTheLineAtZero() {
        vm.addToCart(1); vm.addToCart(1)
        vm.removeFromCart(1); assertEquals(1, s.cart[1])
        vm.removeFromCart(1); assertTrue(1 !in s.cart)
        vm.removeFromCart(1); assertTrue("never negative", s.cart.isEmpty())
    }

    @Test fun setRating_isClampedTo0to5_andTouchesOnlyThatItem() {
        vm.setRating(3, 4)
        assertEquals(4, s.item(3).rating)
        assertTrue(s.items.filter { it.id != 3 }.all { it.rating == 0 })
        vm.setRating(3, 10); assertEquals(5, s.item(3).rating)
        vm.setRating(3, -1); assertEquals(0, s.item(3).rating)
    }

    @Test fun renameItem_trims_andShowsEverywhere() {
        vm.addToCart(7)
        vm.renameItem(7, "  Butter croissant  ")
        assertEquals("Butter croissant", s.item(7).name)
        assertEquals("Butter croissant", s.itemsIn("bakery").first { it.id == 7 }.name)
        assertEquals("Butter croissant", s.cartLines.single().item.name)
    }

    @Test fun setUserName_isShared() {
        vm.setUserName("Priya")
        assertEquals("Priya", s.userName)
    }

    @Test fun placeOrder_freezesTheLines_clearsTheCart_andNumbersOrders() {
        vm.addToCart(1); vm.addToCart(2)
        val first = vm.placeOrder()
        assertEquals(1001, first)
        assertEquals(listOf(1, 2), s.lastOrder!!.lines.map { it.item.id })
        assertTrue(s.cart.isEmpty())
        vm.renameItem(1, "Green apple")                       // later edits do not rewrite history
        assertEquals("Apple", s.lastOrder!!.lines.first().item.name)
        vm.addToCart(9)
        assertEquals(1002, vm.placeOrder())
    }

    /** FINDING: the ViewModel accepts an order for an empty cart (the UI hides the button instead). */
    @Test fun placeOrder_onEmptyCart_currentlyCreatesAnEmptyOrder() {
        vm.placeOrder()
        assertEquals(0, s.lastOrder!!.lines.size)
        assertEquals(0.0, s.lastOrder!!.total, 0.0)
    }

    @Test fun everyChange_emitsANewImmutableSnapshot() = runTest {
        vm.state.test {
            val a = awaitItem(); assertNull(a.lastOrder)
            vm.addToCart(4)
            val b = awaitItem()
            assertNotSame(a, b); assertEquals(emptyMap<Int, Int>(), a.cart)    // old snapshot untouched
            vm.setRating(4, 4); assertEquals(4, awaitItem().item(4).rating)
            vm.removeFromCart(5)                                               // no-op: same value, no emission
            expectNoEvents()
        }
    }
}
