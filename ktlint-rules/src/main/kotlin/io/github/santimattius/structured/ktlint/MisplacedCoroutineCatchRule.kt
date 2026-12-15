package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.CALL_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtTryExpression

internal class MisplacedCoroutineCatchRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:misplaced-coroutine-catch"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != CALL_EXPRESSION) return
        val scope = node.psi as? KtCallExpression ?: return
        val block = scope.explicitCoroutineScopeBlock() ?: return
        for ((previous, current) in block.statements.zipWithNext()) {
            val child = previous as? KtProperty ?: continue
            if (child.isVar || child.hasDelegate()) continue
            val initializer = child.initializer as? KtCallExpression ?: continue
            if (!initializer.matchesCoroutineCallee("async")) continue
            val attempt = current as? KtTryExpression ?: continue
            val await = attempt.tryBlock.statements.singleOrNull() as? KtDotQualifiedExpression ?: continue
            val receiver = await.receiverExpression as? KtNameReferenceExpression ?: continue
            if (receiver.getReferencedName() != child.name) continue
            val call = await.selectorExpression as? KtCallExpression ?: continue
            if ((call.calleeExpression as? KtNameReferenceExpression)?.getReferencedName() != "await" ||
                call.valueArguments.isNotEmpty() || call.lambdaArguments.isNotEmpty()
            ) continue
            val clause = attempt.catchClauses.singleOrNull() ?: continue
            val catchBody = clause.catchBody as? KtBlockExpression ?: continue
            if (catchBody.statements.isNotEmpty() || attempt.finallyBlock != null) continue
            val type = clause.catchParameter?.typeReference ?: continue
            if (type.matchesWrittenName(type.typeElement.explicitName(), GENERAL_EXCEPTIONS)) {
                emit(attempt.node.startOffset, "[EXCEPT_004] Handle child failure outside coroutineScope or use supervisorScope; catching only await does not isolate it.")
            }
        }
    }

    private companion object {
        val GENERAL_EXCEPTIONS = setOf("kotlin.Exception", "java.lang.Exception", "kotlin.Throwable", "java.lang.Throwable")
    }
}
