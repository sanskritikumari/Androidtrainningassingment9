package com.example.threadinglab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/** The CPU-heavy business logic: prime testing and counting, with progress and cancellation. */
class PrimesTest {

    @Test fun isPrime_edgeCases() {
        listOf(-7, 0, 1, 4, 9, 15, 49, 121, 7917, 1_000_000).forEach { assertFalse("$it", Primes.isPrime(it)) }
        listOf(2, 3, 5, 7, 11, 13, 97, 7919, 104_729, 999_983).forEach { assertTrue("$it", Primes.isPrime(it)) }
    }

    @Test fun isPrime_largestInt_doesNotOverflowTheLoop() {
        assertTrue(Primes.isPrime(Int.MAX_VALUE))          // 2^31 - 1 is a (Mersenne) prime
        assertFalse(Primes.isPrime(Int.MAX_VALUE - 1))
    }

    @Test fun count_matchesKnownPrimeCountingValues() {
        assertEquals(4, Primes.count(0, 10))
        assertEquals(25, Primes.count(0, 100))
        assertEquals(168, Primes.count(0, 1_000))
        assertEquals(1_229, Primes.count(0, 10_000))
        assertEquals(78_498, Primes.count(0, 1_000_000))
    }

    @Test fun count_rangesAreHalfOpen_andAdditive() {
        assertEquals(0, Primes.count(10, 10))
        assertEquals(1, Primes.count(7, 8))                  // includes 7
        assertEquals(0, Primes.count(8, 11))                 // excludes 11
        assertEquals(Primes.count(0, 50_000), Primes.count(0, 20_000) + Primes.count(20_000, 50_000))
    }

    @Test fun progress_isMonotonic_andEndsAt100() {
        val seen = mutableListOf<Int>()
        Primes.count(0, 100_000, onProgress = { seen += it })
        assertEquals(100, seen.last())
        assertTrue(seen.zipWithNext().all { (a, b) -> b >= a })
        assertTrue(seen.size in 99..102)                    // ≈ every 1 %
    }

    @Test fun cancellation_stopsEarly_andReturnsMinusOne() {
        val checks = AtomicInteger()
        val result = Primes.count(0, 50_000_000, isCancelled = { checks.incrementAndGet() > 3 })
        assertEquals(-1, result)
        assertEquals(4, checks.get())                        // stopped at the 4th check, not at the end
    }

    @Test fun tinyRange_stillReports() {
        val seen = mutableListOf<Int>()
        assertEquals(1, Primes.count(2, 3, onProgress = { seen += it }))
        assertEquals(100, seen.last())
    }
}
