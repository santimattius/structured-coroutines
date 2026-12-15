package io.github.santimattius.structured.ktlint

import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtQualifiedExpression

internal fun KtCallExpression.directStatement(): KtExpression? {
    val statement = (parent as? KtQualifiedExpression)?.takeIf { it.selectorExpression == this } ?: this
    return statement.takeIf { it.parent is KtBlockExpression }
}
