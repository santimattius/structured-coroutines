package io.github.santimattius.structured.ktlint

import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtElement
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtFunction
import org.jetbrains.kotlin.psi.KtNamedDeclaration
import org.jetbrains.kotlin.psi.KtNullableType
import org.jetbrains.kotlin.psi.KtTypeElement
import org.jetbrains.kotlin.psi.KtTypeParameterListOwner
import org.jetbrains.kotlin.psi.KtUserType

internal fun KtTypeElement?.explicitName(): String? = when (this) {
    is KtUserType -> {
        referencedName?.let { name ->
            qualifier?.explicitName()?.let { prefix -> "$prefix.$name" } ?: name
        }
    }
    is KtNullableType -> innerType.explicitName()
    else -> null
}

/** Checks written names, without assuming compiler resolution for wildcard imports or inherited declarations. */
internal fun KtElement.matchesWrittenName(name: String?, allowed: Set<String>): Boolean {
    if (name == null) return false
    val imports = containingKtFile.importDirectives
    if ('.' in name) {
        if (name !in allowed) return false
        val root = name.substringBefore('.')
        return !hasLexicalBinding(root) && imports.none {
            !it.isAllUnder && (it.aliasName ?: it.importedFqName?.shortName()?.asString()) == root
        }
    }
    return imports.any {
        !it.isAllUnder && it.importedFqName?.asString() in allowed &&
            (it.aliasName ?: it.importedFqName?.shortName()?.asString()) == name
    } && !hasLexicalBinding(name)
}

internal fun KtElement.hasLexicalBinding(name: String): Boolean =
    generateSequence(parent) { it.parent }.any { scope ->
        (scope is KtTypeParameterListOwner && scope.typeParameters.any { it.name == name }) ||
            when (scope) {
                is KtFile -> scope.declarations.any { it.name == name }
                is KtClassOrObject -> scope.name == name || scope.declarations.any { it.name == name }
                is KtFunction -> scope.valueParameters.any { it.name == name }
                is KtBlockExpression -> scope.statements.filterIsInstance<KtNamedDeclaration>().any {
                    it.name == name && it.textOffset < textOffset
                }
                else -> false
            }
    }
