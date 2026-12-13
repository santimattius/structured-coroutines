package io.github.santimattius.structured.ktlint

import io.github.ktlint.core.rule.engine.api.Code
import io.github.ktlint.core.rule.engine.api.KtLintRuleEngine
import io.github.ktlint.core.rule.engine.api.LintError
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2Provider
import io.github.ktlint.core.rule.engine.core.api.editorconfig.RuleExecution
import io.github.ktlint.core.rule.engine.core.api.editorconfig.createRuleExecutionEditorConfigProperty
import io.github.ktlint.core.test.KtLintAssertThat.Companion.assertThatRuleBuilder
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SideEffectInFlowMapRuleTest {
    private val property = RuleId("$RULE_SET_ID:side-effect-in-flow-map").createRuleExecutionEditorConfigProperty()
    private val positive = """
        import android.util.Log as Logger
        import kotlinx.coroutines.flow.flowOf
        import kotlinx.coroutines.flow.map as transform

        fun values() = flowOf(1).transform {
            Logger.d("values", "mapping")
            it + 1
        }
    """.trimIndent()

    @Test
    fun `reports direct logging only when explicitly enabled`() {
        assertThatRuleBuilder { SideEffectInFlowMapRule() }
            .withEditorConfigOverride(property to RuleExecution.ENABLED)
            .assertThat()(positive)
            .hasLintViolationWithoutAutoCorrect(6, 5, "[FLOW_008] Move logging out of Flow map and into onEach.")
    }

    @Test
    fun `does not report without an opt-in`() {
        // The rule assertion helper enables the rule under test; exercise the unconfigured engine instead.
        val engine = KtLintRuleEngine(ruleProviders = setOf(RuleV2Provider { SideEffectInFlowMapRule() }))
        val findings = mutableListOf<LintError>()
        engine.lint(Code.fromSnippet(positive)) { findings.add(it) }
        assertEquals(emptyList<LintError>(), findings)
    }

    @Test
    fun `ignores pure transformations and other receivers when enabled`() {
        assertThatRuleBuilder { SideEffectInFlowMapRule() }
            .withEditorConfigOverride(property to RuleExecution.ENABLED)
            .assertThat()(
                """
                import android.util.Log
                import kotlinx.coroutines.flow.flowOf
                import kotlinx.coroutines.flow.map
                import kotlinx.coroutines.flow.onEach

                fun pure() = flowOf(1).map { it + 1 }
                fun logging() = flowOf(1).onEach { Log.d("values", "logging") }.map { it + 1 }
                fun list() = listOf(1).map { Log.d("values", "mapping"); it + 1 }
                fun shadow(Log: Other) = flowOf(1).map { Log.d("values", "mapping"); it + 1 }
                """.trimIndent(),
            ).hasNoLintViolations()
    }
}
