package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import io.github.ktlint.core.test.LintViolation
import org.junit.jupiter.api.Test

class JobInBuilderContextRuleTest {
    private val lint = assertThatRule { JobInBuilderContextRule() }

    @Test
    fun `reports the corresponding code for direct jobs in builder context`() {
        lint(
            """
            import kotlinx.coroutines.Job as NewJob
            import kotlinx.coroutines.async
            import kotlinx.coroutines.launch as start

            fun work() {
                start(NewJob()) { }
                async(context = kotlinx.coroutines.SupervisorJob()) { }
            }
            """.trimIndent(),
        ).hasLintViolationsWithoutAutoCorrect(
            LintViolation(6, 11, "[DISPATCH_004] Do not pass Job() directly as a coroutine builder context."),
            LintViolation(7, 21, "[EXCEPT_001] Use supervisorScope rather than passing SupervisorJob() to a single builder."),
        )
    }

    @Test
    fun `ignores scope construction alternate argument slots and shadowed builder names`() {
        lint(
            """
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.Job
            import kotlinx.coroutines.launch
            import kotlinx.coroutines.supervisorScope

            val scope = CoroutineScope(Job())
            fun work() {
                launch(other, Job()) { }
                launch(other = Job()) { }
                supervisorScope { launch { } }
            }
            fun shadow(launch: Factory) = launch(Job())
            fun shadowJob(Job: Factory) = launch(Job()) { }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
