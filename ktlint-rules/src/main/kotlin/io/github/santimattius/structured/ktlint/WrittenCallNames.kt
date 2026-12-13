package io.github.santimattius.structured.ktlint

import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtQualifiedExpression

internal fun KtCallExpression.matchesWrittenCallee(allowed: Set<String>): Boolean {
    val callee = (calleeExpression as? KtNameReferenceExpression)?.getReferencedName() ?: return false
    val qualified = (parent as? KtQualifiedExpression)?.takeIf { it.selectorExpression == this }
    val name = if (qualified == null) {
        callee
    } else {
        val prefix = (qualified as? KtDotQualifiedExpression)?.receiverExpression?.writtenQualifier() ?: return false
        "$prefix.$callee"
    }
    return matchesWrittenName(name, allowed)
}

internal fun KtCallExpression.matchesImportedSelector(allowed: Set<String>): Boolean {
    val name = (calleeExpression as? KtNameReferenceExpression)?.getReferencedName()
    return matchesWrittenName(name, allowed)
}

internal fun KtExpression.writtenQualifier(): String? = when (this) {
    is KtNameReferenceExpression -> getReferencedName()
    is KtDotQualifiedExpression -> receiverExpression.writtenQualifier()?.let { prefix ->
        (selectorExpression as? KtNameReferenceExpression)?.let { "$prefix.${it.getReferencedName()}" }
    }
    else -> null
}
