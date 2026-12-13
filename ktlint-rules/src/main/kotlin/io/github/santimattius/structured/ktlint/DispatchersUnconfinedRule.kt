package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.DOT_QUALIFIED_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.ElementType.REFERENCE_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtImportDirective
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtQualifiedExpression

internal class DispatchersUnconfinedRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:dispatchers-unconfined"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != DOT_QUALIFIED_EXPRESSION && node.elementType != REFERENCE_EXPRESSION) return
        val expression = node.psi
        if (generateSequence(expression.parent) { it.parent }.any { it is KtImportDirective }) return
        val unconfined = when (expression) {
            is KtDotQualifiedExpression ->
                (expression.selectorExpression as? KtNameReferenceExpression)?.getReferencedName() == "Unconfined" &&
                    expression.receiverExpression.matchesCoroutineReference("Dispatchers")
            is KtNameReferenceExpression ->
                (expression.parent as? KtQualifiedExpression)?.selectorExpression != expression &&
                    expression.matchesCoroutineReference("Dispatchers.Unconfined")
            else -> false
        }
        if (unconfined) {
            emit(node.startOffset, "[DISPATCH_003] Avoid Dispatchers.Unconfined; choose a dispatcher appropriate to the work.")
        }
    }
}
