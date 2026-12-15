package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.DOT_QUALIFIED_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedDeclaration
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtNullableType

internal class ReuseCancelledScopeRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:reuse-cancelled-scope"),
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
        if (!call.matchesImportedSelector(BUILDERS)) return
        val receiver = expression.receiverName() ?: return
        val block = expression.parent as? KtBlockExpression ?: return
        val owner = block.parent as? KtNamedFunction ?: return
        if (owner.bodyExpression != block) return
        val type = owner.valueParameters.singleOrNull { it.name == receiver }?.typeReference ?: return
        if (type.typeElement is KtNullableType || !type.matchesWrittenName(type.typeElement.explicitName(), SCOPE)) return
        val index = block.statements.indexOf(expression)
        if (index < 1) return
        val previous = block.statements[index - 1] as? KtDotQualifiedExpression ?: return
        if (previous.receiverName() != receiver) return
        val cancel = previous.selectorExpression as? KtCallExpression ?: return
        if (!cancel.matchesImportedSelector(CANCEL)) return
        if (block.statements.take(index).filterIsInstance<KtNamedDeclaration>().any { it.name == receiver }) return
        emit(node.startOffset, "[CANCEL_005] Do not start work on an already cancelled CoroutineScope.")
    }

    private fun KtDotQualifiedExpression.receiverName(): String? =
        (receiverExpression as? KtNameReferenceExpression)?.getReferencedName()

    private companion object {
        val BUILDERS = setOf("kotlinx.coroutines.launch", "kotlinx.coroutines.async")
        val CANCEL = setOf("kotlinx.coroutines.cancel")
        val SCOPE = setOf("kotlinx.coroutines.CoroutineScope")
    }
}
