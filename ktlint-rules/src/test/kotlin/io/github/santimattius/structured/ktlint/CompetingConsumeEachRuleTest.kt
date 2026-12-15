package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class CompetingConsumeEachRuleTest {
    private val lint = assertThatRule { CompetingConsumeEachRule() }

    @Test
    fun `reports the directly identifiable child relationship`() {
        lint(
            """
            import kotlinx.coroutines.channels.ReceiveChannel as Input
            import kotlinx.coroutines.channels.consumeEach as consume
            import kotlinx.coroutines.coroutineScope
            import kotlinx.coroutines.launch

            suspend fun distribute(input: Input<Int>) = coroutineScope {
                launch { input.consume { handle(it) } }
                launch { input.consume { handle(it) } }
            }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(8, 14, "[CHANNEL_002] Do not use consumeEach from competing children on the same channel; iterate without owning cancellation.")
    }

    @Test
    fun `ignores unrelated children and explicitly different ownership`() {
        lint(
            """
            import kotlinx.coroutines.channels.ReceiveChannel
            import kotlinx.coroutines.channels.consumeEach
            import kotlinx.coroutines.coroutineScope
            import kotlinx.coroutines.launch

            suspend fun distinct(one: ReceiveChannel<Int>, two: ReceiveChannel<Int>) = coroutineScope {
                launch { one.consumeEach { handle(it) } }
                launch { two.consumeEach { handle(it) } }
            }
            suspend fun unknown(input: Input) = coroutineScope {
                launch { input.consumeEach { handle(it) } }
                launch { input.consumeEach { handle(it) } }
            }
            suspend fun oneConsumer(input: ReceiveChannel<Int>) = coroutineScope {
                launch { input.consumeEach { handle(it) } }
                launch { for (value in input) handle(value) }
            }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
