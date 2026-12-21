package io.github.santimattius.structured.runtime

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * Thresholds used by [signals] to turn [DispatcherMetrics] into [PoolSignal]s. Plain final class
 * with explicit `equals`/`hashCode`/`toString` so options can be added later.
 *
 * Example:
 * ```
 * val strict = SignalThresholds(starvationQueueDelayP95 = 20.milliseconds)
 * ```
 *
 * @property starvationQueueDelayP95 queue-delay p95 at or above which, with a backlog, starvation
 *   is suspected. Must be greater than zero.
 * @property longRunningSegment longest segment at or above which a long-running segment is
 *   reported. Must be greater than zero.
 * @throws IllegalArgumentException if either threshold is not positive.
 */
@ExperimentalStructuredCoroutines
public class SignalThresholds(
    public val starvationQueueDelayP95: Duration = 50.milliseconds,
    public val longRunningSegment: Duration = 100.milliseconds,
) {
    init {
        require(starvationQueueDelayP95 > Duration.ZERO) {
            "starvationQueueDelayP95 must be > 0, was $starvationQueueDelayP95"
        }
        require(longRunningSegment > Duration.ZERO) {
            "longRunningSegment must be > 0, was $longRunningSegment"
        }
    }

    override fun equals(other: Any?): Boolean =
        this === other || (other is SignalThresholds &&
            starvationQueueDelayP95 == other.starvationQueueDelayP95 &&
            longRunningSegment == other.longRunningSegment)

    override fun hashCode(): Int = 31 * starvationQueueDelayP95.hashCode() + longRunningSegment.hashCode()

    override fun toString(): String =
        "SignalThresholds(starvationQueueDelayP95=$starvationQueueDelayP95, longRunningSegment=$longRunningSegment)"
}

/**
 * A heuristic hint derived from [DispatcherMetrics]. Sealed so more signals can be added later.
 * Signals are hints, not proof: they say where to look, not what is wrong.
 *
 * Example:
 * ```
 * when (val signal = metrics.signals().firstOrNull()) {
 *     is PoolSignal.StarvationSuspected -> alert(signal.label)
 *     is PoolSignal.LongRunningSegment -> alert(signal.label)
 *     is PoolSignal.BacklogGrowing, is PoolSignal.PoolSaturated -> alert(signal.label)
 *     null -> Unit
 * }
 * ```
 *
 * Requires opting in to [ExperimentalStructuredCoroutines].
 *
 * @see signals
 */
@ExperimentalStructuredCoroutines
public sealed interface PoolSignal {
    /** Label of the dispatcher the signal is about. */
    public val label: String

    /**
     * Work is waiting and waited long: [pending] is positive and either the queue-delay p95
     * ([queueDelayP95], a bucket upper bound) or the age of the oldest waiting block
     * ([oldestPendingAge]) reached the threshold. [pending] can overcount, see
     * [DispatcherMetrics.pending]. A dangling [TraceEvent.Queued] whose block never starts (for
     * example a traced `Dispatchers.Unconfined` on `yield()`, or a delegate that drops the block)
     * keeps [oldestPendingAge] growing on an otherwise idle dispatcher, so this signal then fires on
     * every later evaluation; once the same label has started 1024 more blocks the mark is ignored.
     *
     * @property queueDelayP95 estimated 95th percentile of the queue delay.
     * @property pending segments queued and not yet started.
     * @property oldestPendingAge how long the oldest waiting block had been queued, see
     *   [DispatcherMetrics.oldestPendingAge]; [Duration.ZERO] when unknown.
     */
    public class StarvationSuspected(
        override val label: String,
        public val queueDelayP95: Duration,
        public val pending: Long,
        public val oldestPendingAge: Duration,
    ) : PoolSignal {
        /** Creates the signal without an [oldestPendingAge], which is then [Duration.ZERO]. */
        public constructor(label: String, queueDelayP95: Duration, pending: Long) :
            this(label, queueDelayP95, pending, Duration.ZERO)

        override fun equals(other: Any?): Boolean =
            this === other || (other is StarvationSuspected && label == other.label &&
                queueDelayP95 == other.queueDelayP95 && pending == other.pending &&
                oldestPendingAge == other.oldestPendingAge)

        override fun hashCode(): Int {
            var h = label.hashCode()
            h = 31 * h + queueDelayP95.hashCode()
            h = 31 * h + pending.hashCode()
            h = 31 * h + oldestPendingAge.hashCode()
            return h
        }

        override fun toString(): String =
            "StarvationSuspected(label=$label, queueDelayP95=$queueDelayP95, pending=$pending, " +
                "oldestPendingAge=$oldestPendingAge)"
    }

