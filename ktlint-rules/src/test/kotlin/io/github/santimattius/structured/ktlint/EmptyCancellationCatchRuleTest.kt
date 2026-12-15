package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class EmptyCancellationCatchRuleTest {
    private val lint = assertThatRule { EmptyCancellationCatchRule() }

    @Test
    fun `reports the explicit local pattern`() {
        lint(
            """
            import kotlinx.coroutines.CancellationException as Stop

            fun run() {
                try { work() } catch (stop: Stop) { /* ignore */ }
            }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(4, 20, "[CANCEL_003] Do not swallow CancellationException; rethrow it to preserve cancellation.")
    }

    @Test
    fun `ignores unrelated and ambiguous patterns`() {
        lint(
            """
            import kotlinx.coroutines.CancellationException as Stop

            fun relayed() {
                try { work() } catch (stop: Stop) { throw stop }
                try { work() } catch (other: Exception) { }
            }
            fun shadow() {
                class Stop : RuntimeException()
                try { work() } catch (other: Stop) { }
            }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
