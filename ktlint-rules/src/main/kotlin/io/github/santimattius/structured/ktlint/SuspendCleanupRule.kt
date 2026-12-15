package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.CALL_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.lexer.KtTokens.SUSPEND_KEYWORD
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtFinallySection
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtTryExpression

internal class SuspendCleanupRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:suspend-cleanup-without-non-cancellable"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != CALL_EXPRESSION) return
        val call = node.psi as? KtCallExpression ?: return
        if (!call.matchesCoroutineCallee("delay") && !call.matchesCoroutineCallee("yield")) return
        val statement = call.directStatement() ?: return
        val section = statement.parent.parent as? KtFinallySection ?: return
        val attempt = section.parent as? KtTryExpression ?: return
        val body = attempt.parent as? KtBlockExpression ?: return
        val owner = body.parent as? KtNamedFunction ?: return
        if (owner.bodyExpression == body && owner.hasModifier(SUSPEND_KEYWORD)) {
            emit(statement.node.startOffset, "[CANCEL_004] Wrap suspend cleanup in withContext(NonCancellable).")
        }
    }
}
