package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class InlineCoroutineScopeRuleTest {
    private val lint = assertThatRule { InlineCoroutineScopeRule() }

    @Test
    fun `reports an explicitly recognized inline scope`() {
        lint(
            """
            import kotlinx.coroutines.CoroutineScope as NewScope
            import kotlinx.coroutines.launch as start

            fun work(context: CoroutineContext) = NewScope(context).start { }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(4, 39, "[SCOPE_003] Launch in an existing structured scope instead of creating an inline CoroutineScope.")
    }

    @Test
    fun `ignores existing scopes and ambiguous calls`() {
        lint(
            """
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.launch

            fun owned(scope: CoroutineScope) = scope.launch { }
            fun shadow(CoroutineScope: Factory) = CoroutineScope(context).launch { }
            fun unrelated() = example.CoroutineScope(context).launch { }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
