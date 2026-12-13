package io.github.santimattius.structured.ktlint

import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtFunction
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedDeclaration
import org.jetbrains.kotlin.psi.KtQualifiedExpression

private const val COROUTINES_PACKAGE = "kotlinx.coroutines"

internal fun KtExpression.matchesCoroutineReference(member: String): Boolean = when (this) {
    is KtNameReferenceExpression -> {
        val name = getReferencedName()
        containingKtFile.importDirectives.any {
            !it.isAllUnder && it.importedFqName?.asString() == "$COROUTINES_PACKAGE.$member" &&
                (it.aliasName ?: member.substringAfterLast('.')) == name
        } && !hasVisibleDeclaration(name)
    }
    is KtDotQualifiedExpression -> qualifiedName() == "$COROUTINES_PACKAGE.$member" &&
        !hasVisibleDeclaration("kotlinx") && containingKtFile.importDirectives.none {
            !it.isAllUnder && (it.aliasName ?: it.importedFqName?.shortName()?.asString()) == "kotlinx"
        }
    else -> false
}

internal fun KtCallExpression.matchesCoroutineCallee(member: String): Boolean {
    val callee = calleeExpression ?: return false
    val qualified = (parent as? KtQualifiedExpression)?.takeIf { it.selectorExpression == this }
    if (qualified == null) return callee.matchesCoroutineReference(member)
    // A selector on an arbitrary receiver may resolve to a same-named member instead of an extension.
    return qualified is KtDotQualifiedExpression &&
        qualified.receiverExpression.qualifiedName() == COROUTINES_PACKAGE &&
        (callee as? KtNameReferenceExpression)?.getReferencedName() == member &&
        !hasVisibleDeclaration("kotlinx") && containingKtFile.importDirectives.none {
            !it.isAllUnder && (it.aliasName ?: it.importedFqName?.shortName()?.asString()) == "kotlinx"
        }
}

internal fun KtExpression.directCall(): KtCallExpression? = when (this) {
    is KtCallExpression -> this
    is KtDotQualifiedExpression -> selectorExpression as? KtCallExpression
    else -> null
}

private fun KtExpression.qualifiedName(): String? = when (this) {
    is KtNameReferenceExpression -> getReferencedName()
    is KtDotQualifiedExpression -> receiverExpression.qualifiedName()?.let { receiver ->
        (selectorExpression as? KtNameReferenceExpression)?.let { "$receiver.${it.getReferencedName()}" }
    }
    else -> null
}

// Conservative lexical check; there is no compiler symbol information in the ktlint AST.
private fun KtExpression.hasVisibleDeclaration(name: String): Boolean =
    generateSequence(parent) { it.parent }.any { scope ->
        when (scope) {
            is KtFunction -> scope.valueParameters.any { it.name == name }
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
