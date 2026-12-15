package io.github.santimattius.structured.ktlint

import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression

internal fun KtCallExpression.explicitCoroutineScopeBlock(): KtBlockExpression? =
    if (matchesCoroutineCallee("coroutineScope")) lambdaArguments.singleOrNull()?.getLambdaExpression()?.bodyExpression
    else null
