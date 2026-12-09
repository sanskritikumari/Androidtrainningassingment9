package com.example.taskrunner

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * REAL-time tests (threads really sleep): they prove the performance claims of each mode.
 * Tolerances are generous because CI machines are shared.
 */
class TaskEngineTimingTest {

    private val engine = TaskEngine()

    @Test fun sync_takesTheSum_andRunsInTheGivenOrder_onTheCallingThread() {
        val r = engine.runSyncOnCurrentThread()
        assertTrue("total ${r.totalMs}", r.totalMs in 3550..4800)
        assertEquals(listOf("T1", "T2", "T3", "T4"), r.records.map { it.id })
        assertTrue(r.records.zipWithNext().all { (a, b) -> b.startMs >= a.endMs - 5 })   // never overlap
        assertEquals(setOf(Thread.currentThread().name), r.records.map { it.thread }.toSet())
    }

    @Test fun syncBackground_isStillSequential_butOffTheCallingThread() = runBlocking {
        val caller = Thread.currentThread().name
        val r = engine.runSyncBackground()
        assertTrue(r.totalMs >= 3550)
        assertEquals(1, r.records.map { it.thread }.distinct().size)
        assertTrue(r.records.none { it.thread == caller })
    }

    @Test fun asyncThreads_totalIsTheLongestTask_onFourThreads() = runBlocking {
        val r = engine.runAsyncThreads()
        assertTrue("total ${r.totalMs}", r.totalMs in 1150..2400)
        assertEquals(4, r.records.map { it.thread }.distinct().size)
        assertTrue("speedup ${r.speedup}", r.speedup > 1.5)
    }

    @Test fun asyncCoroutines_concurrentOnOneThread() = runBlocking {
        val r = engine.runAsyncCoroutines()
        assertTrue("total ${r.totalMs}", r.totalMs in 1150..2400)
        assertEquals(1, r.records.map { it.thread }.distinct().size)
        assertTrue(r.records.all { it.startMs < 150 })        // all started together
    }

    @Test fun dependencies_waitForTheirInputs_andTakeTheCriticalPath() = runBlocking {
        val r = engine.runDependencies()
        val at = r.records.associateBy { it.id }
        assertTrue(at.getValue("T5").startMs >= at.getValue("T1").endMs - 5)
        assertTrue(at.getValue("T6").startMs >= at.getValue("T2").endMs - 5)
        assertTrue(at.getValue("T7").startMs >= listOf("T3", "T5", "T6", "T4").maxOf { at.getValue(it).endMs } - 5)
        assertTrue("total ${r.totalMs}", r.totalMs in 1850..3000)
    }

    @Test fun timeout_stopsAt900ms() = runBlocking {
        val r = engine.runTimeout()
        assertTrue("total ${r.totalMs}", r.totalMs in 880..1500)
    }
}
