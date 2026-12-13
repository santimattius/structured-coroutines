package io.github.santimattius.structured.ktlint

import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFunctionLiteral
import org.jetbrains.kotlin.psi.KtLambdaArgument
import org.jetbrains.kotlin.psi.KtLambdaExpression

internal fun KtExpression.directTrailingLambdaOwner(): KtCallExpression? {
    val block = parent as? KtBlockExpression ?: return null
    val literal = block.parent as? KtFunctionLiteral ?: return null
    val lambda = literal.parent as? KtLambdaExpression ?: return null
    val argument = lambda.parent as? KtLambdaArgument ?: return null
    return argument.parent as? KtCallExpression
}