    /**
     * A single segment ran for [longestRun], at or above the threshold.
     *
     * @property longestRun longest single segment observed.
     */
    public class LongRunningSegment(
        override val label: String,
        public val longestRun: Duration,
    ) : PoolSignal {
        override fun equals(other: Any?): Boolean =
            this === other || (other is LongRunningSegment && label == other.label &&
                longestRun == other.longestRun)

        override fun hashCode(): Int = 31 * label.hashCode() + longestRun.hashCode()

        override fun toString(): String = "LongRunningSegment(label=$label, longestRun=$longestRun)"
    }

    /**
     * `pending` never decreased across the last [samples] pool samples and rose from [from] to
     * [to]. Produced by `List<TraceEvent.PoolSample>.signals`.
     *
     * @property samples size of the evaluated window.
     * @property from `pending` at the start of the window.
     * @property to `pending` at the end of the window.
     */
    public class BacklogGrowing(
        override val label: String,
        public val samples: Int,
        public val from: Long,
        public val to: Long,
    ) : PoolSignal {
        override fun equals(other: Any?): Boolean =
            this === other || (other is BacklogGrowing && label == other.label &&
                samples == other.samples && from == other.from && to == other.to)

        override fun hashCode(): Int {
            var h = label.hashCode()
            h = 31 * h + samples
            h = 31 * h + from.hashCode()
            h = 31 * h + to.hashCode()
            return h
        }

        override fun toString(): String =
            "BacklogGrowing(label=$label, samples=$samples, from=$from, to=$to)"
    }

    /**
     * Across the last [samples] pool samples the dispatcher ran at its [parallelism] limit while
     * work was waiting. Produced by `List<TraceEvent.PoolSample>.signals`.
     *
     * @property parallelism the concurrency limit that was reached.
     * @property samples size of the evaluated window.
     */
    public class PoolSaturated(
        override val label: String,
        public val parallelism: Int,
        public val samples: Int,
    ) : PoolSignal {
        override fun equals(other: Any?): Boolean =
            this === other || (other is PoolSaturated && label == other.label &&
                parallelism == other.parallelism && samples == other.samples)

        override fun hashCode(): Int {
            var h = label.hashCode()
            h = 31 * h + parallelism
            h = 31 * h + samples
            return h
        }

        override fun toString(): String =
            "PoolSaturated(label=$label, parallelism=$parallelism, samples=$samples)"
    }
}

