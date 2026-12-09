package com.example.taskrunner

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Deterministic tests: constants, RunResult maths, and the coroutine modes run in VIRTUAL time
 * (runTest skips delay()), so outcomes are checked exactly and instantly.
 */
class TaskEngineRulesTest {

    private val engine = TaskEngine()

    @Test fun catalogue_constants() {
        assertEquals(listOf("T1", "T2", "T3", "T4"), TaskEngine.TASKS.map { it.id })
        assertEquals(3600L, TaskEngine.SUM_MS)
        assertEquals(1200L, TaskEngine.MAX_MS)
        assertEquals(1900L, TaskEngine.CRITICAL_PATH_MS)          // T1 1200 + T5 500 + T7 200
        assertEquals(8, RunMode.entries.size)
        assertTrue(RunMode.entries.all { it.title.isNotBlank() && it.explanation.isNotBlank() })
    }

    @Test fun speedup_isSumDividedByTotal_andZeroSafe() {
        assertEquals(3.0, RunResult(RunMode.ASYNC_THREADS, 1200, 3600, emptyList()).speedup, 1e-9)
        assertEquals(1.0, RunResult(RunMode.SYNC_MAIN, 3600, 3600, emptyList()).speedup, 1e-9)
        assertEquals(0.0, RunResult(RunMode.RACE, 0, 0, emptyList()).speedup, 1e-9)
    }

    @Test fun coroutines_allFourTasksFinish() = runTest {
        val r = engine.runAsyncCoroutines()
        assertEquals(setOf("T1", "T2", "T3", "T4"), r.records.map { it.id }.toSet())
        assertTrue(r.records.all { it.status == TaskStatus.DONE })
        assertEquals("threads used: 1", r.note)
    }

    @Test fun timeout900ms_finishesTheTwoShortTasks_andCancelsTheRest() = runTest {
        val r = engine.runTimeout()
        val status = r.records.associate { it.id to it.status }
        assertEquals(TaskStatus.DONE, status["T2"])          // 800 ms
        assertEquals(TaskStatus.DONE, status["T4"])          // 600 ms
        assertEquals(TaskStatus.CANCELLED, status["T1"])     // 1200 ms
        assertEquals(TaskStatus.CANCELLED, status["T3"])     // 1000 ms
        assertEquals("timed out after 900 ms: 2 of 4 tasks finished", r.note)
    }

    @Test fun failure_cancelsEverySiblingStillRunning_andReportsTheError() = runTest {
        val r = engine.runFailure()
        val status = r.records.associate { it.id to it.status }
        assertEquals(TaskStatus.FAILED, status["T3"])
        assertEquals(listOf(TaskStatus.CANCELLED, TaskStatus.CANCELLED, TaskStatus.CANCELLED),
            listOf("T1", "T2", "T4").map { status[it] })    // all longer than 500 ms
        assertEquals("caught: Query database failed; siblings cancelled: 3", r.note)
    }

    @Test fun dependencies_runAllSevenTasks_andBuildRunsLast() = runTest {
        val r = engine.runDependencies()
        assertEquals(7, r.records.size)
        assertTrue(r.records.all { it.status == TaskStatus.DONE })
        assertEquals(3600L + 500 + 300 + 200, r.sumOfDurationsMs)
        assertEquals("critical path T1→T5→T7 = 1900 ms", r.note)
    }

    @Test fun race_lockedCounterIsExact_unlockedNeverExceedsExpected() = runTest {
        engine.runRace()
        val o = engine.lastRace!!
        assertEquals(TaskEngine.RACE_WORKERS * TaskEngine.RACE_INCREMENTS, o.expected)
        assertEquals(o.expected, o.synchronized)
        assertTrue(o.unsynchronized in 1..o.expected)
    }
}
