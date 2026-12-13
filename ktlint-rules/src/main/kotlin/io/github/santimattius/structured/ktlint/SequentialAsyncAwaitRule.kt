package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.DOT_QUALIFIED_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression

internal class SequentialAsyncAwaitRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:sequential-async-await"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != DOT_QUALIFIED_EXPRESSION) return
        val expression = node.psi as? KtDotQualifiedExpression ?: return
        val await = expression.selectorExpression as? KtCallExpression ?: return
        if ((await.calleeExpression as? KtNameReferenceExpression)?.getReferencedName() != "await" ||
            await.valueArguments.isNotEmpty() || await.lambdaArguments.isNotEmpty()
        ) return
        val async = expression.receiverExpression.directCall() ?: return
        if (async.matchesCoroutineCallee("async")) {
            emit(node.startOffset, "[CONCUR_003] Call the suspend operation directly instead of immediately awaiting async.")
        }
    }
}
