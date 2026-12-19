@file:OptIn(ExperimentalStructuredCoroutines::class, ExperimentalCoroutinesApi::class)

package io.github.santimattius.structured.runtime

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.TestTimeSource

private fun queued(label: String = "io", at: Long = 0) = TraceEvent.Queued(label, at, null)

private fun started(label: String = "io", delay: Long = 0, thread: ThreadInfo? = null, at: Long = 0) =
    TraceEvent.Started(label, at, delay, null, thread)

private fun finished(
    label: String = "io",
    run: Long = 0,
    outcome: TraceOutcome = TraceOutcome.Completed,
    thread: ThreadInfo? = null,
) = TraceEvent.Finished(label, 0, run, outcome, null, thread)

class StatsSinkTest {

    @Test
    fun countsQueuedStartedFinishedAndFailed() {
        val sink = StatsSink()
        repeat(3) { sink.emit(queued()) }
        repeat(2) { sink.emit(started()) }
        sink.emit(finished())
        sink.emit(finished(outcome = TraceOutcome.Threw(IllegalStateException("x"))))
        val m = sink.metrics("io")!!
        assertEquals("io", m.label)
        assertEquals(3L, m.queued)
        assertEquals(2L, m.started)
        assertEquals(2L, m.finished)
        assertEquals(1L, m.failed)
        assertEquals(0, m.running)
        assertEquals(1L, m.pending)
    }

    @Test
    fun runningAndPeakRunning() {
        val sink = StatsSink()
        repeat(3) { sink.emit(started()) }
        assertEquals(3, sink.metrics("io")!!.running)
        sink.emit(finished())
        sink.emit(finished())
        val m = sink.metrics("io")!!
        assertEquals(1, m.running)
        assertEquals(3, m.peakRunning)
        sink.emit(started())
        assertEquals(3, sink.metrics("io")!!.peakRunning)
    }

    @Test
    fun runningNeverNegative() {
        val sink = StatsSink()
        sink.emit(finished())
        val m = sink.metrics("io")!!
        assertEquals(0, m.running)
        assertEquals(0, m.peakRunning)
    }

    @Test
    fun danglingQueuedLeavesPending() {
        val sink = StatsSink()
        repeat(4) { sink.emit(queued()) }
        sink.emit(started())
        sink.emit(finished())
        assertEquals(3L, sink.metrics("io")!!.pending)
    }

    @Test
    fun pendingNeverNegative() {
        val sink = StatsSink()
        sink.emit(started())
        assertEquals(0L, sink.metrics("io")!!.pending)
    }

    @Test
    fun queueDelayAndRunTimeHistogramsAndLongestRun() {
        val sink = StatsSink()
        sink.emit(started(delay = 2_000))
        sink.emit(started(delay = 3_000_000))
        sink.emit(finished(run = 10_000))
        sink.emit(finished(run = 7_000_000))
        val m = sink.metrics("io")!!
        assertEquals(2L, m.queueDelay.count)
        assertEquals(3_000_000.nanoseconds, m.queueDelay.max)
        assertEquals(2L, m.runTime.count)
        assertEquals(7_000_000.nanoseconds, m.longestRun)
        assertEquals(7_000_000.nanoseconds, m.runTime.max)
    }

    @Test
    fun distinctThreadIdsAreCounted() {
        val sink = StatsSink()
        sink.emit(started(thread = ThreadInfo(1, "a")))
        sink.emit(started(thread = ThreadInfo(1, "a")))
        sink.emit(started(thread = ThreadInfo(2, "b")))
        sink.emit(started(thread = null))
        sink.emit(finished(thread = ThreadInfo(3, "c")))
        assertEquals(2, sink.metrics("io")!!.threadsObserved)
    }

    @Test
    fun threadsObservedIsZeroWithoutThreadInfo() {
        val sink = StatsSink()
        sink.emit(started())
        assertEquals(0, sink.metrics("io")!!.threadsObserved)
    }

