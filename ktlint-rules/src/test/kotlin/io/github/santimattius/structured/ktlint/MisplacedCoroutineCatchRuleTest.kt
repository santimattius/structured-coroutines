package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class MisplacedCoroutineCatchRuleTest {
    private val lint = assertThatRule { MisplacedCoroutineCatchRule() }

    @Test
    fun `reports the directly identifiable child relationship`() {
        lint(
            """
            import kotlin.Exception
            import kotlinx.coroutines.async as child
            import kotlinx.coroutines.coroutineScope as group

            suspend fun load() = group {
                val task = child { work() }
                try { task.await() } catch (failure: Exception) { }
            }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(7, 5, "[EXCEPT_004] Handle child failure outside coroutineScope or use supervisorScope; catching only await does not isolate it.")
    }

    @Test
    fun `ignores unrelated children and explicitly different ownership`() {
        lint(
            """
            import kotlin.Exception
            import kotlinx.coroutines.async
            import kotlinx.coroutines.coroutineScope
            import kotlinx.coroutines.supervisorScope

            suspend fun isolated() = supervisorScope {
                val task = async { work() }
                try { task.await() } catch (failure: Exception) { }
            }
            suspend fun otherTask() = coroutineScope {
                val task = async { work() }
                try { unrelated.await() } catch (failure: Exception) { }
            }
            suspend fun handlesOuter() {
                try { coroutineScope { async { work() }.await() } } catch (failure: Exception) { }
            }
            suspend fun relays() = coroutineScope {
                val task = async { work() }
                try { task.await() } catch (failure: Exception) { throw failure }
            }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
