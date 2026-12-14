package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class BlockingCallInFlowRuleTest {
    private val lint = assertThatRule { BlockingCallInFlowRule() }

    @Test
    fun `reports a directly recognizable blocking call`() {
        lint(
            """
            import java.lang.Thread as WorkerThread
            import kotlinx.coroutines.flow.flow as stream

            fun load() = stream {
                WorkerThread.sleep(10)
                emit(1)
            }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(5, 5, "[FLOW_001] Avoid Thread.sleep in flow builders; use delay or move blocking work off the collector context.")
    }

    @Test
    fun `ignores ordinary scopes unrelated APIs and shadowing`() {
        lint(
            """
            import java.lang.Thread
            import kotlinx.coroutines.Dispatchers
            import kotlinx.coroutines.flow.flow
            import kotlinx.coroutines.withContext

            fun ordinary() = Thread.sleep(10)
            fun delayed() = flow { withContext(Dispatchers.IO) { Thread.sleep(10) } }
            fun shadow(Thread: Worker) = flow { Thread.sleep(10) }
            fun fake(flow: Factory) = flow { Thread.sleep(10) }
            fun unknown() = flow { foreign.Thread.sleep(10) }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
