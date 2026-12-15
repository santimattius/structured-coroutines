package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class RedundantLaunchInCoroutineScopeRuleTest {
    private val lint = assertThatRule { RedundantLaunchInCoroutineScopeRule() }

    @Test
    fun `reports the direct coroutine pattern`() {
        lint(
            """
            import kotlinx.coroutines.coroutineScope as structured
            import kotlinx.coroutines.launch

            suspend fun work() = structured {
                launch { doWork() }
            }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(5, 5, "[RUNBLOCK_001] Run the work directly instead of launching the sole child in coroutineScope.")
    }

    @Test
    fun `ignores other call shapes and shadowed names`() {
        lint(
            """
            import kotlinx.coroutines.coroutineScope
            import kotlinx.coroutines.launch

            suspend fun two() = coroutineScope {
                launch { doWork() }
                launch { doWork() }
            }
            suspend fun earlier() = coroutineScope {
                launch { doWork() }
                doWork()
            }
            suspend fun anotherScope() = coroutineScope { external.launch { doWork() } }
            suspend fun loops() = coroutineScope { repeat(2) { launch { doWork() } } }
            fun shadow(coroutineScope: Factory) = coroutineScope { launch { doWork() } }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
