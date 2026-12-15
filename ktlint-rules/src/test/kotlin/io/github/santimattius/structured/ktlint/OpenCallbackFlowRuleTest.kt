package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class OpenCallbackFlowRuleTest {
    private val lint = assertThatRule { OpenCallbackFlowRule() }

    @Test
    fun `reports the explicitly identifiable concurrency hazard`() {
        lint(
            """
            import kotlinx.coroutines.flow.callbackFlow as bridge

            fun broken() = bridge { trySend(1) }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(3, 16, "[INTEROP_002] Do not return from callbackFlow with its channel open; close it or use awaitClose for callbacks.")
    }

    @Test
    fun `ignores safe or uncertain ownership`() {
        lint(
            """
            import kotlinx.coroutines.channels.awaitClose
            import kotlinx.coroutines.flow.callbackFlow

            fun finite() = callbackFlow { trySend(1); close() }
            fun registered() = callbackFlow { register { trySend(it) }; awaitClose { unregister() } }
            fun uncertain() = callbackFlow { setup(); trySend(1) }
            fun resultMayClose() = callbackFlow { trySend(produceValue()) }
            fun shadow(callbackFlow: Factory) = callbackFlow { trySend(1) }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
