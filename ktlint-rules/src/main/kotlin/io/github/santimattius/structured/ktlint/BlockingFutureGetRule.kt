package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.DOT_QUALIFIED_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.lexer.KtTokens.SUSPEND_KEYWORD
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedDeclaration
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtNullableType
import org.jetbrains.kotlin.psi.KtReturnExpression

internal class BlockingFutureGetRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:blocking-future-get"),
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
        if ((call.calleeExpression as? KtNameReferenceExpression)?.getReferencedName() != "get" ||
            call.valueArguments.isNotEmpty() || call.lambdaArguments.isNotEmpty()
        ) return
        val receiver = (expression.receiverExpression as? KtNameReferenceExpression)?.getReferencedName() ?: return
        val statement = (expression.parent as? KtReturnExpression)?.takeIf { it.returnedExpression == expression }
            ?: expression
        val block = statement.parent as? KtBlockExpression
        val owner = (block?.parent ?: statement.parent) as? KtNamedFunction ?: return
        if (!owner.hasModifier(SUSPEND_KEYWORD) || owner.bodyExpression != (block ?: statement)) return
        if (block?.statements?.filterIsInstance<KtNamedDeclaration>()?.any {
                it.name == receiver && it.textOffset < expression.textOffset
            } == true
        ) return
        val type = owner.valueParameters.singleOrNull { it.name == receiver }?.typeReference ?: return
        if (type.typeElement is KtNullableType || !type.matchesWrittenName(type.typeElement.explicitName(), JAVA_FUTURE)) return
        emit(node.startOffset, "[INTEROP_004] Avoid blocking Future.get() in a suspend function; use a coroutine-compatible bridge.")
    }

    private companion object {
        val JAVA_FUTURE = setOf("java.util.concurrent.Future", "java.util.concurrent.CompletableFuture")
    }
}
