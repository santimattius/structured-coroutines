package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class SynchronizedInSuspendRuleTest {
    private val lint = assertThatRule { SynchronizedInSuspendRule() }

    @Test
    fun `reports the explicit local pattern`() {
        lint(
            """
            import kotlin.synchronized as lock

            suspend fun update() {
                lock(state) { mutate() }
            }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(4, 5, "[CONCUR_001] Avoid synchronized in suspend functions; prefer a coroutine-friendly locking strategy.")
    }

    @Test
    fun `ignores unrelated and ambiguous patterns`() {
        lint(
            """
            import kotlin.synchronized

            fun ordinary() = synchronized(state) { mutate() }
            suspend fun nested() {
                val action = { synchronized(state) { mutate() } }
                fun helper() = synchronized(state) { mutate() }
            }
            suspend fun ambiguous(synchronized: Factory) = synchronized(state) { mutate() }
            suspend fun foreign() = service.synchronized(state) { mutate() }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
