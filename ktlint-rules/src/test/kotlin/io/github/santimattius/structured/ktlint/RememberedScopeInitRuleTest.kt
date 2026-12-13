package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class RememberedScopeInitRuleTest {
    private val lint = assertThatRule { RememberedScopeInitRule() }

    @Test
    fun `reports the direct composition pattern`() {
        lint(
            """
            import androidx.compose.runtime.Composable as Ui
            import androidx.compose.runtime.rememberCoroutineScope as rememberScope
            import kotlinx.coroutines.launch

            @Ui
            fun Screen() {
                val scope = rememberScope()
                scope.launch { load() }
            }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(8, 5, "[COMPOSE_002] Start initialization in LaunchedEffect instead of launching a remembered scope during composition.")
    }

    @Test
    fun `ignores ordinary functions managed effects and lookalikes`() {
        lint(
            """
            import androidx.compose.runtime.Composable
            import androidx.compose.runtime.rememberCoroutineScope
            import kotlinx.coroutines.launch

            fun ordinary() {
                val scope = rememberCoroutineScope()
                scope.launch { load() }
            }
            @Composable fun deferred() {
                val scope = rememberCoroutineScope()
                Button(onClick = { scope.launch { load() } })
            }
            @Composable fun unrelated(scope: Scope) { scope.launch { load() } }
            @Composable fun shadow(rememberCoroutineScope: Factory) {
                val scope = rememberCoroutineScope()
                scope.launch { load() }
            }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
