package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class CancellationExceptionSubclassRuleTest {
    private val lint = assertThatRule { CancellationExceptionSubclassRule() }

    @Test
    fun `reports direct imported superclass`() {
        lint("import java.util.concurrent.CancellationException as Cancel\nclass Failure : Cancel()")
            .hasLintViolationWithoutAutoCorrect(2, 1, "[EXCEPT_002] Do not extend CancellationException for domain errors.")
    }

    @Test
    fun `ignores unrelated superclass`() {
        lint("class CancellationException\nclass Failure : CancellationException()")
            .hasNoLintViolations()
    }

    @Test
    fun `reports fully qualified superclass`() {
        lint("class Failure : kotlin.coroutines.cancellation.CancellationException()")
            .hasLintViolationWithoutAutoCorrect(1, 1, "[EXCEPT_002] Do not extend CancellationException for domain errors.")
    }

    @Test
    fun `ignores locally shadowed alias and indirect inheritance`() {
        lint(
            """
            import kotlinx.coroutines.CancellationException as Stop

            fun nested() {
                open class Stop : RuntimeException()
                class Failure : Stop()
            }
            typealias Renamed = Stop
            class Other : Renamed()
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
