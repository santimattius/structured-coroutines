package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.DOT_QUALIFIED_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtFunctionLiteral
import org.jetbrains.kotlin.psi.KtLambdaArgument
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression

internal class BlockingCallInFlowRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:blocking-call-in-flow"),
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

        val block = expression.parent as? KtBlockExpression ?: return
        val function = block.parent as? KtFunctionLiteral ?: return
        val lambda = function.parent as? KtLambdaExpression ?: return
        val argument = lambda.parent as? KtLambdaArgument ?: return
        val builder = argument.parent as? KtCallExpression ?: return
        if (builder.matchesWrittenCallee(FLOW)) {
            emit(node.startOffset, "[FLOW_001] Avoid Thread.sleep in flow builders; use delay or move blocking work off the collector context.")
        }
    }

    private companion object {
        val JAVA_THREAD = setOf("java.lang.Thread")
        val FLOW = setOf("kotlinx.coroutines.flow.flow")
    }
}
