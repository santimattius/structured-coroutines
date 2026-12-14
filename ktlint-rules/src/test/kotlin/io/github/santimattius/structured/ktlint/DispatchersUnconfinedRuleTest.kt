package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import io.github.ktlint.core.test.LintViolation
import org.junit.jupiter.api.Test

class DispatchersUnconfinedRuleTest {
    private val lint = assertThatRule { DispatchersUnconfinedRule() }
    private val message = "[DISPATCH_003] Avoid Dispatchers.Unconfined; choose a dispatcher appropriate to the work."

    @Test
    fun `reports explicitly imported and qualified Unconfined references`() {
        lint(
            """
            import kotlinx.coroutines.Dispatchers as Pool
            import kotlinx.coroutines.Dispatchers.Unconfined as Roaming

            val a = Pool.Unconfined
            val b = kotlinx.coroutines.Dispatchers.Unconfined
            val c = Roaming
            """.trimIndent(),
        ).hasLintViolationsWithoutAutoCorrect(
            LintViolation(4, 9, message),
            LintViolation(5, 9, message),
            LintViolation(6, 9, message),
        )
    }

    @Test
    fun `ignores other dispatchers and shadowed names`() {
        lint(
            """
            import kotlinx.coroutines.Dispatchers as Pool
            import example.Dispatchers

            val a = Pool.IO
            val b = Dispatchers.Unconfined
            fun pick(Pool: Example) = Pool.Unconfined
            fun qualified(kotlinx: Example) = kotlinx.coroutines.Dispatchers.Unconfined
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
