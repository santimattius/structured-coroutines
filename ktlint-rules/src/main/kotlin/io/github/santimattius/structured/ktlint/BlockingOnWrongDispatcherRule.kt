package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.DOT_QUALIFIED_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression

internal class BlockingOnWrongDispatcherRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:blocking-on-wrong-dispatcher"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != DOT_QUALIFIED_EXPRESSION) return
        val expression = node.psi as? KtDotQualifiedExpression ?: return
        val call = expression.selectorExpression as? KtCallExpression ?: return
        if ((call.calleeExpression as? KtNameReferenceExpression)?.getReferencedName() != "sleep") return
        val receiver = expression.receiverExpression
        if (!receiver.matchesWrittenName(receiver.writtenQualifier(), JAVA_THREAD)) return
        val switch = expression.directTrailingLambdaOwner() ?: return
        if (!switch.matchesCoroutineCallee("withContext")) return
        val argument = switch.valueArguments.firstOrNull { it.getArgumentName()?.asName?.asString() == "context" }
            ?: switch.valueArguments.firstOrNull()?.takeUnless { it.isNamed() }
            ?: return
        val known = when (val dispatcher = argument.getArgumentExpression()) {
            is KtNameReferenceExpression -> DISPATCHERS.any { dispatcher.matchesCoroutineReference("Dispatchers.$it") }
            is KtDotQualifiedExpression -> dispatcher.receiverExpression.matchesCoroutineReference("Dispatchers") &&
                (dispatcher.selectorExpression as? KtNameReferenceExpression)?.getReferencedName() in DISPATCHERS
            else -> false
        }
        if (known) {
            emit(expression.node.startOffset, "[DISPATCH_001] Move blocking Thread.sleep off Main or Default, or use delay instead.")
        }
    }

    private companion object {
        val JAVA_THREAD = setOf("java.lang.Thread")
        val DISPATCHERS = setOf("Main", "Default")
    }
}