    @Test
    fun threadTrackingIsCapped() {
        val sink = StatsSink()
        repeat(5_000) { sink.emit(started(thread = ThreadInfo(it.toLong(), "t$it"))) }
        assertEquals(4096, sink.metrics("io")!!.threadsObserved)
        assertEquals(5_000L, sink.metrics("io")!!.started)
    }

    @Test
    fun labelsAreIsolatedAndSorted() {
        val sink = StatsSink()
        sink.emit(queued("io"))
        sink.emit(queued("default"))
        sink.emit(queued("default"))
        sink.emit(queued("main"))
        assertEquals(listOf("default", "io", "main"), sink.metrics().map { it.label })
        assertEquals(2L, sink.metrics("default")!!.queued)
        assertEquals(1L, sink.metrics("io")!!.queued)
    }

    @Test
    fun unknownLabelIsNull() {
        val sink = StatsSink()
        assertNull(sink.metrics("nope"))
        assertTrue(sink.metrics().isEmpty())
    }

    @Test
    fun levelGating() {
        val dispatch = StatsSink(maxLevel = TraceLevel.Dispatch)
        assertTrue(dispatch.isEnabled(TraceLevel.Dispatch))
        assertFalse(dispatch.isEnabled(TraceLevel.Coroutine))
        val default = StatsSink()
        assertTrue(default.isEnabled(TraceLevel.Coroutine))
        assertFalse(default.isEnabled(TraceLevel.Pool))
    }

    @Test
    fun resetClearsAllLabels() {
        val sink = StatsSink()
        sink.emit(queued())
        sink.emit(started())
        sink.reset()
        assertTrue(sink.metrics().isEmpty())
        sink.emit(queued())
        assertEquals(1L, sink.metrics("io")!!.queued)
        assertEquals(0L, sink.metrics("io")!!.started)
    }

