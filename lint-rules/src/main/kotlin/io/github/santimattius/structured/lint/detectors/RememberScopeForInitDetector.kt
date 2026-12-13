/**
 * Copyright 2026 Santiago Mattiauda
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 */

package io.github.santimattius.structured.lint.detectors

import com.android.tools.lint.detector.api.Category
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Implementation
import com.android.tools.lint.detector.api.Issue
import com.android.tools.lint.detector.api.JavaContext
import com.android.tools.lint.detector.api.Scope
import com.android.tools.lint.detector.api.Severity
import com.android.tools.lint.detector.api.SourceCodeScanner
import io.github.santimattius.structured.lint.utils.AndroidLintUtils
import io.github.santimattius.structured.lint.utils.ComposePsiUtils
import io.github.santimattius.structured.lint.utils.CoroutineLintUtils
import io.github.santimattius.structured.lint.utils.LintDocUrl
import io.github.santimattius.structured.lint.utils.importsComposeRuntime
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.uast.UCallExpression

/**
 * [COMPOSE_002] — `rememberCoroutineScope().launch` in composable body (not event handlers).
 */
class RememberScopeForInitDetector : Detector(), SourceCodeScanner {

    companion object {
        val ISSUE = Issue.create(
            id = "RememberScopeForInit",
            briefDescription = "rememberCoroutineScope used for initialization",
            explanation = """
                [COMPOSE_002] Use LaunchedEffect(key) for initialization work. rememberCoroutineScope is for
                user-driven events (onClick, etc.).

                See: ${LintDocUrl.buildDocLink("84-compose_002--rememberscopeforinit")}
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 6,
            severity = Severity.WARNING,
            implementation = Implementation(
                RememberScopeForInitDetector::class.java,
                Scope.JAVA_FILE_SCOPE,
            ),
        )
    }

    override fun getApplicableMethodNames(): List<String> = listOf("launch")

    override fun visitMethodCall(context: JavaContext, node: UCallExpression, method: com.intellij.psi.PsiMethod) {
        if (AndroidLintUtils.isTestFile(context, node)) return
        if (!CoroutineLintUtils.isFrameworkScopeCall(node, requireResolvedScopeFactory = true)) return

        val ktCall = node.sourcePsi as? KtCallExpression ?: return
        val ktFile = ktCall.containingKtFile
        if (!ktFile.importsComposeRuntime()) return
        if (!ComposePsiUtils.hasComposableAncestor(ktCall)) return
        if (ComposePsiUtils.hasPreviewAncestor(ktCall)) return
        if (ComposePsiUtils.isInsideComposeEffectOrEventHandler(ktCall)) return

        context.report(
            ISSUE,
            node,
            context.getLocation(node),
            "[COMPOSE_002] Use LaunchedEffect(key) for initialization; rememberCoroutineScope is for event handlers. " +
                "See: ${LintDocUrl.buildDocLink("84-compose_002--rememberscopeforinit")}",
        )
    }
}
