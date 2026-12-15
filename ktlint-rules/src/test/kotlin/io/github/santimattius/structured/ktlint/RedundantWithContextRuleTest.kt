package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class RedundantWithContextRuleTest {
    private val lint = assertThatRule { RedundantWithContextRule() }

    @Test
    fun `reports the direct context pattern`() {
        lint(
            """
            import kotlinx.coroutines.Dispatchers as Threads
            import kotlinx.coroutines.withContext as on

            suspend fun work() = on(Threads.IO) {
                on(context = kotlinx.coroutines.Dispatchers.IO) { work() }
            }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(5, 5, "[CONCUR_004] Remove the redundant withContext switch to the same dispatcher.")
    }

    @Test
    fun `ignores unrecognized or intentionally different contexts`() {
        lint(
            """
            import kotlinx.coroutines.Dispatchers
            import kotlinx.coroutines.NonCancellable
            import kotlinx.coroutines.withContext

            suspend fun switch() = withContext(Dispatchers.IO) {
                withContext(Dispatchers.Default) { work() }
                withContext(Dispatchers.IO + NonCancellable) { work() }
            }
            suspend fun later() = withContext(Dispatchers.IO) {
                register { withContext(Dispatchers.IO) { work() } }
            }
            suspend fun shadow(Dispatchers: Example) = withContext(Dispatchers.IO) {
                withContext(Dispatchers.IO) { work() }
            }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
