package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.CALL_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.lexer.KtTokens.PLUSPLUS
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtPostfixExpression
import org.jetbrains.kotlin.psi.KtProperty

internal class SiblingDispatchersRaceRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:sibling-dispatchers-race"),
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
        for (statements in block.statements.windowed(3)) {
            val counter = statements[0] as? KtProperty ?: continue
            val name = counter.name ?: continue
            if (!counter.isVar || counter.hasDelegate() || (counter.initializer as? KtConstantExpression)?.text != "0") continue
            val first = (statements[1] as? KtCallExpression)?.defaultDispatcherIncrement() ?: continue
            val second = (statements[2] as? KtCallExpression)?.defaultDispatcherIncrement() ?: continue
            if (first.counterName() == name && second.counterName() == name) {
                emit(second.node.startOffset, "[CONCUR_002] Sibling coroutines update the same local variable on Dispatchers.Default; use synchronization or confinement.")
            }
        }
    }

    private fun KtCallExpression.defaultDispatcherIncrement(): KtPostfixExpression? {
        if (!matchesCoroutineCallee("launch")) return null
        val context = valueArgumentList?.arguments?.singleOrNull() ?: return null
        if (context.isNamed() && context.getArgumentName()?.asName?.asString() != "context") return null
        val dispatcher = context.getArgumentExpression() ?: return null
        val default = when (dispatcher) {
            is KtDotQualifiedExpression -> dispatcher.receiverExpression.matchesCoroutineReference("Dispatchers") &&
                (dispatcher.selectorExpression as? KtNameReferenceExpression)?.getReferencedName() == "Default"
            is KtNameReferenceExpression -> dispatcher.matchesCoroutineReference("Dispatchers.Default")
            else -> false
        }
        if (!default) return null
        val statements = lambdaArguments.singleOrNull()?.getLambdaExpression()?.bodyExpression?.statements ?: return null
        return (statements.singleOrNull() as? KtPostfixExpression)?.takeIf { it.operationToken == PLUSPLUS }
    }

    private fun KtPostfixExpression.counterName(): String? = (baseExpression as? KtNameReferenceExpression)?.getReferencedName()
}
