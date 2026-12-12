/**
 * Copyright 2026 Santiago Mattiauda
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 */

package io.github.santimattius.structured.lint.utils

import org.jetbrains.kotlin.psi.KtAnnotated
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtElement
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtValueArgument
import org.jetbrains.kotlin.psi.psiUtil.getParentOfType

fun KtFile.importsComposeRuntime(): Boolean =
    importDirectives.any {
        val fq = it.importedFqName?.asString().orEmpty()
        fq.startsWith("androidx.compose.runtime")
    }

fun KtFile.importsKotlinxCoroutinesFlow(): Boolean =
    importDirectives.any {
        val fq = it.importedFqName?.asString().orEmpty()
        fq.startsWith("kotlinx.coroutines.flow")
    }

/**
 * Kotlin PSI helpers for Jetpack Compose ([COMPOSE_001]).
 * Keep aligned with IntelliJ `ComposePsiUtils`.
 *
 * Import checks are top-level extensions so detectors use `ktFile.importsComposeRuntime()` (same style as `KotlinPsiLintUtils`).
 */
object ComposePsiUtils {

    private const val COMPOSABLE_FQN = "androidx.compose.runtime.Composable"
    private const val PREVIEW_FQN = "androidx.compose.ui.tooling.preview.Preview"
    private const val MULTI_PREVIEW_FQN = "androidx.compose.ui.tooling.preview.MultiPreview"

    /** True if `@Preview` / `@MultiPreview` is on an enclosing composable declaration/lambda. */
    fun hasPreviewAncestor(element: KtElement): Boolean {
        val ktFile = element.containingFile as? KtFile ?: return false
        val previewNames = buildSet {
            add("Preview")
            add("MultiPreview")
            addAll(ktFile.aliasNamesFor(PREVIEW_FQN))
            addAll(ktFile.aliasNamesFor(MULTI_PREVIEW_FQN))
        }
        return enclosingAnnotatedElements(element).any { annotated ->
            annotated.annotationEntries.any { it.shortName?.asString() in previewNames }
        }
    }

    /** True when an enclosing declaration/lambda carries `@Composable`. */
    fun hasComposableAncestor(element: KtElement): Boolean {
        val ktFile = element.containingFile as? KtFile ?: return false
        val composableNames = buildSet {
            add("Composable")
            addAll(ktFile.aliasNamesFor(COMPOSABLE_FQN))
        }
        return enclosingAnnotatedElements(element).any { annotated ->
            annotated.annotationEntries.any { it.shortName?.asString() in composableNames }
        }
    }

    private fun KtFile.aliasNamesFor(fqName: String): List<String> =
        importDirectives.mapNotNull { directive ->
            if (directive.importedFqName?.asString() != fqName) return@mapNotNull null
            directive.alias?.name
        }

    private fun enclosingAnnotatedElements(element: KtElement): List<KtAnnotated> {
        val result = mutableListOf<KtAnnotated>()
        var p: KtElement? = element.parent as? KtElement
        while (p != null) {
            when (p) {
                is KtNamedFunction -> result += p
                is KtLambdaExpression -> result += p.functionLiteral
                else -> { }
            }
            p = p.parent as? KtElement
        }
        return result
    }

    private val composeEffectCalls = setOf(
        "SideEffect",
        "LaunchedEffect",
        "DisposableEffect",
    )

    private val eventHandlerParamSuffixes = listOf(
        "onClick",
        "onValueChange",
        "onDismiss",
        "Listener",
        "Handler",
    )

    /** True when [element] sits inside a Compose effect block or an event-handler lambda. */
    fun isInsideComposeEffectOrEventHandler(element: KtElement): Boolean =
        isInsideComposeEffectBlock(element) || isInsideEventHandlerLambda(element)

    fun isInsideComposeEffectBlock(element: KtElement): Boolean {
        val ktFile = element.containingFile as? KtFile
        val effectNames = buildSet {
            addAll(composeEffectCalls)
            composeEffectCalls.forEach { name ->
                ktFile?.aliasNamesFor("androidx.compose.runtime.$name")?.let(::addAll)
            }
        }
        var current: KtElement? = element
        while (current != null) {
            val lambda = current.getParentOfType<KtLambdaExpression>(strict = true)
            if (lambda != null) {
                val call = lambda.getParentOfType<KtCallExpression>(strict = false)
                val callee = call?.calleeExpression?.text
                if (callee in effectNames) return true
            }
            current = current.parent as? KtElement
        }
        return false
    }

    fun isInsideEventHandlerLambda(element: KtElement): Boolean {
        val lambda = element.getParentOfType<KtLambdaExpression>(strict = true) ?: return false
        val valueArg = lambda.getParentOfType<KtValueArgument>(strict = true) ?: return false
        val name = valueArg.getArgumentName()?.asName?.asString()
            ?: valueArg.getArgumentName()?.text
            ?: return false
        return eventHandlerParamSuffixes.any { suffix ->
            name == suffix || name.endsWith(suffix)
        }
    }
}
