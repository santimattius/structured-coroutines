package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class SuspendCleanupRuleTest {
    private val lint = assertThatRule { SuspendCleanupRule() }

    @Test
    fun `reports the direct context pattern`() {
        lint(
            """
            import kotlinx.coroutines.delay as wait

            suspend fun close() {
                try { work() } finally {
                    wait(20)
                }
            }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(5, 9, "[CANCEL_004] Wrap suspend cleanup in withContext(NonCancellable).")
    }

    @Test
    fun `ignores unrecognized or intentionally different contexts`() {
        lint(
            """
            import kotlinx.coroutines.NonCancellable
            import kotlinx.coroutines.delay
            import kotlinx.coroutines.withContext

            suspend fun protectedCleanup() {
                try { work() } finally {
                    withContext(NonCancellable) { delay(20) }
                }
            }
            suspend fun plainCleanup() {
                try { work() } finally { close() }
                try { work() } finally { client.delay(20) }
            }
            suspend fun shadow(delay: Factory) {
                try { work() } finally { delay(20) }
            }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
