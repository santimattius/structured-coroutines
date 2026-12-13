package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.DOT_QUALIFIED_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression

internal class SideEffectInFlowMapRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:side-effect-in-flow-map"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
), RuleV2.Experimental {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != DOT_QUALIFIED_EXPRESSION) return
        val chain = node.psi as? KtDotQualifiedExpression ?: return
        val map = chain.selectorExpression as? KtCallExpression ?: return
        if (!map.matchesImportedSelector(FLOW_MAP)) return
        if (chain.receiverExpression.directCall()?.matchesWrittenCallee(FLOW_OF) != true) return
        val block = map.lambdaArguments.singleOrNull()?.getLambdaExpression()?.bodyExpression ?: return
        for (statement in block.statements.dropLast(1)) {
            val expression = statement as? KtDotQualifiedExpression ?: continue
            val call = expression.selectorExpression as? KtCallExpression ?: continue
            val method = (call.calleeExpression as? KtNameReferenceExpression)?.getReferencedName()
            if (method !in LOG_METHODS) continue
            val receiver = expression.receiverExpression
            if (receiver.matchesWrittenName(receiver.writtenQualifier(), ANDROID_LOG)) {
                emit(expression.node.startOffset, "[FLOW_008] Move logging out of Flow map and into onEach.")
            }
        }
    }

    private companion object {
        val FLOW_OF = setOf("kotlinx.coroutines.flow.flowOf")
        val FLOW_MAP = setOf("kotlinx.coroutines.flow.map")
        val ANDROID_LOG = setOf("android.util.Log")
        val LOG_METHODS = setOf("v", "d", "i", "w", "e", "wtf", "println")
    }
}
