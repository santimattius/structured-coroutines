package io.github.santimattius.structured.runtime

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.AtomicLongArray
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.jvm.JvmOverloads
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.TimeSource

private const val MAX_TRACKED_THREADS = 4096
internal const val PENDING_SLOTS = 1024
internal const val PENDING_EVICTION_STARTS = 1024L

/** Slot marker for "being removed"; the only reserved id besides 0 (see [isTrackable]). */
private const val PENDING_TOMBSTONE = Long.MIN_VALUE

private fun isTrackable(dispatchId: Long): Boolean = dispatchId != 0L && dispatchId != PENDING_TOMBSTONE

private fun slotOf(dispatchId: Long): Int = (dispatchId and (PENDING_SLOTS - 1).toLong()).toInt()

/**
 * Fixed per-label table of waiting blocks, indexed by `dispatchId mod 1024`. A slot holds the id
 * (0 = free), the queue time in nanoseconds since the sink origin (+1, so 0 means "not ready") and
 * the label's `started` counter when the block was queued.
 */
@OptIn(ExperimentalAtomicApi::class)
private class PendingTable {
    val ids = AtomicLongArray(PENDING_SLOTS)
    val queuedAtNanos = AtomicLongArray(PENDING_SLOTS)
    val startedAtQueue = AtomicLongArray(PENDING_SLOTS)
}

/**
 * A [TraceSink] that aggregates events into per-dispatcher [DispatcherMetrics]: counters, running
 * and peak concurrency, queue-delay and run-time histograms, failures and distinct threads.
 *
 * No locks and no extra dependencies. Per-label state lives in an immutable map held in an atomic
 * reference and grown by compare-and-set (labels are few); inside each state every value is an
 * atomic counter, a lock-free [LatencyHistogram], a compare-and-set maximum, or an immutable set
 * replaced by compare-and-set. [emit] is cheap, never blocks and ignores unknown event subtypes.
 * Counters are exact under concurrency; a [metrics] read is not a single atomic cut across fields.
 *
 * Thread tracking only grows for events that carry [ThreadInfo] and stops at 4096 distinct ids.
 *
 * To report [DispatcherMetrics.oldestPendingAge] the sink marks, with its own monotonic clock, the
 * moment it receives each [TraceEvent.Queued] that carries a `dispatchId`, and forgets the mark on
 * the matching [TraceEvent.Started] or [TraceEvent.Finished]. Hand-built events with `dispatchId == 0`
 * or `Long.MIN_VALUE` (reserved as the removal marker) are not tracked. Marks live in a fixed table of
 * 1024 slots per label, allocated on first use and indexed by `dispatchId mod 1024`, so each dispatch
 * costs a constant number of atomic operations (no copying); only a [metrics] snapshot scans the
 * table. A block whose slot is already taken is not tracked (a slot collision), so under heavy
 * queueing the age can underestimate the real one.
 *
 * A mark is also ignored once the same label has started 1024 blocks since it was queued (progress
 * eviction), and its slot is reclaimed by the next block that hashes to it, so a dangling
 * [TraceEvent.Queued] on a dispatcher that keeps starting work stops raising the signal, while a
 * fully blocked pool, where nothing starts, keeps raising it. A dangling mark on an otherwise idle
 * dispatcher is never evicted and keeps the age growing.
 *
 * Slot protocol: a block claims a slot by CAS from free (0) to its id, then publishes its start count
 * and finally its queue time; the snapshot ignores a slot whose queue time is 0. Every remover (the
 * block's own start/finish or a reclaim) first CASes the id to a tombstone; only that winner clears
 * the queue time and frees the slot, so a late remover can never wipe a block that re-claimed it,
 * and nothing can claim a slot mid-removal.
 *
 * Pending tracking needs the events of one `dispatchId` to reach this sink in order: its
 * [TraceEvent.Queued] fully emitted before its [TraceEvent.Started] or [TraceEvent.Finished].
 * [TracingDispatcher] and [CompositeSink] guarantee this by forwarding synchronously on the
 * emitting thread. A custom sink that forwards asynchronously or reorders one id's events can make
 * a snapshot report a wrong age for a moment, or leave that block untracked. A [TraceEvent.Started]
 * or [TraceEvent.Finished] that arrives before its [TraceEvent.Queued] leaves a dangling mark, which
 * progress eviction clears only once the label has started 1024 more blocks (on an idle dispatcher it
 * stays).
 *
 * Example:
 * ```
 * val stats = StatsSink()
 * val dispatchers = DefaultDispatcherProvider.traced(stats)
 * // ... run work ...
 * stats.metrics().forEach { println(it) }
 * stats.metrics("io")?.signals()?.forEach(::println)
 * ```
 *
 * Not automatically bounded in time: counters are cumulative until [reset]. Pair it with [PoolSampler]
 * to observe evolution, or read [metrics] and [signals].
 *
 * Requires opting in to [ExperimentalStructuredCoroutines].
 *
 * @param maxLevel highest [TraceLevel] this sink accepts. Use [TraceLevel.Coroutine] (the default)
 * to also count distinct threads.
 * @see RingBufferSink
 */
