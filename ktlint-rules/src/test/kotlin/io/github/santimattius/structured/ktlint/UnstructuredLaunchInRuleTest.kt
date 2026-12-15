package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class UnstructuredLaunchInRuleTest {
    private val lint = assertThatRule { UnstructuredLaunchInRule() }

    @Test
    fun `reports an explicitly recognized inline scope`() {
        lint(
            """
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.flow.flowOf
            import kotlinx.coroutines.flow.launchIn as collectIn

            fun collect(context: CoroutineContext) = flowOf(1).collectIn(scope = CoroutineScope(context))
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(5, 70, "[FLOW_007] Pass an existing structured scope to launchIn instead of creating an inline CoroutineScope.")
    }

    @Test
    fun `ignores existing scopes and ambiguous calls`() {
        lint(
            """
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.flow.flowOf
            import kotlinx.coroutines.flow.launchIn
            import kotlinx.coroutines.GlobalScope

            fun owned(scope: CoroutineScope) = flowOf(1).launchIn(scope)
            fun unknown() = otherFlow.launchIn(CoroutineScope(context))
            fun shadow(launchIn: Factory) = flowOf(1).launchIn(CoroutineScope(context))
            fun shadowGlobal(GlobalScope: CoroutineScope) = flowOf(1).launchIn(GlobalScope)
            fun wrongArg() = flowOf(1).launchIn(other = CoroutineScope(context))
            """.trimIndent(),
        ).hasNoLintViolations()
    }

    @Test
    fun `reports launchIn on an explicit GlobalScope`() {
        lint(
            """
            import kotlinx.coroutines.GlobalScope as Ownerless
            import kotlinx.coroutines.flow.flowOf
            import kotlinx.coroutines.flow.launchIn

            fun collect() = flowOf(1).launchIn(Ownerless)
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(5, 36, "[FLOW_007] Pass an existing structured scope to launchIn instead of using GlobalScope.")
    }
}
