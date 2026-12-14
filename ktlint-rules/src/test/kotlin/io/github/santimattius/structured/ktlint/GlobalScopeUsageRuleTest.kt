package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRule
import io.github.ktlint.core.test.LintViolation
import org.junit.jupiter.api.Test

class GlobalScopeUsageRuleTest {
    private val lint = assertThatRule { GlobalScopeUsageRule() }
    private val message = "[SCOPE_001] Avoid GlobalScope; use a structured or lifecycle-owned scope instead."

    @Test
    fun `reports launch on imported GlobalScope without autocorrect`() {
        lint("import kotlinx.coroutines.GlobalScope\n\nfun start() = GlobalScope.launch { }")
            .hasLintViolationWithoutAutoCorrect(3, 15, message)
    }

    @Test
    fun `reports async on fully qualified GlobalScope without autocorrect`() {
        lint("fun start() = kotlinx.coroutines.GlobalScope.async { }")
            .hasLintViolationWithoutAutoCorrect(1, 15, message)
    }

    @Test
    fun `reports an explicit GlobalScope import alias`() {
        lint("import kotlinx.coroutines.GlobalScope as Background\n\nfun start() = Background.launch { }")
            .hasLintViolationWithoutAutoCorrect(3, 15, message)
    }

    @Test
    fun `ignores a same named scope imported from another package`() {
        lint("import example.GlobalScope\n\nfun start() = GlobalScope.launch { }").hasNoLintViolations()
    }

    @Test
    fun `reports imported GlobalScope only before a local declaration shadows it`() {
        lint(
            """
            import kotlinx.coroutines.GlobalScope

            fun start(scope: CoroutineScope) {
                GlobalScope.launch { }
                val GlobalScope = scope
                GlobalScope.launch { }
            }
            """.trimIndent(),
        ).hasLintViolationWithoutAutoCorrect(4, 5, message)
    }

    @Test
    fun `ignores a scope parameter shadowing the imported object`() {
        lint("import kotlinx.coroutines.GlobalScope\n\nfun start(GlobalScope: CoroutineScope) = GlobalScope.launch { }")
            .hasNoLintViolations()
    }

    @Test
    fun `a for loop variable shadows imported GlobalScope only in the loop body`() {
        lint(
            """
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.GlobalScope
            import kotlinx.coroutines.async
            import kotlinx.coroutines.launch

            suspend fun start(scopes: List<CoroutineScope>) {
                for (GlobalScope in GlobalScope.async { scopes }.await()) {
                    GlobalScope.launch { }
                }
                GlobalScope.launch { }
            }
            """.trimIndent(),
        ).hasLintViolationsWithoutAutoCorrect(
            LintViolation(7, 25, message),
            LintViolation(10, 5, message),
        )
    }

    @Test
    fun `ignores a parameter shadowing the package of a qualified receiver`() {
        lint(
            """
            class Scope { fun launch(block: () -> Unit) = block() }
            class Coroutines(val GlobalScope: Scope)
            class Namespace(val coroutines: Coroutines)
            fun parameter(kotlinx: Namespace) = kotlinx.coroutines.GlobalScope.launch { }
            """.trimIndent(),
        ).hasNoLintViolations()
    }
}