    @Test
    fun snapshotDoesNotChangeAfterMoreEvents() {
        val sink = StatsSink()
        sink.emit(queued())
        val before = sink.metrics("io")!!
        sink.emit(queued())
        assertEquals(1L, before.queued)
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun tracingDispatcherFeedsStatsSink() = runTest {
        val clock = TestTimeSource()
        val sink = StatsSink()
        val test = StandardTestDispatcher(testScheduler)
        val d = TracingDispatcher(test, "work", sink, clock)
        val scope = kotlinx.coroutines.CoroutineScope(d)
        repeat(3) { scope.launch { clock += 1.milliseconds } }
        runCurrent()
        val m = sink.metrics("work")!!
        assertEquals(3L, m.queued)
        assertEquals(3L, m.started)
        assertEquals(3L, m.finished)
        assertEquals(0L, m.pending)
        assertEquals(1.milliseconds, m.longestRun)
    }

    private class ManualDispatcher : CoroutineDispatcher() {
        val queue = ArrayDeque<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            queue.addLast(block)
        }
        fun runNext() = queue.removeFirst().run()
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun starvationScenarioYieldsStarvationSuspected() {
        val clock = TestTimeSource()
        val sink = StatsSink()
        val manual = ManualDispatcher()
        val d = TracingDispatcher(manual, "cpu", sink, clock)
        // One long task, with many tasks queued behind it.
        d.dispatch(EmptyCoroutineContext, Runnable { clock += 500.milliseconds })
        repeat(10) { d.dispatch(EmptyCoroutineContext, Runnable {}) }
        manual.runNext() // the long one runs while 10 wait
        val mid = sink.metrics("cpu")!!
        assertEquals(10L, mid.pending)
        repeat(10) { manual.runNext() }
        val m = sink.metrics("cpu")!!
        val signals = m.signals()
        assertTrue(signals.any { it is PoolSignal.LongRunningSegment }, "$signals")
        assertEquals(0L, m.pending)
        // Pending is zero after drain, so starvation is not suspected any more...
        assertTrue(signals.none { it is PoolSignal.StarvationSuspected })
        // ...but it was while the backlog existed: evaluate on the mid-run snapshot with its delays.
        val sink2 = StatsSink()
        val d2 = TracingDispatcher(manual, "cpu", sink2, clock)
        d2.dispatch(EmptyCoroutineContext, Runnable { clock += 500.milliseconds })
        repeat(10) { d2.dispatch(EmptyCoroutineContext, Runnable {}) }
        manual.runNext()
        manual.runNext() // first waiter started after 500 ms of delay, 9 still pending
        val starving = sink2.metrics("cpu")!!.signals()
        val s = starving.filterIsInstance<PoolSignal.StarvationSuspected>().single()
        assertEquals("cpu", s.label)
        assertEquals(9L, s.pending)
        assertTrue(s.queueDelayP95 >= 50.milliseconds)
        manual.queue.clear()
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun fullyBlockedPoolYieldsStarvationFromOldestPendingAge() {
        val clock = TestTimeSource()
        val sink = StatsSink(TraceLevel.Coroutine, clock)
        val manual = ManualDispatcher()
        val d = TracingDispatcher(manual, "cpu", sink, clock)
        // Every worker is blocked: three blocks are queued and none ever starts.
        repeat(3) { d.dispatch(EmptyCoroutineContext, Runnable {}) }
        clock += 200.milliseconds
        val m = sink.metrics("cpu")!!
        assertEquals(3L, m.pending)
        assertEquals(0L, m.queueDelay.count)
        assertEquals(200.milliseconds, m.oldestPendingAge)
        val s = m.signals().filterIsInstance<PoolSignal.StarvationSuspected>().single()
        assertEquals("cpu", s.label)
        assertEquals(3L, s.pending)
        assertEquals(200.milliseconds, s.oldestPendingAge)
        manual.queue.clear()
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun oldestPendingAgeBelowThresholdDoesNotSuspectStarvation() {
        val clock = TestTimeSource()
        val sink = StatsSink(TraceLevel.Coroutine, clock)
        val manual = ManualDispatcher()
        val d = TracingDispatcher(manual, "cpu", sink, clock)
        d.dispatch(EmptyCoroutineContext, Runnable {})
        clock += 10.milliseconds
        val m = sink.metrics("cpu")!!
        assertEquals(10.milliseconds, m.oldestPendingAge)
        assertTrue(m.signals().none { it is PoolSignal.StarvationSuspected })
        manual.queue.clear()
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun oldestPendingAgeMovesToTheNextWaiterAndClearsWhenDrained() {
        val clock = TestTimeSource()
        val sink = StatsSink(TraceLevel.Coroutine, clock)
        val manual = ManualDispatcher()
        val d = TracingDispatcher(manual, "cpu", sink, clock)
        d.dispatch(EmptyCoroutineContext, Runnable {})
        clock += 100.milliseconds
        d.dispatch(EmptyCoroutineContext, Runnable {})
        clock += 50.milliseconds
        assertEquals(150.milliseconds, sink.metrics("cpu")!!.oldestPendingAge)
        manual.runNext()
        assertEquals(50.milliseconds, sink.metrics("cpu")!!.oldestPendingAge)
        manual.runNext()
        assertEquals(Duration.ZERO, sink.metrics("cpu")!!.oldestPendingAge)
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun oldestPendingAgeIgnoresEventsWithoutDispatchIdAndIsClearedByReset() {
        val clock = TestTimeSource()
        val sink = StatsSink(TraceLevel.Coroutine, clock)
        sink.emit(queued("io"))
        clock += 1_000.milliseconds
        val manual = sink.metrics("io")!!
        assertEquals(1L, manual.pending)
        assertEquals(Duration.ZERO, manual.oldestPendingAge)
        sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = 42L))
        clock += 300.milliseconds
        assertEquals(300.milliseconds, sink.metrics("io")!!.oldestPendingAge)
        sink.reset()
        sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = 43L))
        assertEquals(Duration.ZERO, sink.metrics("io")!!.oldestPendingAge)
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun oldestPendingAgeFiresAtExactlyTheThreshold() {
        val clock = TestTimeSource()
        val sink = StatsSink(TraceLevel.Coroutine, clock)
        val threshold = SignalThresholds().starvationQueueDelayP95
        sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = 1L))
        clock += threshold - 1.nanoseconds
        assertTrue(sink.metrics("io")!!.signals().none { it is PoolSignal.StarvationSuspected })
        clock += 1.nanoseconds
        val s = sink.metrics("io")!!.signals().filterIsInstance<PoolSignal.StarvationSuspected>().single()
        assertEquals(threshold, s.oldestPendingAge)
        assertEquals(Duration.ZERO, s.queueDelayP95)
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun oldAgeWithoutPendingDoesNotSuspectStarvation() {
        val clock = TestTimeSource()
        val sink = StatsSink(TraceLevel.Coroutine, clock)
        sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = 1L))
        sink.emit(started("io")) // untracked start: counters balance, the tracked mark stays
        clock += 1_000.milliseconds
        val m = sink.metrics("io")!!
        assertEquals(0L, m.pending)
        assertEquals(1_000.milliseconds, m.oldestPendingAge)
        assertTrue(m.signals().none { it is PoolSignal.StarvationSuspected })
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun finishedAlsoClearsThePendingMarkAndDuplicateQueuedKeepsTheFirst() {
        val clock = TestTimeSource()
        val sink = StatsSink(TraceLevel.Coroutine, clock)
        sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = 7L))
        clock += 40.milliseconds
        sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = 7L))
        clock += 10.milliseconds
        assertEquals(50.milliseconds, sink.metrics("io")!!.oldestPendingAge)
        sink.emit(TraceEvent.Finished("io", 0, 0, TraceOutcome.Completed, null, null, dispatchId = 7L))
        assertEquals(Duration.ZERO, sink.metrics("io")!!.oldestPendingAge)
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun collidingSlotIsUntrackedAndKeepsTheOldest() {
        val clock = TestTimeSource()
        val sink = StatsSink(TraceLevel.Coroutine, clock)
        sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = 1L))
        clock += 10.milliseconds
        for (id in 2L..5_000L) sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = id))
        clock += 90.milliseconds
        val m = sink.metrics("io")!!
        assertEquals(5_000L, m.pending)
        assertEquals(100.milliseconds, m.oldestPendingAge)
        // A colliding id (1 + 1024) is untracked: its Started must not clear the tracked mark of id 1.
        sink.emit(TraceEvent.Started("io", 0, 0, null, null, dispatchId = 1L + 1024L))
        assertEquals(100.milliseconds, sink.metrics("io")!!.oldestPendingAge)
        sink.emit(TraceEvent.Started("io", 0, 0, null, null, dispatchId = 1L))
        assertTrue(sink.metrics("io")!!.oldestPendingAge < 100.milliseconds)
    }

    @OptIn(ExperimentalTime::class)
    private fun danglingMarkAfterStarts(starts: Int): Pair<StatsSink, TestTimeSource> {
        val clock = TestTimeSource()
        val sink = StatsSink(TraceLevel.Coroutine, clock)
        sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = 1L)) // never starts
        repeat(starts) {
            sink.emit(queued("io"))
            sink.emit(started("io"))
        }
        clock += SignalThresholds().starvationQueueDelayP95 * 2
        return sink to clock
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun danglingMarkIsEvictedAfter1024StartsOfTheSameLabel() {
        val (sink, _) = danglingMarkAfterStarts(1024)
        val m = sink.metrics("io")!!
        assertEquals(1L, m.pending)
        assertEquals(Duration.ZERO, m.oldestPendingAge)
        assertTrue(m.signals().none { it is PoolSignal.StarvationSuspected })
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun danglingMarkStillCountsAfter1023Starts() {
        val (sink, _) = danglingMarkAfterStarts(1023)
        val m = sink.metrics("io")!!
        assertEquals(SignalThresholds().starvationQueueDelayP95 * 2, m.oldestPendingAge)
        assertTrue(m.signals().any { it is PoolSignal.StarvationSuspected })
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun progressOnAnotherLabelDoesNotEvict() {
        val clock = TestTimeSource()
        val sink = StatsSink(TraceLevel.Coroutine, clock)
        sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = 1L))
        repeat(2_000) { sink.emit(queued("cpu")); sink.emit(started("cpu")) }
        clock += 100.milliseconds
        assertEquals(100.milliseconds, sink.metrics("io")!!.oldestPendingAge)
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun fullyBlockedPoolKeepsFiringWhileNothingStarts() {
        val clock = TestTimeSource()
        val sink = StatsSink(TraceLevel.Coroutine, clock)
        for (id in 1L..50L) sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = id))
        clock += SignalThresholds().starvationQueueDelayP95
        val s = sink.metrics("io")!!.signals().filterIsInstance<PoolSignal.StarvationSuspected>().single()
        assertEquals(50L, s.pending)
        assertEquals(SignalThresholds().starvationQueueDelayP95, s.oldestPendingAge)
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun evictedDanglingMarkFreesItsSlotForCollidingIds() {
        val clock = TestTimeSource()
        val sink = StatsSink(TraceLevel.Coroutine, clock)
        sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = 1L)) // dangling, slot 1
        // 1024 tracked pairs on slot 2 only, so slot 1 is never touched by them.
        for (k in 0L until 1024L) {
            val id = 2L + 1024L * k
            sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = id))
            sink.emit(TraceEvent.Started("io", 0, 0, null, null, dispatchId = id))
        }
        clock += 3.seconds
        assertEquals(Duration.ZERO, sink.metrics("io")!!.oldestPendingAge) // evicted
        sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = 1L + 2048L)) // same slot 1
        clock += 5.seconds
        assertEquals(5.seconds, sink.metrics("io")!!.oldestPendingAge)
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun reservedTombstoneIdIsUntrackedButOtherNegativeIdsAreTracked() {
        val clock = TestTimeSource()
        val sink = StatsSink(TraceLevel.Coroutine, clock)
        sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = Long.MIN_VALUE))
        clock += 1.seconds
        assertEquals(1L, sink.metrics("io")!!.pending)
        assertEquals(Duration.ZERO, sink.metrics("io")!!.oldestPendingAge)
        sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = -1L))
        clock += 2.seconds
        assertEquals(2.seconds, sink.metrics("io")!!.oldestPendingAge)
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun lateStartOfAnEvictedMarkDoesNotWipeTheReclaimingBlockAndSlotStaysReclaimable() {
        val clock = TestTimeSource()
        val sink = StatsSink(TraceLevel.Coroutine, clock)
        sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = 1L)) // X, dangling on slot 1
        for (k in 0L until 1024L) {
            val id = 2L + 1024L * k
            sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = id))
            sink.emit(TraceEvent.Started("io", 0, 0, null, null, dispatchId = id))
        }
        sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = 1L + 2048L)) // Y reclaims slot 1
        clock += 2.seconds
        sink.emit(TraceEvent.Started("io", 0, 0, null, null, dispatchId = 1L)) // late start of X
        assertEquals(2.seconds, sink.metrics("io")!!.oldestPendingAge)
        // Evict Y too, then a third colliding id must still be able to take the slot.
        for (k in 0L until 1024L) {
            val id = 2L + 1024L * k
            sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = id))
            sink.emit(TraceEvent.Started("io", 0, 0, null, null, dispatchId = id))
        }
        assertEquals(Duration.ZERO, sink.metrics("io")!!.oldestPendingAge)
        sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = 1L + 4096L))
        clock += 5.seconds
        assertEquals(5.seconds, sink.metrics("io")!!.oldestPendingAge)
    }
}
