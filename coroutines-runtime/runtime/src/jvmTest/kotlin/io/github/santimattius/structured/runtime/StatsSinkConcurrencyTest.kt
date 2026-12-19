package io.github.santimattius.structured.runtime

import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalStructuredCoroutines::class)
class StatsSinkConcurrencyTest {

    private val threads = 8
    private val perThread = 10_000

    @Test
    fun countersAreExactAndPeakIsBoundedByOpenPairs() {
        val sink = StatsSink()
        val pool = Executors.newFixedThreadPool(threads)
        val start = CountDownLatch(1)
        val done = CountDownLatch(threads)
        val failures = ConcurrentLinkedQueue<Throwable>()
        repeat(threads) { t ->
            pool.execute {
                try {
                    val info = ThreadInfo(t.toLong(), "w$t")
                    start.await()
                    repeat(perThread) { i ->
                        sink.emit(TraceEvent.Queued("io", i.toLong(), null))
                        // Each thread has at most one open Started/Finished pair at a time.
                        sink.emit(TraceEvent.Started("io", i.toLong(), 1_500L, null, info))
                        sink.emit(TraceEvent.Finished("io", i.toLong(), 2_500L, TraceOutcome.Completed, null, info))
                    }
                } catch (e: Throwable) {
                    failures += e
                } finally {
                    done.countDown()
                }
            }
        }
        start.countDown()
        assertTrue(done.await(60, TimeUnit.SECONDS))
        pool.shutdownNow()
        assertTrue(failures.isEmpty(), "emit threw: $failures")

        val m = sink.metrics("io")!!
        val total = (threads * perThread).toLong()
        assertEquals(total, m.queued)
        assertEquals(total, m.started)
        assertEquals(total, m.finished)
        assertEquals(total, m.queueDelay.count)
        assertEquals(total, m.runTime.count)
        assertEquals(0, m.running)
        assertEquals(0L, m.pending)
        assertEquals(threads, m.threadsObserved)
        assertTrue(m.peakRunning in 1..threads, "peakRunning=${m.peakRunning}")
    }

