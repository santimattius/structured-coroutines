package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class AndroidCollectAsStateRuleTest {
    private val lint = assertThatRule { AndroidCollectAsStateRule() }

    @Test
    fun `reports directly confirmed Android collection`() {
        lint(
            """
            import androidx.activity.ComponentActivity
            import androidx.compose.runtime.Composable
            import androidx.compose.runtime.collectAsState as collectState
            import kotlinx.coroutines.flow.StateFlow

            class Screen : ComponentActivity() {
                @Composable fun Render(values: StateFlow<Int>) {
                    val current = values.collectState()
                }
            }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(8, 23, "[COMPOSE_001] Use collectAsStateWithLifecycle for Android Flow collection in a composable.")
    }

    @Test
    fun `ignores protected collection and cases without Android evidence`() {
        lint(
            """
            import androidx.activity.ComponentActivity
            import androidx.compose.runtime.Composable
            import androidx.compose.runtime.collectAsState
            import androidx.compose.ui.tooling.preview.Preview as Demo
            import androidx.lifecycle.compose.collectAsStateWithLifecycle
            import kotlinx.coroutines.flow.StateFlow

            class Screen : ComponentActivity() {
                @Composable fun Valid(values: StateFlow<Int>) { val current = values.collectAsStateWithLifecycle() }
                @Composable @Demo fun Example(values: StateFlow<Int>) { val current = values.collectAsState() }
                @Composable fun Shadow(values: StateFlow<Int>) {
                    val values = unknown()
                    val current = values.collectAsState()
                }
            }
            @Composable fun Common(values: StateFlow<Int>) { val current = values.collectAsState() }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
