package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.DOT_QUALIFIED_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtForExpression
import org.jetbrains.kotlin.psi.KtFunction
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedDeclaration

internal class GlobalScopeUsageRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:global-scope-usage"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != DOT_QUALIFIED_EXPRESSION) return
        val expression = node.psi as? KtDotQualifiedExpression ?: return
        val selector = expression.selectorExpression as? KtCallExpression ?: return
        val operation = (selector.calleeExpression as? KtNameReferenceExpression)?.getReferencedName()
        if (operation != "launch" && operation != "async") return

        val receiver = expression.receiverExpression
        val isGlobalScope = when (receiver) {
            is KtDotQualifiedExpression ->
                receiver.qualifiedName() == GLOBAL_SCOPE && !expression.hasVisibleDeclaration("kotlinx")
            is KtNameReferenceExpression -> {
                val name = receiver.getReferencedName()
                expression.containingKtFile.importDirectives.any {
                    !it.isAllUnder && it.importedFqName?.asString() == GLOBAL_SCOPE &&
                        (it.aliasName ?: "GlobalScope") == name
                } && !expression.hasVisibleDeclaration(name)
            }
            else -> false
        }
        if (isGlobalScope) {
            emit(receiver.textOffset, "[SCOPE_001] Avoid GlobalScope; use a structured or lifecycle-owned scope instead.")
        }
    }

    private fun KtExpression.qualifiedName(): String? = when (this) {
        is KtNameReferenceExpression -> getReferencedName()
        is KtDotQualifiedExpression -> receiverExpression.qualifiedName()?.let { receiver ->
            (selectorExpression as? KtNameReferenceExpression)?.let { "$receiver.${it.getReferencedName()}" }
        }
        else -> null
    }

    // This is a syntax check, not symbol resolution. Prefer missing an ambiguous name to reporting it.
    private fun KtExpression.hasVisibleDeclaration(name: String): Boolean =
        generateSequence(parent) { it.parent }.any { scope ->
            when (scope) {
                is KtFunction -> scope.valueParameters.any { it.name == name }
                is KtForExpression -> scope.loopParameter?.name == name &&
                    scope.body?.textRange?.contains(textOffset) == true
                is KtBlockExpression -> scope.statements.filterIsInstance<KtNamedDeclaration>().any {
                    it.name == name && it.textOffset < textOffset
                }
                is KtClass -> scope.primaryConstructorParameters.any { it.name == name } ||
                    scope.declarations.any { it.name == name }
                is KtClassOrObject -> scope.declarations.any { it.name == name }
                is KtFile -> scope.declarations.any { it.name == name }
                else -> false
            }
        }

    private companion object {
        const val GLOBAL_SCOPE = "kotlinx.coroutines.GlobalScope"
    }
}
