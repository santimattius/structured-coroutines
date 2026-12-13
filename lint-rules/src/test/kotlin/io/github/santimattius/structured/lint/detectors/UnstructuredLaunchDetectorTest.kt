/**
 * Copyright 2026 Santiago Mattiauda
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */
package io.github.santimattius.structured.lint.detectors

import com.android.tools.lint.checks.infrastructure.TestFiles
import com.android.tools.lint.checks.infrastructure.TestLintTask
import io.github.santimattius.structured.lint.LintTestStubs
import org.junit.Test

class UnstructuredLaunchDetectorTest {

    // ── True positives ──────────────────────────────────────────────────────

    @Test
    fun `detects scope launch without annotation`() {
        val code = """
            package test

            import kotlinx.coroutines.*

            fun process(scope: CoroutineScope) {
                scope.launch { doWork() }
            }
        """.trimIndent()

        TestLintTask.lint()
            .files(
                *LintTestStubs.coroutinesOnly().toTypedArray(),
                TestFiles.kotlin(code).indented()
            )
            .issues(UnstructuredLaunchDetector.ISSUE)
            .allowMissingSdk()
            .run()
            .expectContains("UnstructuredLaunch")
    }

    // ── False positive guards ───────────────────────────────────────────────

    @Test
    fun `does not flag ActivityResultLauncher launch`() {
        val code = """
            package test

            import androidx.activity.compose.rememberLauncherForActivityResult
            import kotlinx.coroutines.*

            fun requestPermission(scope: CoroutineScope) {
                val launcher = rememberLauncherForActivityResult<String, Boolean> { }
                launcher.launch("android.permission.POST_NOTIFICATIONS")
                scope.launch { println("reported") }
                scope.async { "reported" }
            }
        """.trimIndent()

        TestLintTask.lint()
            .files(
                *LintTestStubs.coroutinesOnly().toTypedArray(),
                TestFiles.kotlin(LintTestStubs.androidxActivityResult).indented(),
                TestFiles.kotlin(LintTestStubs.androidxActivityCompose).indented(),
                TestFiles.kotlin(code).indented()
            )
            .issues(UnstructuredLaunchDetector.ISSUE)
            .allowMissingSdk()
            .run()
            // Only the two real coroutine builders; the launcher call is not one.
            .expectErrorCount(2)
    }

    @Test
    fun `does not flag viewModelScope launch`() {
        val code = """
            package test

            import androidx.lifecycle.ViewModel
            import androidx.lifecycle.viewModelScope
            import kotlinx.coroutines.launch

            class MyViewModel : ViewModel() {
                fun load() {
                    viewModelScope.launch { println("ok") }
                }
            }
        """.trimIndent()

        TestLintTask.lint()
            .files(
                *LintTestStubs.all().toTypedArray(),
                TestFiles.kotlin(code).indented()
            )
            .issues(UnstructuredLaunchDetector.ISSUE)
            .allowMissingSdk()
            .run()
            .expectClean()
    }

    @Test
    fun `does not flag rememberCoroutineScope inline launch`() {
        val code = """
            package test

            import androidx.compose.runtime.rememberCoroutineScope
            import kotlinx.coroutines.launch

            fun MyComposable() {
                rememberCoroutineScope().launch { println("ok") }
            }
        """.trimIndent()

        TestLintTask.lint()
            .files(
                *LintTestStubs.coroutinesOnly().toTypedArray(),
                TestFiles.kotlin(LintTestStubs.composeRuntime).indented(),
                TestFiles.kotlin(code).indented()
            )
            .issues(UnstructuredLaunchDetector.ISSUE)
            .allowMissingSdk()
            .run()
            .expectClean()
    }

    @Test
    fun `does not flag rememberCoroutineScope stored in local variable`() {
        val code = """
            package test

            import androidx.compose.runtime.rememberCoroutineScope
            import kotlinx.coroutines.launch

            fun MyComposable() {
                val scope = rememberCoroutineScope()
                scope.launch { println("ok") }
            }
        """.trimIndent()

        TestLintTask.lint()
            .files(
                *LintTestStubs.coroutinesOnly().toTypedArray(),
                TestFiles.kotlin(LintTestStubs.composeRuntime).indented(),
                TestFiles.kotlin(code).indented()
            )
            .issues(UnstructuredLaunchDetector.ISSUE)
            .allowMissingSdk()
            .run()
            .expectClean()
    }

    @Test
    fun `accepts qualified Compose scope inline and in a local variable`() {
        val code = """
            package test

            import kotlinx.coroutines.launch

            fun start() {
                androidx.compose.runtime.rememberCoroutineScope().launch { }
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                scope.launch { }
            }
        """.trimIndent()

        TestLintTask.lint()
            .files(
                *LintTestStubs.coroutinesOnly().toTypedArray(),
                TestFiles.kotlin(LintTestStubs.composeRuntime).indented(),
                TestFiles.kotlin(code).indented()
            )
            .issues(UnstructuredLaunchDetector.ISSUE)
            .allowMissingSdk()
            .run()
            .expectClean()
    }