@OptIn(ExperimentalAtomicApi::class)
@ExperimentalStructuredCoroutines
public class StatsSink internal constructor(
    public val maxLevel: TraceLevel,
    private val timeSource: TimeSource,
) : TraceSink {

    @JvmOverloads
    public constructor(maxLevel: TraceLevel = TraceLevel.Coroutine) : this(maxLevel, TimeSource.Monotonic)

    private val origin = timeSource.markNow()

    /** Nanoseconds since this sink was created, plus one so that 0 can mean "no mark". */
    private fun nowNanos(): Long = origin.elapsedNow().inWholeNanoseconds + 1L

    private class State {
        val queued = AtomicLong(0L)
        val started = AtomicLong(0L)
        val finished = AtomicLong(0L)
        val failed = AtomicLong(0L)
        val inFlight = AtomicInt(0)
        val peakRunning = AtomicInt(0)
        val queueDelay = LatencyHistogram()
        val runTime = LatencyHistogram()
        val threads = AtomicReference<Set<Long>>(emptySet())
        private val table = AtomicReference<PendingTable?>(null)

        private fun tableOrCreate(): PendingTable {
            table.load()?.let { return it }
            table.compareAndSet(null, PendingTable())
            return table.load()!!
        }

        fun notePending(dispatchId: Long, nowNanos: Long) {
            val t = tableOrCreate()
            val slot = slotOf(dispatchId)
            // Claims only come from a free slot (0). An occupied slot, even a tombstoned one, leaves
            // this block untracked, unless its occupant was evicted by progress and can be reclaimed.
            if (!t.ids.compareAndSetAt(slot, 0L, dispatchId)) {
                if (!reclaimIfEvicted(t, slot) || !t.ids.compareAndSetAt(slot, 0L, dispatchId)) return
            }
            t.startedAtQueue.storeAt(slot, started.load())
            t.queuedAtNanos.storeAt(slot, nowNanos)
        }

        /**
         * Removes [occupant] from [slot]. Only the CAS winner (occupant -> TOMBSTONE) goes on to clear
         * the nanos and free the slot, so a stale remover can never wipe a block that re-claimed it.
         */
        private fun release(t: PendingTable, slot: Int, occupant: Long): Boolean {
            if (!t.ids.compareAndSetAt(slot, occupant, PENDING_TOMBSTONE)) return false
            t.queuedAtNanos.storeAt(slot, 0L)
            t.ids.storeAt(slot, 0L)
            return true
        }

        /** O(1). Frees [slot] when its published occupant has seen 1024 starts since it was queued. */
        private fun reclaimIfEvicted(t: PendingTable, slot: Int): Boolean {
            val occupant = t.ids.loadAt(slot)
            if (occupant == 0L) return true
            if (occupant == PENDING_TOMBSTONE) return false // someone is removing it right now
            // nanos != 0 means the occupant finished publishing, so its startedAtQueue is current;
            // nanos == 0 is a genuine in-flight publish (every remover frees the slot itself).
            if (t.queuedAtNanos.loadAt(slot) == 0L) return false
            if (started.load() - t.startedAtQueue.loadAt(slot) < PENDING_EVICTION_STARTS) return false
            return release(t, slot, occupant) || t.ids.loadAt(slot) == 0L
        }

        fun noteNoLongerPending(dispatchId: Long) {
            val t = table.load() ?: return
            release(t, slotOf(dispatchId), dispatchId)
        }

        /** Full scan, only run when a snapshot is taken. */
        fun oldestPendingAge(nowNanos: Long): Duration {
            val t = table.load() ?: return Duration.ZERO
            val startedNow = started.load()
            var oldest = 0L
            for (slot in 0 until PENDING_SLOTS) {
                val id = t.ids.loadAt(slot)
                if (id == 0L || id == PENDING_TOMBSTONE) continue
                val since = t.queuedAtNanos.loadAt(slot)
                if (since == 0L) continue
                if (startedNow - t.startedAtQueue.loadAt(slot) >= PENDING_EVICTION_STARTS) continue
                val age = nowNanos - since
                if (age > oldest) oldest = age
            }
            return oldest.nanoseconds
        }

        fun noteStarted() {
            val now = inFlight.addAndFetch(1)
            while (true) {
                val peak = peakRunning.load()
                if (now <= peak || peakRunning.compareAndSet(peak, now)) return
            }
        }

        fun noteFinished() {
            while (true) {
                val current = inFlight.load()
                if (current <= 0 || inFlight.compareAndSet(current, current - 1)) return
            }
        }

        fun noteThread(id: Long) {
            while (true) {
                val current = threads.load()
                if (id in current || current.size >= MAX_TRACKED_THREADS) return
                if (threads.compareAndSet(current, current + id)) return
            }
        }
    }

    private val states = AtomicReference<Map<String, State>>(emptyMap())

    override fun isEnabled(level: TraceLevel): Boolean = level <= maxLevel

    @Suppress("REDUNDANT_ELSE_IN_WHEN") // kept so future event subtypes are ignored, not fatal
    override fun emit(event: TraceEvent) {
        when (event) {
            is TraceEvent.Queued -> {
                val s = stateFor(event.dispatcher)
                s.queued.addAndFetch(1)
                if (isTrackable(event.dispatchId)) s.notePending(event.dispatchId, nowNanos())
            }
            is TraceEvent.Started -> {
                val s = stateFor(event.dispatcher)
                s.started.addAndFetch(1)
                if (isTrackable(event.dispatchId)) s.noteNoLongerPending(event.dispatchId)
                s.queueDelay.record(event.queueDelayNanos)
                s.noteStarted()
                event.thread?.let { s.noteThread(it.id) }
            }
            is TraceEvent.Finished -> {
                val s = stateFor(event.dispatcher)
                s.finished.addAndFetch(1)
                if (isTrackable(event.dispatchId)) s.noteNoLongerPending(event.dispatchId)
                s.runTime.record(event.runTimeNanos)
                s.noteFinished()
                if (event.outcome is TraceOutcome.Threw) s.failed.addAndFetch(1)
            }
            else -> Unit // Unknown subtypes from future releases are ignored.
        }
    }

    /**
     * Returns the metrics of every observed dispatcher label, sorted by label. Empty when nothing
     * was observed.
     */
    public fun metrics(): List<DispatcherMetrics> =
        states.load().entries.sortedBy { it.key }.map { (label, s) -> snapshotOf(label, s) }

    /**
     * Returns the metrics of [label], or null when no event with that label was observed.
     *
     * @param label dispatcher label, such as `"io"`.
     */
    public fun metrics(label: String): DispatcherMetrics? =
        states.load()[label]?.let { snapshotOf(label, it) }

    /**
     * Forgets everything observed so far. Not atomic with concurrent [emit] calls: events emitted
     * while it runs may be lost or survive it, like [RingBufferSink.clear].
     */
    public fun reset() {
        states.store(emptyMap())
    }

    private fun stateFor(label: String): State {
        while (true) {
            val current = states.load()
            current[label]?.let { return it }
            val created = State()
            if (states.compareAndSet(current, current + (label to created))) return created
        }
    }

    private fun snapshotOf(label: String, s: State): DispatcherMetrics {
        val queued = s.queued.load()
        val started = s.started.load()
        val finished = s.finished.load()
        val runTime = s.runTime.snapshot()
        return DispatcherMetrics(
            label = label,
            queued = queued,
            started = started,
            finished = finished,
            running = (started - finished).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
            peakRunning = s.peakRunning.load(),
            pending = maxOf(0L, queued - started),
            queueDelay = s.queueDelay.snapshot(),
            runTime = runTime,
            longestRun = runTime.max,
            failed = s.failed.load(),
            threadsObserved = s.threads.load().size,
            oldestPendingAge = s.oldestPendingAge(nowNanos()),
        )
    }
}
