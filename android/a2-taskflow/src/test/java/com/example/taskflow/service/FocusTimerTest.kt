package com.example.taskflow.service

import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class FocusTimerTest {

    @Test fun startsIdle_andPublishesEveryUpdate() = runTest {
        val timer = FocusTimer()
        timer.state.test {
            assertEquals(FocusState.Idle, awaitItem())
            timer.update(FocusState.Running(7, "Write", remainingSeconds = 60, totalSeconds = 60))
            assertEquals(60, (awaitItem() as FocusState.Running).remainingSeconds)
            timer.update(FocusState.Finished(7, "Write"))
            assertEquals(FocusState.Finished(7, "Write"), awaitItem())
            timer.update(FocusState.Idle)
            assertEquals(FocusState.Idle, awaitItem())
        }
    }

    @Test fun progress_goesFrom0to1() {
        fun progress(rem: Int) = FocusState.Running(1, "t", rem, 1500).progress
        assertEquals(0f, progress(1500), 1e-6f)
        assertEquals(0.5f, progress(750), 1e-6f)
        assertEquals(0.75f, progress(375), 1e-6f)
        assertEquals(1f, progress(0), 1e-6f)
    }

    @Test fun sameStateTwice_isNotEmittedAgain() = runTest {
        val timer = FocusTimer()
        val running = FocusState.Running(1, "t", 10, 10)
        timer.state.test {
            awaitItem()
            timer.update(running); awaitItem()
            timer.update(running.copy())                  // StateFlow de-duplicates equal values
            expectNoEvents()
        }
    }
}
