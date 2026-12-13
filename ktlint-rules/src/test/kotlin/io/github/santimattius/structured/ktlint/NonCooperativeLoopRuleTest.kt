package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import io.github.ktlint.core.test.LintViolation
import org.junit.jupiter.api.Test

class NonCooperativeLoopRuleTest {
    private val lint = assertThatRule { NonCooperativeLoopRule() }

    @Test
    fun `reports empty spinning and blocking periodic loops with distinct codes`() {
        lint(
            """
            import java.lang.Thread as BlockingThread

            suspend fun spin() {
                while (true) { }
            }
            suspend fun poll() {
                while (true) { BlockingThread.sleep(20) }
            }
            """.trimIndent(),
        ).hasLintViolationsWithoutAutoCorrect(
            LintViolation(4, 5, "[CANCEL_001] Make this infinite spin loop cooperative with cancellation."),
            LintViolation(7, 5, "[CANCEL_002] Use cancellation-aware delay instead of Thread.sleep in a repeating loop."),
        )
    }

    @Test
    fun `ignores bounded cooperative and non-suspend loops`() {
        lint(
            """
            import java.lang.Thread
            import kotlinx.coroutines.delay

            fun ordinary() { while (true) { } }
            suspend fun bounded() { while (isActive) { Thread.sleep(20) } }
            suspend fun cooperative() { while (true) { delay(20) } }
            suspend fun external(Thread: Worker) { while (true) { Thread.sleep(20) } }
            suspend fun breaks() { while (true) { break } }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
