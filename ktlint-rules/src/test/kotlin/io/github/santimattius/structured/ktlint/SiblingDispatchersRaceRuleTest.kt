package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class SiblingDispatchersRaceRuleTest {
    private val lint = assertThatRule { SiblingDispatchersRaceRule() }

    @Test
    fun `reports the explicitly identifiable concurrency hazard`() {
        lint(
            """
            import kotlinx.coroutines.Dispatchers as Threads
            import kotlinx.coroutines.coroutineScope
            import kotlinx.coroutines.launch

            suspend fun count() = coroutineScope {
                var n = 0
                launch(Threads.Default) { n++ }
                launch(context = Threads.Default) { n++ }
            }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(8, 41, "[CONCUR_002] Sibling coroutines update the same local variable on Dispatchers.Default; use synchronization or confinement.")
    }

    @Test
    fun `ignores safe or uncertain ownership`() {
        lint(
            """
            import kotlinx.coroutines.Dispatchers
            import kotlinx.coroutines.coroutineScope
            import kotlinx.coroutines.launch

            suspend fun locked() = coroutineScope {
                var n = 0
                launch(Dispatchers.Default) { mutex.withLock { n++ } }
                launch(Dispatchers.Default) { mutex.withLock { n++ } }
            }
            suspend fun noProof() = coroutineScope {
                var n = 0
                launch { n++ }
                launch { n++ }
            }
            suspend fun joined() = coroutineScope {
                var n = 0
                launch(Dispatchers.Default) { n++ }.join()
                launch(Dispatchers.Default) { n++ }
            }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
