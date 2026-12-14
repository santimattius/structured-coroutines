package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class DiscardedAsyncRuleTest {
    private val lint = assertThatRule { DiscardedAsyncRule() }

    @Test
    fun `reports discarded async`() {
        lint("import kotlinx.coroutines.async as start\nfun work() {\n    start { load() }\n}")
            .hasLintViolationWithoutAutoCorrect(3, 5, "[SCOPE_002] Do not discard the result of async.")
    }

    @Test
    fun `ignores escaped and shadowed calls`() {
        lint("import kotlinx.coroutines.async\nfun work(async: Factory) { async { load() } }\nfun other() { val x = async { load() }; x.await() }")
            .hasNoLintViolations()
    }

    @Test
    fun `ignores explicit returns chaining and lambda results`() {
        lint(
            """
            import kotlinx.coroutines.async
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.coroutineScope

            fun CoroutineScope.returned() = async { load() }
            fun CoroutineScope.explicit() { return async { load() } }
            suspend fun CoroutineScope.chained() { async { load() }.await() }
            suspend fun afterBoundary() = coroutineScope { async { load() } }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
