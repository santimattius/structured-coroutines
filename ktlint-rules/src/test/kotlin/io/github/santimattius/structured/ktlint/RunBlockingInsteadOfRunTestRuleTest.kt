package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class RunBlockingInsteadOfRunTestRuleTest {
    private val lint = assertThatRule { RunBlockingInsteadOfRunTestRule() }

    @Test
    fun `reports direct runBlocking in a test`() {
        lint(
            """
            import kotlin.test.Test
            import kotlinx.coroutines.runBlocking

            @Test
            fun testWork() = runBlocking { work() }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(5, 18, "[TEST_004] Use runTest instead of runBlocking in tests.")
    }

    @Test
    fun `reports direct wrapper in a fully qualified test annotation`() {
        lint(
            """
            import kotlinx.coroutines.runBlocking as blocking

            @org.junit.jupiter.api.Test
            fun testWork() = blocking { work() }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(4, 18, "[TEST_004] Use runTest instead of runBlocking in tests.")
    }

    @Test
    fun `ignores ordinary callers and nested bodies`() {
        lint(
            """
            import kotlin.test.Test
            import kotlinx.coroutines.runBlocking
            import kotlinx.coroutines.test.runTest

            fun main() = runBlocking { work() }
            @Test fun alreadyVirtual() = runTest { work() }
            @Test fun deferred() {
                val callback = { runBlocking { work() } }
                fun helper() = runBlocking { work() }
            }
            """.trimIndent(),
        ).hasNoLintViolations()
    }

    @Test
    fun `ignores a nested annotation shadowing the test import`() {
        lint(
            """
            import kotlin.test.Test as UnitCase
            import kotlinx.coroutines.runBlocking

            class Suite {
                annotation class UnitCase
                @UnitCase fun entry() = runBlocking { work() }
            }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
