package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class BlockingFutureGetRuleTest {
    private val lint = assertThatRule { BlockingFutureGetRule() }

    @Test
    fun `reports a directly recognizable blocking call`() {
        lint(
            """
            import java.util.concurrent.Future as JavaFuture

            suspend fun load(result: JavaFuture<Int>): Int {
                return result.get()
            }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(4, 12, "[INTEROP_004] Avoid blocking Future.get() in a suspend function; use a coroutine-compatible bridge.")
    }

    @Test
    fun `ignores ordinary scopes unrelated APIs and shadowing`() {
        lint(
            """
            import java.util.concurrent.Future

            fun ordinary(result: Future<Int>) = result.get()
            suspend fun unknown(result: CustomFuture) = result.get()
            suspend fun shadow(result: Future<Int>) {
                val result = custom()
                result.get()
            }
            suspend fun later(result: Future<Int>) {
                val read = { result.get() }
            }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