    @Test
    fun `accepts qualified Compose scope captured by a nested local function`() {
        val code = """
            package test

            import kotlinx.coroutines.async
            import kotlinx.coroutines.launch

            fun start(): () -> Unit {
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                fun outer() {
                    fun inner() {
                        scope.launch { }
                        scope.async { 1 }
                    }
                    inner()
                }
                return { outer() }
            }
        """.trimIndent()

        TestLintTask.lint()
            .files(
                *LintTestStubs.coroutinesOnly().toTypedArray(),
                TestFiles.kotlin(LintTestStubs.composeRuntime).indented(),
                TestFiles.kotlin(code).indented()
            )
            .issues(UnstructuredLaunchDetector.ISSUE)
            .allowMissingSdk()
            .run()
            .expectClean()
    }

    @Test
    fun `does not exempt a similarly named factory outside the Compose package`() {
        val factory = """
            package androidx.compose.runtime.custom

            import kotlinx.coroutines.CoroutineScope

            fun rememberCoroutineScope(): CoroutineScope = error("stub")
        """.trimIndent()
        val code = """
            package test

            import androidx.compose.runtime.custom.rememberCoroutineScope
            import kotlinx.coroutines.launch

            fun start() {
                rememberCoroutineScope().launch { }
                val scope = rememberCoroutineScope()
                scope.launch { }
            }
        """.trimIndent()

        TestLintTask.lint()
            .files(
                *LintTestStubs.coroutinesOnly().toTypedArray(),
                TestFiles.kotlin(factory).indented(),
                TestFiles.kotlin(code).indented()
            )
            .issues(UnstructuredLaunchDetector.ISSUE)
            .allowMissingSdk()
            .run()
            .expectErrorCount(2)
    }

    @Test
    fun `does not flag rememberCoroutineScope captured into lambda`() {
        val code = """
            package test

            import androidx.compose.runtime.rememberCoroutineScope
            import kotlinx.coroutines.launch

            fun MyComposable() {
                val scope = rememberCoroutineScope()
                SomeWidget(
                    onDismiss = {
                        scope.launch { doWork() }
                    }
                )
            }
        """.trimIndent()

        TestLintTask.lint()
            .files(
                *LintTestStubs.coroutinesOnly().toTypedArray(),
                TestFiles.kotlin(LintTestStubs.composeRuntime).indented(),
                TestFiles.kotlin(code).indented()
            )
            .issues(UnstructuredLaunchDetector.ISSUE)
            .allowMissingSdk()
            .run()
            .expectClean()
    }

    @Test
    fun `does not flag remembered scope captured by nested local functions`() {
        checkLocalCapture(
            """
            fun report() {
                fun show() {
                    scope.launch { println("message") }
                    scope.async { "message" }
                }
                show()
            }
            return { report() }
        """,
            0,
        )
    }

    @Test
    fun `reports local function parameter shadowing remembered scope`() {
        checkLocalCapture(
            """
            fun report(scope: CoroutineScope) {
                scope.launch { println("message") }
                scope.async { "message" }
            }
            return { report(other) }
        """,
            2,
        )
    }

    @Test
    fun `reports local property shadowing remembered scope`() {
        checkLocalCapture(
            """
            fun report() {
                val scope = other
                scope.launch { println("message") }
                scope.async { "message" }
            }
            return { report() }
        """,
            2,
        )
    }

    @Test
    fun `suppresses shadowed scope launches on local function`() {
        checkLocalCapture(
            """
            @Suppress("UnstructuredLaunch")
            fun report(scope: CoroutineScope) {
                scope.launch { println("message") }
                scope.async { "message" }
            }
            return { report(other) }
            """,
            0,
        )
    }

    private fun checkLocalCapture(
        body: String,
        errors: Int,
    ) {
        val code =
            """
            package test
            import androidx.compose.runtime.rememberCoroutineScope
            import kotlinx.coroutines.*

            fun rememberAction(other: CoroutineScope): () -> Unit {
                val scope = rememberCoroutineScope()
                ${body.trimIndent()}
            }
            """.trimIndent()
        val result =
            TestLintTask
                .lint()
                .files(
                    *LintTestStubs.coroutinesOnly().toTypedArray(),
                    TestFiles.kotlin(LintTestStubs.composeRuntime).indented(),
                    TestFiles.kotlin(code).indented(),
                ).issues(UnstructuredLaunchDetector.ISSUE)
                .allowMissingSdk()
                .run()
        if (errors == 0) result.expectClean() else result.expectErrorCount(errors)
    }

    @Test
    fun `does not flag coroutineScope builder`() {
        // launch without an explicit receiver inside coroutineScope { } cannot be resolved
        // by Lint without the full kotlinx-coroutines classpath; allowCompilationErrors()
        // lets the test verify that no UnstructuredLaunch warning is emitted.
        val code = """
            package test

            import kotlinx.coroutines.*

            suspend fun process() = coroutineScope {
                launch { doWork() }
            }
        """.trimIndent()

        TestLintTask.lint()
            .files(
                *LintTestStubs.coroutinesOnly().toTypedArray(),
                TestFiles.kotlin(code).indented()
            )
            .issues(UnstructuredLaunchDetector.ISSUE)
            .allowMissingSdk()
            .allowCompilationErrors()
            .run()
            .expectClean()
    }
}
