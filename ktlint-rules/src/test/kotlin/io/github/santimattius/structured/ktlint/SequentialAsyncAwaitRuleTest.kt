package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class SequentialAsyncAwaitRuleTest {
    private val lint = assertThatRule { SequentialAsyncAwaitRule() }

    @Test
    fun `reports the direct coroutine pattern`() {
        lint(
            """
            import kotlinx.coroutines.async as start

            fun work() = start { load() }.await()
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(3, 14, "[CONCUR_003] Call the suspend operation directly instead of immediately awaiting async.")
    }

    @Test
    fun `ignores other call shapes and shadowed names`() {
        lint(
            """
            import kotlinx.coroutines.async

            fun both() {
                val a = async { loadOne() }
                val b = async { loadTwo() }
                a.await()
                b.await()
            }
            fun shadow(async: Factory) = async { load() }.await()
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
