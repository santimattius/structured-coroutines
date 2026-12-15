package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class RealDelayInTestRuleTest {
    private val lint = assertThatRule { RealDelayInTestRule() }

    @Test
    fun `reports the explicit wrong execution context`() {
        lint(
            """
            import org.junit.jupiter.api.Test as UnitTest
            import kotlinx.coroutines.delay as pause
            import kotlinx.coroutines.runBlocking

            @UnitTest
            fun work() = runBlocking {
                pause(10)
            }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(7, 5, "[TEST_001] Use runTest with virtual time instead of a real delay in runBlocking.")
    }

    @Test
    fun `ignores suitable or unverified contexts`() {
        lint(
            """
            import kotlin.test.Test
            import kotlinx.coroutines.delay
            import kotlinx.coroutines.runBlocking
            import kotlinx.coroutines.test.runTest

            fun ordinary() = runBlocking { delay(10) }
            @Test fun virtual() = runTest { delay(10) }
            @Test fun explicitDispatcher() = runBlocking(testDispatcher) { delay(10) }
            @Test fun nested() = runBlocking { work { delay(10) } }
            @Test fun shadow(delay: Waiting) = runBlocking { delay(10) }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
