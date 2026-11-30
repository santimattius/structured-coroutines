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

class ViewModelScopeLeakDetectorTest {
    @Test
    fun appCoroutineScopeFactoryIsNotReportedInViewModel() {
        val code =
            """
            package test

            import androidx.lifecycle.ViewModel

            fun CoroutineScope(value: Int): Int = value

            class MyViewModel : ViewModel() {
                private val result = CoroutineScope(1)
            }
            """.trimIndent()

        TestLintTask
            .lint()
            .files(
                *LintTestStubs.all().toTypedArray(),
                TestFiles.kotlin(code).indented(),
            ).issues(ViewModelScopeLeakDetector.ISSUE)
            .allowMissingSdk()
            .run()
            .expectClean()
    }

    @Test
    fun appNestedReceiverBuildersAreNotReportedInViewModel() {
        val code =
            """
            package test

            import androidx.lifecycle.ViewModel

            class Runner {
                fun launch(block: () -> Unit) = block()
                fun async(block: () -> Int): Int = block()
            }
            class Holder(val runner: Runner)
            class MyViewModel(private val holder: Holder) : ViewModel() {
                fun start() {
                    holder.runner.launch { }
                    holder.runner.async { 1 }
                }
            }
            """.trimIndent()

        TestLintTask
            .lint()
            .files(*LintTestStubs.all().toTypedArray(), TestFiles.kotlin(code).indented())
            .issues(ViewModelScopeLeakDetector.ISSUE)
            .allowMissingSdk()
            .run()
            .expectClean()
    }

    @Test
    fun coroutineNestedReceiverBuildersAreReportedInViewModel() {
        val code =
            """
            package test

            import androidx.lifecycle.ViewModel
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.launch
            import kotlinx.coroutines.async

            class Holder(val scope: CoroutineScope)
            class MyViewModel(private val holder: Holder) : ViewModel() {
                fun start() {
                    holder.scope.launch { }
                    holder.scope.async { 1 }
                }
            }
            """.trimIndent()

        TestLintTask
            .lint()
            .files(*LintTestStubs.all().toTypedArray(), TestFiles.kotlin(code).indented())
            .issues(ViewModelScopeLeakDetector.ISSUE)
            .allowMissingSdk()
            .run()
            .expectErrorCount(2)
    }

    @Test
    fun coroutineScopeFactoryIsStillReportedInViewModel() {
        val factory =
            """
            package kotlinx.coroutines
            fun CoroutineScope(context: Any): CoroutineScope = error("stub")
            """.trimIndent()
        val code =
            """
            package test

            import androidx.lifecycle.ViewModel
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.Dispatchers

            class MyViewModel : ViewModel() {
                private val customScope = CoroutineScope(Dispatchers.Main)
            }
            """.trimIndent()

        TestLintTask
            .lint()
            .files(
                *LintTestStubs.all().toTypedArray(),
                TestFiles.kotlin(factory).indented(),
                TestFiles.kotlin(code).indented(),
            ).issues(ViewModelScopeLeakDetector.ISSUE)
            .allowMissingSdk()
            .run()
            .expectErrorCount(1)
    }
}