    @OptIn(kotlin.time.ExperimentalTime::class)
    @Test
    fun pendingMarksNeitherLeakNorGetLostUnderContention() {
        val clock = kotlin.time.TestTimeSource()
        val sink = StatsSink(TraceLevel.Coroutine, clock)
        val perThreadIds = 2_000
        val pool = Executors.newFixedThreadPool(threads)
        val start = CountDownLatch(1)
        val done = CountDownLatch(threads)
        val failures = ConcurrentLinkedQueue<Throwable>()
        repeat(threads) { t ->
            pool.execute {
                try {
                    start.await()
                    val base = 1L + t.toLong() * perThreadIds
                    // Keep a few marks open at a time so the CAS table is contended while it grows and shrinks.
                    val ids = (base until base + perThreadIds).toList()
                    ids.chunked(16).forEach { chunk ->
                        chunk.forEach { sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = it)) }
                        chunk.forEach { sink.emit(TraceEvent.Started("io", 0, 0, null, null, dispatchId = it)) }
                    }
                } catch (e: Throwable) {
                    failures += e
                } finally {
                    done.countDown()
                }
            }
        }
        start.countDown()
        assertTrue(done.await(60, TimeUnit.SECONDS))
        pool.shutdownNow()
        assertTrue(failures.isEmpty(), "emit threw: $failures")

        clock += kotlin.time.Duration.parse("1s")
        val drained = sink.metrics("io")!!
        assertEquals(0L, drained.pending)
        assertEquals(kotlin.time.Duration.ZERO, drained.oldestPendingAge)

        sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = -1L))
        clock += kotlin.time.Duration.parse("250ms")
        assertEquals(kotlin.time.Duration.parse("250ms"), sink.metrics("io")!!.oldestPendingAge)
    }

    @OptIn(kotlin.time.ExperimentalTime::class)
    @Test
    fun collidingSlotsStayConsistentUnderContention() {
        val clock = kotlin.time.TestTimeSource()
        val sink = StatsSink(TraceLevel.Coroutine, clock)
        val pool = Executors.newFixedThreadPool(threads)
        val start = CountDownLatch(1)
        val done = CountDownLatch(threads)
        val failures = ConcurrentLinkedQueue<Throwable>()
        repeat(threads) { t ->
            pool.execute {
                try {
                    start.await()
                    // Every thread uses ids that map to the same 8 slots, so threads fight over each slot.
                    repeat(20_000) { i ->
                        val id = 1L + (i % 8) + 1024L * (t * 20_000L + i)
                        sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = id))
                        sink.emit(TraceEvent.Started("io", 0, 0, null, null, dispatchId = id))
                    }
                } catch (e: Throwable) {
                    failures += e
                } finally {
                    done.countDown()
                }
            }
        }
        start.countDown()
        assertTrue(done.await(60, TimeUnit.SECONDS))
        pool.shutdownNow()
        assertTrue(failures.isEmpty(), "emit threw: $failures")

        clock += kotlin.time.Duration.parse("1s")
        val m = sink.metrics("io")!!
        assertEquals((threads * 20_000).toLong(), m.queued)
        assertEquals(0L, m.pending)
        assertEquals(kotlin.time.Duration.ZERO, m.oldestPendingAge)
    }

    @OptIn(kotlin.time.ExperimentalTime::class)
    @Test
    fun lateStartsOfEvictedMarksNeverLeaveAStuckSlot() {
        val clock = kotlin.time.TestTimeSource()
        val sink = StatsSink(TraceLevel.Coroutine, clock)
        val slots = 4
        val pool = Executors.newFixedThreadPool(threads)
        val start = CountDownLatch(1)
        val done = CountDownLatch(threads)
        val failures = ConcurrentLinkedQueue<Throwable>()
        repeat(threads) { t ->
            pool.execute {
                try {
                    start.await()
                    val lagged = ArrayDeque<Long>()
                    repeat(5_000) { i ->
                        val id = (i % slots) + 1L + 1024L * (t * 5_000L + i + 1)
                        sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = id))
                        // Every 7th block dangles (never starts); the rest start late, often after eviction.
                        if (i % 7 != 0) lagged.addLast(id)
                        if (lagged.size > 64) {
                            sink.emit(TraceEvent.Started("io", 0, 0, null, null, dispatchId = lagged.removeFirst()))
                        }
                        // Untracked progress on the same label drives eviction of the dangling marks.
                        if (i % 5 == 0) repeat(300) {
                            sink.emit(TraceEvent.Queued("io", 0, null))
                            sink.emit(TraceEvent.Started("io", 0, 0, null, null))
                        }
                    }
                    lagged.forEach { sink.emit(TraceEvent.Started("io", 0, 0, null, null, dispatchId = it)) }
                } catch (e: Throwable) {
                    failures += e
                } finally {
                    done.countDown()
                }
            }
        }
        start.countDown()
        assertTrue(done.await(30, TimeUnit.SECONDS))
        pool.shutdownNow()
        assertTrue(failures.isEmpty(), "emit threw: $failures")

        // Evict whatever still dangles, then every slot must accept (and report) a fresh colliding id.
        repeat(1_100) {
            sink.emit(TraceEvent.Queued("io", 0, null))
            sink.emit(TraceEvent.Started("io", 0, 0, null, null))
        }
        clock += kotlin.time.Duration.parse("1s")
        assertEquals(kotlin.time.Duration.ZERO, sink.metrics("io")!!.oldestPendingAge)
        for (slot in 0 until slots) {
            val id = slot + 1L + 1024L * 100_000_000L
            sink.emit(TraceEvent.Queued("io", 0, null, dispatchId = id))
            clock += kotlin.time.Duration.parse("1s")
            assertEquals(kotlin.time.Duration.parse("1s"), sink.metrics("io")!!.oldestPendingAge, "slot $slot is stuck")
            sink.emit(TraceEvent.Started("io", 0, 0, null, null, dispatchId = id))
        }
    }
}
