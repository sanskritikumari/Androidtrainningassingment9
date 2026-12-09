package com.example.lifecycledemo

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.lifecycledemo.LifecycleLog.Layer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.LooperMode
import java.io.File
import java.time.Duration

/** The trace recorder used by every lifecycle callback in assignment 3. */
@RunWith(AndroidJUnit4::class)
@LooperMode(LooperMode.Mode.PAUSED)
class LifecycleLogTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val traceFile get() = File(context.filesDir, "lifecycle_trace.txt")
    private var refreshes = 0
    private val listener: () -> Unit = { refreshes++ }

    @Before fun setUp() {
        // Robolectric clears the main looper between tests; a refresh posted by an earlier test may
        // never have run, so reset the "already posted" flag of the singleton.
        LifecycleLog::class.java.getDeclaredField("refreshPosted").apply { isAccessible = true }.setBoolean(LifecycleLog, false)
        LifecycleLog.clearScreen()
        LifecycleLog.init(context)
        LifecycleLog.addListener(listener)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))   // flush the clearScreen refresh
        refreshes = 0
    }

    @After fun tearDown() { LifecycleLog.removeListener(listener) }

    /** Unique source per test, because the "log once" keys are global. */
    private fun src(name: String) = "${javaClass.simpleName}.$name.${System.nanoTime()}"

    @Test fun log_recordsEntriesInExecutionOrder_withIncreasingSeq() {
        LifecycleLog.log(Layer.ACTIVITY, "Main", "onCreate")
        LifecycleLog.log(Layer.ACTIVITY, "Main", "onStart")
        LifecycleLog.log(Layer.ACTIVITY, "Main", "onResume", "visible")
        val e = LifecycleLog.entries
        assertEquals(listOf("onCreate", "onStart", "onResume"), e.map { it.event })
        assertEquals(listOf(1, 2, 3), e.map { it.seq })
        assertEquals("visible", e.last().detail)
        assertTrue(e.zipWithNext().all { (a, b) -> a.time <= b.time })
    }

    @Test fun line_usesTheSharedAndroidIosFormat() {
        LifecycleLog.log(Layer.FRAGMENT, "LifecycleFragment", "onViewCreated", "views ready")
        val line = LifecycleLog.entries.single().line()
        assertTrue(line, Regex("""\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d\.\d{3}Z\|FRAGMENT\|LifecycleFragment\|onViewCreated\|views ready""").matches(line))
    }

    @Test fun job_and_mark_useTheirOwnLayers() {
        LifecycleLog.job("Application", "One-time app setup", "init prefs")
        LifecycleLog.mark("rotate device")
        assertEquals(listOf(Layer.JOB, Layer.STEP), LifecycleLog.entries.map { it.layer })
        assertEquals("Test", LifecycleLog.entries.last().source)
    }

    @Test fun logOnce_dropsRepeats_untilTheCycleIsReset() {
        val view = src("view")
        repeat(5) { LifecycleLog.logOnce(Layer.VIEW, view, "onMeasure") }
        LifecycleLog.logOnce(Layer.VIEW, view, "onDraw")
        assertEquals(listOf("onMeasure", "onDraw"), LifecycleLog.entries.map { it.event })
        LifecycleLog.resetCycle(view)                                  // e.g. onAttachedToWindow again
        LifecycleLog.logOnce(Layer.VIEW, view, "onMeasure")
        assertEquals(3, LifecycleLog.entries.size)
    }

    @Test fun resetCycle_onlyAffectsThatSource() {
        val a = src("a"); val b = src("b")
        LifecycleLog.logOnce(Layer.VIEW, a, "onLayout"); LifecycleLog.logOnce(Layer.VIEW, b, "onLayout")
        LifecycleLog.resetCycle(a)
        LifecycleLog.logOnce(Layer.VIEW, a, "onLayout"); LifecycleLog.logOnce(Layer.VIEW, b, "onLayout")
        assertEquals(listOf(a, b, a), LifecycleLog.entries.map { it.source })
    }

    @Test fun everyEntry_isAppendedToTheTraceFile() {
        LifecycleLog.log(Layer.APP, "Application", "onCreate")
        LifecycleLog.log(Layer.APP, "ProcessLifecycleOwner", "ON_STOP", "app in background")
        val lines = traceFile.readLines()
        assertEquals(LifecycleLog.entries.map { it.line() }, lines)
    }

    @Test fun init_writesEntriesLoggedBeforeIt() {
        LifecycleLog.clearScreen()
        LifecycleLog.log(Layer.APP, "Application", "<init> (constructor)")     // before Application.onCreate
        LifecycleLog.init(context)
        assertTrue(traceFile.readText().contains("|APP|Application|<init> (constructor)|"))
    }

    @Test fun screenRefresh_isCoalescedAndDelayed250ms() {
        repeat(20) { LifecycleLog.log(Layer.VIEW, "V", "onDraw$it") }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
        assertEquals("not before 250 ms", 0, refreshes)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        assertEquals("20 logs → one refresh", 1, refreshes)
    }

    @Test fun clearScreen_emptiesTheList_butKeepsTheFile() {
        LifecycleLog.log(Layer.APP, "A", "x")
        LifecycleLog.clearScreen()
        assertEquals(0, LifecycleLog.entries.size)
        assertTrue(traceFile.readText().contains("|APP|A|x|"))
        assertEquals("", LifecycleLog.dump())
    }

    @Test fun dump_joinsLinesWithNewlines() {
        LifecycleLog.log(Layer.APP, "A", "1"); LifecycleLog.log(Layer.APP, "A", "2")
        assertEquals(2, LifecycleLog.dump().lines().size)
    }

    @Test fun concurrentLogging_losesNothing() {
        val threads = (1..8).map { t -> Thread { repeat(250) { LifecycleLog.log(Layer.JOB, "T$t", "e$it") } } }
        threads.forEach(Thread::start); threads.forEach(Thread::join)
        val e = LifecycleLog.entries
        assertEquals(2000, e.size)
        assertEquals((1..2000).toList(), e.map { it.seq })           // @Synchronized keeps seq unique
    }
}
