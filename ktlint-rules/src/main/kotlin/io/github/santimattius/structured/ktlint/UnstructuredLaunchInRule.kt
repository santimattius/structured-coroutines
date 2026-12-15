package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.DOT_QUALIFIED_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression

internal class UnstructuredLaunchInRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:unstructured-launch-in"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != DOT_QUALIFIED_EXPRESSION) return
        val expression = node.psi as? KtDotQualifiedExpression ?: return
        val launchIn = expression.selectorExpression as? KtCallExpression ?: return
        if (!launchIn.matchesImportedSelector(LAUNCH_IN)) return
        val flow = expression.receiverExpression.directCall() ?: return
        if (!flow.matchesWrittenCallee(FLOW_BUILDERS)) return
        val arguments = launchIn.valueArguments
        val scopeArgument = arguments.firstOrNull { it.getArgumentName()?.asName?.asString() == "scope" }
            ?: arguments.firstOrNull()?.takeUnless { it.isNamed() }
            ?: return
        val scopeExpression = scopeArgument.getArgumentExpression() ?: return
        val message = when {
            scopeExpression.matchesCoroutineReference("GlobalScope") ->
                "[FLOW_007] Pass an existing structured scope to launchIn instead of using GlobalScope."
            scopeExpression.directCall()?.matchesCoroutineCallee("CoroutineScope") == true ->
                "[FLOW_007] Pass an existing structured scope to launchIn instead of creating an inline CoroutineScope."
            else -> return
        }
        emit(scopeExpression.node.startOffset, message)
    }

    private companion object {
        val LAUNCH_IN = setOf("kotlinx.coroutines.flow.launchIn")
        val FLOW_BUILDERS = setOf("kotlinx.coroutines.flow.flow", "kotlinx.coroutines.flow.flowOf")
    }
}
