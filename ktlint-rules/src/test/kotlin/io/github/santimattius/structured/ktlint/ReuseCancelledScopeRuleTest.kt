package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class ReuseCancelledScopeRuleTest {
    private val lint = assertThatRule { ReuseCancelledScopeRule() }

    @Test
    fun `reports reuse of the explicitly typed cancelled parameter`() {
        lint(
            """
            import kotlinx.coroutines.CoroutineScope as Owner
            import kotlinx.coroutines.cancel as stop
            import kotlinx.coroutines.launch as start

            fun work(scope: Owner) {
                scope.stop()
                scope.start { task() }
            }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(7, 5, "[CANCEL_005] Do not start work on an already cancelled CoroutineScope.")
    }

    @Test
    fun `ignores different receivers and skips unknown scope types or intervening actions`() {
        lint(
            """
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.cancel
            import kotlinx.coroutines.launch

            fun distinct(first: CoroutineScope, second: CoroutineScope) {
                first.cancel()
                second.launch { task() }
            }
            fun action(scope: CoroutineScope) {
                scope.cancel()
                replace()
                scope.launch { task() }
            }
            fun shadow(scope: CoroutineScope) {
                val scope = custom()
                scope.cancel()
                scope.launch { task() }
            }
            fun lookalike(scope: Other) {
                scope.cancel()
                scope.launch { task() }
            }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
