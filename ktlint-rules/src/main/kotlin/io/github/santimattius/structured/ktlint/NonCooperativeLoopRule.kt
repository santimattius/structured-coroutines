package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.WHILE
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.lexer.KtTokens.SUSPEND_KEYWORD
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtWhileExpression

internal class NonCooperativeLoopRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:non-cooperative-loop"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != WHILE) return
        val loop = node.psi as? KtWhileExpression ?: return
        if (loop.condition?.text != "true") return
        val enclosingBlock = loop.parent as? KtBlockExpression ?: return
        val owner = enclosingBlock.parent as? KtNamedFunction ?: return
        if (!owner.hasModifier(SUSPEND_KEYWORD) || owner.bodyExpression != enclosingBlock) return
        val body = loop.body as? KtBlockExpression ?: return
        if (body.statements.isEmpty()) {
            emit(node.startOffset, "[CANCEL_001] Make this infinite spin loop cooperative with cancellation.")
            return
        }
        val sleep = body.statements.singleOrNull() as? KtDotQualifiedExpression ?: return
        val call = sleep.selectorExpression as? KtCallExpression ?: return
        if ((call.calleeExpression as? KtNameReferenceExpression)?.getReferencedName() != "sleep") return
        val receiver = sleep.receiverExpression
        if (receiver.matchesWrittenName(receiver.writtenQualifier(), JAVA_THREAD)) {
            emit(node.startOffset, "[CANCEL_002] Use cancellation-aware delay instead of Thread.sleep in a repeating loop.")
        }
    }

    private companion object {
        val JAVA_THREAD = setOf("java.lang.Thread")
    }
}
