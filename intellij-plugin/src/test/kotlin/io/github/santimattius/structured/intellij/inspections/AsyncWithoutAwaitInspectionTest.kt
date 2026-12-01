package io.github.santimattius.structured.intellij.inspections

import io.github.santimattius.structured.intellij.fixture.InspectionFixtureTestCase

class AsyncWithoutAwaitInspectionTest : InspectionFixtureTestCase() {
    fun `test ignores resolved application async and preserves coroutine await analysis`() {
        myFixture.addFileToProject(
            "kotlinx/coroutines/Builders.kt",
            """
            package kotlinx.coroutines
            interface CoroutineScope
            interface Deferred<T> { suspend fun await(): T }
            fun <T> CoroutineScope.async(block: () -> T): Deferred<T> = TODO()
            """.trimIndent(),
        )
        val found =
            highlights(
                AsyncWithoutAwaitInspection(),
                """
                import kotlinx.coroutines.*

                class Api {
                    fun async(): Int = 1
                    fun async(block: () -> Int): Int = block()
                }

                suspend fun test(api: Api, scope: CoroutineScope) {
                    val first = api.async()
                    val second = api.async { 2 }
                    val unused = scope.async { 3 }
                    val consumed = scope.async { 4 }
                    consumed.await()
                }
                """.trimIndent(),
            )
        assertEquals(
            listOf("val unused = scope.async { 3 }"),
            found.map {
                myFixture.file.text
                    .lines()[myFixture.editor.document.getLineNumber(it.startOffset)]
                    .trim()
            },
        )
    }

    fun `test preserves unresolved async reporting`() {
        val found =
            highlights(
                AsyncWithoutAwaitInspection(),
                """
                import kotlinx.coroutines.*

                fun test() {
                    missing.async { 1 }
                }
                """.trimIndent(),
            )
        assertEquals(1, found.size)
    }
}
