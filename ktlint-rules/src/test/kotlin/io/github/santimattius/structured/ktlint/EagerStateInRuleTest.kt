package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class EagerStateInRuleTest {
    private val lint = assertThatRule { EagerStateInRule() }
    private val message = "[FLOW_006] Prefer SharingStarted.WhileSubscribed for stateIn on a lifecycle scope."

    @Test
    fun `reports eager sharing on an explicit lifecycle scope`() {
        lint(
            """
            import androidx.lifecycle.viewModelScope as ownerScope
            import kotlinx.coroutines.flow.SharingStarted as Start
            import kotlinx.coroutines.flow.flowOf
            import kotlinx.coroutines.flow.stateIn as shareState

            fun collect() = flowOf(1).shareState(scope = ownerScope, started = Start.Eagerly, initialValue = 0)
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(6, 68, message)
    }

    @Test
    fun `ignores demand driven sharing unknown flows and lexical scopes`() {
        lint(
            """
            import androidx.lifecycle.lifecycleScope
            import kotlinx.coroutines.flow.SharingStarted
            import kotlinx.coroutines.flow.flowOf
            import kotlinx.coroutines.flow.stateIn

            fun observed() = flowOf(1).stateIn(lifecycleScope, SharingStarted.WhileSubscribed(), 0)
            fun other() = flowOf(1).stateIn(independent, SharingStarted.Eagerly, 0)
            fun unknown() = source.stateIn(lifecycleScope, SharingStarted.Eagerly, 0)
            fun shadow(lifecycleScope: Scope) = flowOf(1).stateIn(lifecycleScope, SharingStarted.Eagerly, 0)
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
