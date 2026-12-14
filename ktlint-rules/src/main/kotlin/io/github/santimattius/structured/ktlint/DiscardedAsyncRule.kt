package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.CALL_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtNamedFunction

internal class DiscardedAsyncRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:discarded-async"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != CALL_EXPRESSION) return
        val call = node.psi as? KtCallExpression ?: return
        val block = call.parent as? KtBlockExpression ?: return
        val function = block.parent as? KtNamedFunction ?: return
        if (function.bodyExpression != block || !call.matchesCoroutineCallee("async")) return
        emit(node.startOffset, "[SCOPE_002] Do not discard the result of async.")
    }
}
