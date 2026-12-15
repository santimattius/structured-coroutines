package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class BlockingOnWrongDispatcherRuleTest {
    private val lint = assertThatRule { BlockingOnWrongDispatcherRule() }

    @Test
    fun `reports the explicit wrong execution context`() {
        lint(
            """
            import java.lang.Thread as JavaThread
            import kotlinx.coroutines.Dispatchers as Threads
            import kotlinx.coroutines.withContext as on

            suspend fun work() = on(context = Threads.Main) {
                JavaThread.sleep(20)
            }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(6, 5, "[DISPATCH_001] Move blocking Thread.sleep off Main or Default, or use delay instead.")
    }

    @Test
    fun `ignores suitable or unverified contexts`() {
        lint(
            """
            import java.lang.Thread
            import kotlinx.coroutines.Dispatchers
            import kotlinx.coroutines.withContext

            suspend fun io() = withContext(Dispatchers.IO) { Thread.sleep(20) }
            suspend fun direct() { Thread.sleep(20) }
            suspend fun shadow(Dispatchers: ThreadPool) = withContext(Dispatchers.Main) { Thread.sleep(20) }
            suspend fun nested() = withContext(Dispatchers.Main) { withContext(Dispatchers.IO) { Thread.sleep(20) } }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
