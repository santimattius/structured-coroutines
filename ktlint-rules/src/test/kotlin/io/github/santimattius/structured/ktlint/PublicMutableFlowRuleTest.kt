package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import io.github.ktlint.core.test.LintViolation
import org.junit.jupiter.api.Test

class PublicMutableFlowRuleTest {
    private val lint = assertThatRule { PublicMutableFlowRule() }
    private val message = "[FLOW_010] Expose a read-only flow and keep its mutable counterpart private."

    @Test
    fun `reports mutable flow types and inferred direct factory results`() {
        lint(
            """
            import kotlinx.coroutines.flow.MutableStateFlow as Mutable

            class Store {
                val state: Mutable<Int> = Mutable(0)
                val events = kotlinx.coroutines.flow.MutableSharedFlow<Int>()
            }
            """.trimIndent(),
        ).hasLintViolationsWithoutAutoCorrect(LintViolation(4, 9, message), LintViolation(5, 9, message))
    }

    @Test
    fun `ignores nonpublic and local declarations read-only API and lookalikes`() {
        lint(
            """
            import kotlinx.coroutines.flow.MutableStateFlow as Mutable
            import kotlinx.coroutines.flow.StateFlow
            import other.MutableSharedFlow

            private val privateState = Mutable(0)
            internal val internalState: Mutable<Int> = Mutable(0)
            val readOnly: StateFlow<Int> = Mutable(0)
            val unrelated = MutableSharedFlow<Int>()
            fun make() { val local = Mutable(0) }
            private class Hidden { val state = Mutable(0) }
            open class PublicStore { protected val state = Mutable(0) }
            class Shadow {
                class Mutable(val current: Int)
                val state = Mutable(0)
            }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
