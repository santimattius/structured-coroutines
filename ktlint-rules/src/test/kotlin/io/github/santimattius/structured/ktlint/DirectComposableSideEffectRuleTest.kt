package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class DirectComposableSideEffectRuleTest {
    private val lint = assertThatRule { DirectComposableSideEffectRule() }

    @Test
    fun `reports the direct composition pattern`() {
        lint(
            """
            import android.util.Log as Logging
            import androidx.compose.runtime.Composable as Ui

            @Ui
            fun Screen() {
                Logging.d("screen", "rendered")
            }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(6, 5, "[COMPOSE_003] Move logging out of the composition body and into an appropriate effect.")
    }

    @Test
    fun `ignores ordinary functions managed effects and lookalikes`() {
        lint(
            """
            import android.util.Log
            import androidx.compose.runtime.Composable
            import androidx.compose.runtime.SideEffect

            fun ordinary() { Log.d("screen", "rendered") }
            @Composable fun managed() { SideEffect { Log.d("screen", "rendered") } }
            @Composable fun shadow(Log: Logger) { Log.d("screen", "rendered") }
            class Test {
                annotation class Composable
                @Composable fun ordinary() { Log.d("screen", "rendered") }
            }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
