package io.github.santimattius.structured.ktlint

import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtNamedFunction

private val COMPOSABLE = setOf("androidx.compose.runtime.Composable")

internal fun KtNamedFunction.explicitComposableBody(): KtBlockExpression? =
    if (name != null && annotationEntries.any { it.matchesWrittenName(it.typeReference?.typeElement.explicitName(), COMPOSABLE) }) {
        bodyExpression as? KtBlockExpression
    } else {
        null
    }
