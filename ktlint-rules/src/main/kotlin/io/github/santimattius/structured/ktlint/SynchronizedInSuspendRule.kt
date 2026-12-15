package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.CALL_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.lexer.KtTokens.SUSPEND_KEYWORD
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtFunction
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNamedFunction

internal class SynchronizedInSuspendRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:synchronized-in-suspend"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != CALL_EXPRESSION) return
        val call = node.psi as? KtCallExpression ?: return
        if (!call.matchesWrittenCallee(SYNCHRONIZED)) return
        val owner = generateSequence(call.parent) { it.parent }.firstOrNull {
            it is KtFunction || it is KtLambdaExpression || it is KtClassOrObject
        } as? KtNamedFunction ?: return
        if (owner.name != null && owner.hasModifier(SUSPEND_KEYWORD) &&
            owner.bodyExpression?.textRange?.contains(call.textRange) == true
        ) {
            emit(node.startOffset, "[CONCUR_001] Avoid synchronized in suspend functions; prefer a coroutine-friendly locking strategy.")
        }
    }

    private companion object {
        val SYNCHRONIZED = setOf("kotlin.synchronized")
    }
}
