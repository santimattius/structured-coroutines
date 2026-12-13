package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.PROPERTY
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.lexer.KtTokens.INTERNAL_KEYWORD
import org.jetbrains.kotlin.lexer.KtTokens.PRIVATE_KEYWORD
import org.jetbrains.kotlin.lexer.KtTokens.PROTECTED_KEYWORD
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtModifierListOwner
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtProperty

internal class PublicMutableFlowRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:public-mutable-flow"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != PROPERTY) return
        val property = node.psi as? KtProperty ?: return
        if (!property.isPublicApi()) return
        val type = property.typeReference
        val matched = if (type != null) {
            type.matchesWrittenName(type.typeElement.explicitName(), MUTABLE_FLOWS)
        } else {
            val initializer = property.initializer ?: return
            initializer.matchesWrittenName(initializer.directFactoryName(), MUTABLE_FLOWS)
        }
        if (matched) {
            emit(property.textOffset, "[FLOW_010] Expose a read-only flow and keep its mutable counterpart private.")
        }
    }

    private fun KtProperty.isPublicApi(): Boolean {
        if (isNonPublic()) return false
        var container = parent
        while (container is KtClassBody) {
            val owner = container.parent as? KtClassOrObject ?: return false
            if (owner.name == null || owner.isNonPublic()) return false
            container = owner.parent
        }
        return container is KtFile
    }

    private fun KtModifierListOwner.isNonPublic(): Boolean =
        hasModifier(PRIVATE_KEYWORD) || hasModifier(INTERNAL_KEYWORD) || hasModifier(PROTECTED_KEYWORD)

    private fun KtExpression.directFactoryName(): String? = when (this) {
        is KtCallExpression -> (calleeExpression as? KtNameReferenceExpression)?.getReferencedName()
        is KtDotQualifiedExpression -> receiverExpression.writtenQualifier()?.let { prefix ->
            val call = selectorExpression as? KtCallExpression
            (call?.calleeExpression as? KtNameReferenceExpression)?.let { "$prefix.${it.getReferencedName()}" }
        }
        else -> null
    }

    private fun KtExpression.writtenQualifier(): String? = when (this) {
        is KtNameReferenceExpression -> getReferencedName()
        is KtDotQualifiedExpression -> receiverExpression.writtenQualifier()?.let { prefix ->
            (selectorExpression as? KtNameReferenceExpression)?.let { "$prefix.${it.getReferencedName()}" }
        }
        else -> null
    }

    private companion object {
        val MUTABLE_FLOWS = setOf("kotlinx.coroutines.flow.MutableStateFlow", "kotlinx.coroutines.flow.MutableSharedFlow")
    }
}
