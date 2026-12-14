package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.CALL_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtFunctionLiteral
import org.jetbrains.kotlin.psi.KtLambdaArgument
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression

internal class RedundantWithContextRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:redundant-with-context"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != CALL_EXPRESSION) return
        val inner = node.psi as? KtCallExpression ?: return
        val dispatcher = inner.explicitDispatcher() ?: return
        val statement = inner.directStatement() ?: return
        val block = statement.parent as? KtBlockExpression ?: return
        val function = block.parent as? KtFunctionLiteral ?: return
        val lambda = function.parent as? KtLambdaExpression ?: return
        val argument = lambda.parent as? KtLambdaArgument ?: return
        val outer = argument.parent as? KtCallExpression ?: return
        if (outer.explicitDispatcher() == dispatcher) {
            emit(statement.node.startOffset, "[CONCUR_004] Remove the redundant withContext switch to the same dispatcher.")
        }
    }

    private fun KtCallExpression.explicitDispatcher(): String? {
        if (!matchesCoroutineCallee("withContext")) return null
        val argument = valueArguments.firstOrNull { it.getArgumentName()?.asName?.asString() == "context" }
            ?: valueArguments.firstOrNull()?.takeUnless { it.isNamed() }
            ?: return null
        return when (val expression = argument.getArgumentExpression()) {
            is KtDotQualifiedExpression -> {
                if (!expression.receiverExpression.matchesCoroutineReference("Dispatchers")) return null
                (expression.selectorExpression as? KtNameReferenceExpression)?.getReferencedName()
                    ?.takeIf { it in DISPATCHERS }
            }
            is KtNameReferenceExpression -> DISPATCHERS.firstOrNull {
                expression.matchesCoroutineReference("Dispatchers.$it")
            }
            else -> null
        }
    }

    private companion object {
        val DISPATCHERS = setOf("Default", "IO", "Main", "Unconfined")
    }
}
