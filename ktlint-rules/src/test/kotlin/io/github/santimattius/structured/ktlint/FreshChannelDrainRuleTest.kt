package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class FreshChannelDrainRuleTest {
    private val lint = assertThatRule { FreshChannelDrainRule() }

    @Test
    fun `reports the explicitly identifiable concurrency hazard`() {
        lint(
            """
            import kotlinx.coroutines.channels.Channel as Queue

            suspend fun consume() {
                val channel = Queue<Int>()
                for (value in channel) { }
            }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(5, 5, "[CHANNEL_001] Do not exhaustively iterate a fresh channel with no producer or close path.")
    }

    @Test
    fun `ignores safe or uncertain ownership`() {
        lint(
            """
            import kotlinx.coroutines.channels.Channel

            suspend fun closed() {
                val channel = Channel<Int>()
                channel.close()
                for (value in channel) { }
            }
            suspend fun receiveOnce() {
                val channel = Channel<Int>(1)
                channel.send(1)
                channel.receive()
            }
            suspend fun escaped() {
                val channel = Channel<Int>()
                registerProducer(channel)
                for (value in channel) { }
            }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
