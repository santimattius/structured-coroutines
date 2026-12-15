package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.CALL_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression

internal class OpenCallbackFlowRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:open-callback-flow"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != CALL_EXPRESSION) return
        val flow = node.psi as? KtCallExpression ?: return
        if (!flow.matchesWrittenCallee(CALLBACK_FLOW)) return
        val block = flow.lambdaArguments.singleOrNull()?.getLambdaExpression()?.bodyExpression ?: return
        if (block.statements.isEmpty() || block.statements.singleOrNull().isOnlyLiteralSend()) {
            emit(node.startOffset, "[INTEROP_002] Do not return from callbackFlow with its channel open; close it or use awaitClose for callbacks.")
        }
    }

    private fun KtExpression?.isOnlyLiteralSend(): Boolean {
        val call = this as? KtCallExpression ?: return false
        val callee = call.calleeExpression as? KtNameReferenceExpression ?: return false
        if (callee.getReferencedName() != "trySend" || callee.hasLexicalBinding("trySend")) return false
        if (callee.containingKtFile.importDirectives.any {
                (it.aliasName ?: it.importedFqName?.shortName()?.asString()) == "trySend"
            }
        ) return false
        return call.valueArguments.singleOrNull()?.getArgumentExpression() is KtConstantExpression &&
            call.lambdaArguments.isEmpty()
    }

    private companion object {
        val CALLBACK_FLOW = setOf("kotlinx.coroutines.flow.callbackFlow")
    }
}
