package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.CALL_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtCallExpression

internal class RedundantLaunchInCoroutineScopeRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:redundant-launch-in-coroutine-scope"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != CALL_EXPRESSION) return
        val scope = node.psi as? KtCallExpression ?: return
        if (!scope.matchesCoroutineCallee("coroutineScope")) return
        val block = scope.lambdaArguments.singleOrNull()?.getLambdaExpression()?.bodyExpression ?: return
        val launch = block.statements.singleOrNull() as? KtCallExpression ?: return
        if (launch.matchesCoroutineCallee("launch")) {
            emit(launch.node.startOffset, "[RUNBLOCK_001] Run the work directly instead of launching the sole child in coroutineScope.")
        }
    }
}