/**
 * Derives heuristic [PoolSignal]s from these metrics using [thresholds].
 *
 * - [PoolSignal.StarvationSuspected]: `pending > 0` and either the queue-delay p95 or
 *   [DispatcherMetrics.oldestPendingAge] is at or above [SignalThresholds.starvationQueueDelayP95].
 * - [PoolSignal.LongRunningSegment]: [DispatcherMetrics.longestRun] is at or above
 *   [SignalThresholds.longRunningSegment]. On a CPU-bound dispatcher a long segment suggests a
 *   blocking call; see `DISPATCH_001` and `DISPATCH_002` in `docs/BEST_PRACTICES_COROUTINES.md`.
 *
 * These are heuristics, not proof. The queue-delay p95 is a histogram bucket upper bound (up to 2x
 * the real value), and queue delay is only recorded when a block STARTS. If every worker is blocked
 * and nothing starts, the p95 stays at its old value; [DispatcherMetrics.oldestPendingAge] keeps
 * growing in that case, so [PoolSignal.StarvationSuspected] still fires once the oldest waiting
 * block is old enough. That age is measured when the snapshot is taken, so evaluate a fresh
 * snapshot. A dangling [TraceEvent.Queued] that never starts keeps this signal firing only while the
 * dispatcher stays idle; see [PoolSignal.StarvationSuspected]. This function only looks at one snapshot; to detect trends over time use
 * `List<TraceEvent.PoolSample>.signals`, fed by [PoolSampler].
 *
 * Example:
 * ```
 * stats.metrics().flatMap { it.signals() }.forEach(::println)
 * ```
 *
 * Requires opting in to [ExperimentalStructuredCoroutines].
 *
 * @receiver the metrics snapshot to evaluate.
 * @param thresholds limits that decide when a signal fires.
 * @return the signals that fired, possibly empty.
 */
@ExperimentalStructuredCoroutines
public fun DispatcherMetrics.signals(thresholds: SignalThresholds = SignalThresholds()): List<PoolSignal> {
    val result = ArrayList<PoolSignal>(2)
    if (pending > 0) {
        val p95 = queueDelay.percentile(0.95)
        val threshold = thresholds.starvationQueueDelayP95
        if (p95 >= threshold || oldestPendingAge >= threshold) {
            result.add(PoolSignal.StarvationSuspected(label, p95, pending, oldestPendingAge))
        }
    }
    if (longestRun >= thresholds.longRunningSegment) {
        result.add(PoolSignal.LongRunningSegment(label, longestRun))
    }
    return result
}

/**
 * Derives heuristic [PoolSignal]s from a chronological series of [TraceEvent.PoolSample]s, such as
 * those a [PoolSampler] emits. Each label is evaluated on its own over its last [minSamples]
 * samples; a label with fewer samples yields no signal.
 *
 * - [PoolSignal.BacklogGrowing]: `pending` is non-decreasing across the window, ends higher than it
 *   started and is positive.
 * - [PoolSignal.PoolSaturated]: in every sample of the window `parallelism` is known,
 *   `running >= parallelism` and `pending > 0`.
 *
 * These are heuristics, not proof: `pending` can overcount (see [TraceEvent.PoolSample]) and
 * `parallelism` may be inferred. The result is ordered by the first appearance of each label.
 *
 * Example:
 * ```
 * val samples = ring.snapshot().filterIsInstance<TraceEvent.PoolSample>()
 * samples.signals().forEach(::println)
 * ```
 *
 * @receiver chronological samples, possibly from several dispatcher labels.
 * @param minSamples size of the window per label. Must be at least 2.
 * @return the signals that fired, possibly empty.
 * @throws IllegalArgumentException if [minSamples] is less than 2.
 */
@ExperimentalStructuredCoroutines
public fun List<TraceEvent.PoolSample>.signals(minSamples: Int = 4): List<PoolSignal> {
    require(minSamples >= 2) { "minSamples must be >= 2, was $minSamples" }
    val result = ArrayList<PoolSignal>(2)
    for ((label, all) in groupBy { it.dispatcher }) {
        if (all.size < minSamples) continue
        val window = all.takeLast(minSamples)
        val from = window.first().pending
        val to = window.last().pending
        var nonDecreasing = true
        for (i in 1 until window.size) {
            if (window[i].pending < window[i - 1].pending) {
                nonDecreasing = false
                break
            }
        }
        if (nonDecreasing && to > from && to > 0) {
            result.add(PoolSignal.BacklogGrowing(label, window.size, from, to))
        }
        val limit = window.last().parallelism
        if (limit != null && window.all { s ->
                val p = s.parallelism
                p != null && s.running >= p && s.pending > 0
            }
        ) {
            result.add(PoolSignal.PoolSaturated(label, limit, window.size))
        }
    }
    return result
}
