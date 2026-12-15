package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class DirectLifecycleCollectionRuleTest {
    private val lint = assertThatRule { DirectLifecycleCollectionRule() }

    @Test
    fun `reports directly confirmed Android collection`() {
        lint(
            """
            import androidx.activity.ComponentActivity as Activity
            import androidx.lifecycle.lifecycleScope as ownerScope
            import kotlinx.coroutines.flow.Flow
            import kotlinx.coroutines.flow.collect
            import kotlinx.coroutines.launch

            class Screen : Activity() {
                fun watch(values: Flow<Int>) {
                    ownerScope.launch { values.collect { render(it) } }
                }
            }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(9, 9, "[ARCH_002] Collect within repeatOnLifecycle instead of launching directly on lifecycleScope.")
    }

    @Test
    fun `ignores protected collection and cases without Android evidence`() {
        lint(
            """
            import androidx.activity.ComponentActivity
            import androidx.lifecycle.lifecycleScope
            import androidx.lifecycle.repeatOnLifecycle
            import kotlinx.coroutines.flow.Flow
            import kotlinx.coroutines.flow.collect
            import kotlinx.coroutines.launch

            class Screen : ComponentActivity() {
                fun guarded(values: Flow<Int>) {
                    lifecycleScope.launch { repeatOnLifecycle(STARTED) { values.collect { render(it) } } }
                }
                fun fake(values: UnrelatedFlow) {
                    lifecycleScope.launch { values.collect { render(it) } }
                }
                fun shadow(values: Flow<Int>, lifecycleScope: Scope) {
                    lifecycleScope.launch { values.collect { render(it) } }
                }
            }
            class Common {
                fun watch(values: Flow<Int>) { lifecycleScope.launch { values.collect { render(it) } } }
            }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
