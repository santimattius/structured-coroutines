package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.FOR
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtForExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtProperty

internal class FreshChannelDrainRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:fresh-channel-drain"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != FOR) return
        val loop = node.psi as? KtForExpression ?: return
        if ((loop.body as? KtBlockExpression)?.statements?.isEmpty() != true) return
        val receiver = (loop.loopRange as? KtNameReferenceExpression)?.getReferencedName() ?: return
        val block = loop.parent as? KtBlockExpression ?: return
        val channel = block.statements.getOrNull(block.statements.indexOf(loop) - 1) as? KtProperty ?: return
        if (channel.isVar || channel.hasDelegate() || channel.name != receiver) return
        val factory = channel.initializer?.directCall() ?: return
        if (factory.valueArguments.isEmpty() && factory.lambdaArguments.isEmpty() && factory.matchesWrittenCallee(CHANNEL)) {
            emit(node.startOffset, "[CHANNEL_001] Do not exhaustively iterate a fresh channel with no producer or close path.")
        }
    }

    private companion object {
        val CHANNEL = setOf("kotlinx.coroutines.channels.Channel")
    }
}
