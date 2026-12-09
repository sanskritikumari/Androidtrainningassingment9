package com.example.threadinglab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadingEngineTest {

    private val engine = ThreadingEngine()

    @Test fun chunkRanges_coverTheWholeRange_withoutGapsOrOverlap() {
        val r = engine.chunkRanges()
        assertEquals(ThreadingEngine.CHUNKS, r.size)
        assertEquals(0, r.first().first)
        assertEquals(ThreadingEngine.LIMIT - 1, r.last().last)
        r.zipWithNext().forEach { (a, b) -> assertEquals(a.last + 1, b.first) }
        assertEquals(ThreadingEngine.LIMIT, r.sumOf { it.count() })
    }

    @Test fun constants_areTrue() {
        assertEquals(ThreadingEngine.PRIMES_BELOW_LIMIT, Primes.count(0, ThreadingEngine.LIMIT))
    }

    @Test fun serial_oneThread_inSubmissionOrder_correctTotal() {
        val r = engine.serial()
        assertEquals(setOf("serial-worker"), r.chunks.map { it.thread }.toSet())
        assertEquals(listOf(1, 2, 3, 4), r.chunks.sortedBy { it.id }.map { it.order })
        assertEquals(ThreadingEngine.PRIMES_BELOW_LIMIT, r.chunks.sumOf { it.result })
        assertTrue(r.chunks.sortedBy { it.order }.zipWithNext().all { (a, b) -> b.startMs >= a.endMs - 2 })
    }

    @Test fun parallel_sameAnswer_onSeveralThreadsWhenCoresAllow() {
        val r = engine.parallel()
        assertEquals(ThreadingEngine.PRIMES_BELOW_LIMIT, r.chunks.sumOf { it.result })
        // A fixed pool starts a NEW worker for each task until it has CORES threads
        assertEquals(minOf(ThreadingEngine.CORES, 4), r.chunks.map { it.thread }.distinct().size)
        assertTrue(r.chunks.all { it.thread.startsWith("pool-worker-") })
    }

    @Test fun priorityQueue_runsHighestPriorityFirst_FifoWithinAPriority() {
        val r = engine.priorityQueue()
        val ran = r.chunks.filter { it.id != "blocker" }.sortedBy { it.order }.map { it.id }
        assertEquals(listOf("e", "c", "b", "f", "a", "d"), ran)      // URGENT, HIGH, NORMAL×2, LOW×2
        assertEquals("blocker", r.chunks.minByOrNull { it.startMs }!!.id)
        assertTrue(r.note.endsWith("ran: e(URGENT) → c(HIGH) → b(NORMAL) → f(NORMAL) → a(LOW) → d(LOW)"))
    }
}
