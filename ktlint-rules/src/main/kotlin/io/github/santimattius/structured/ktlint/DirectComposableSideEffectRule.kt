package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.FUN
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction

internal class DirectComposableSideEffectRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:direct-composable-side-effect"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != FUN) return
        val function = node.psi as? KtNamedFunction ?: return
        val body = function.explicitComposableBody() ?: return
        for (statement in body.statements) {
            val expression = statement as? KtDotQualifiedExpression ?: continue
            val call = expression.selectorExpression as? KtCallExpression ?: continue
            val method = (call.calleeExpression as? KtNameReferenceExpression)?.getReferencedName()
            if (method !in LOG_METHODS) continue
            val logger = expression.receiverExpression
            if (logger.matchesWrittenName(logger.writtenQualifier(), ANDROID_LOG)) {
                emit(expression.node.startOffset, "[COMPOSE_003] Move logging out of the composition body and into an appropriate effect.")
            }
        }
    }

    private companion object {
        val LOG_METHODS = setOf("v", "d", "i", "w", "e", "wtf", "println")
        val ANDROID_LOG = setOf("android.util.Log")
    }
}
