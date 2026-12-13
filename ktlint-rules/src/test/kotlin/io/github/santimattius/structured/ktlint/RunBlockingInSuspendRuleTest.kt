package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class RunBlockingInSuspendRuleTest {
    private val lint = assertThatRule { RunBlockingInSuspendRule() }

    @Test
    fun `reports the direct coroutine pattern`() {
        lint(
            """
            import kotlinx.coroutines.runBlocking as blocking

            suspend fun work() = blocking { load() }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(3, 22, "[RUNBLOCK_002] Avoid runBlocking in suspend functions; call suspend code directly.")
    }

    @Test
    fun `ignores other call shapes and shadowed names`() {
        lint(
            """
            import kotlinx.coroutines.runBlocking

            fun main() = runBlocking { load() }
            suspend fun outer() {
                fun nested() = runBlocking { load() }
            }
            suspend fun shadow(runBlocking: Factory) = runBlocking { load() }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
