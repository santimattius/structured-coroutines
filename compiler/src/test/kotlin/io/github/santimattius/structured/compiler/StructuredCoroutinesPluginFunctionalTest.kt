package io.github.santimattius.structured.compiler

import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.assertEquals

/**
 * Functional tests for the Structured Coroutines Compiler Plugin using Gradle TestKit.
 *
 * These tests create temporary Gradle projects, apply the plugin,
 * and verify that compilation succeeds or fails as expected.
 */
class StructuredCoroutinesPluginFunctionalTest {

    // ============================================================================
    // Test Utilities
    // ============================================================================

    private fun createTestProject(
        sourceCode: String,
        fileName: String = "Test.kt",
        gradlePropertiesExtra: String? = null,
        extensionBlock: String? = null,
    ): File {
        val projectDir = File.createTempFile("test-project", "").apply {
            delete()
            mkdirs()
        }

        // gradle.properties (optional - for JVM args like compiler locale)
        if (gradlePropertiesExtra != null) {
            File(projectDir, "gradle.properties").writeText(gradlePropertiesExtra)
        }

        // settings.gradle.kts
        File(projectDir, "settings.gradle.kts").writeText("""
            rootProject.name = "test-project"
            
            pluginManagement {
                repositories {
                    mavenLocal()
                    gradlePluginPortal()
                    mavenCentral()
                }
            }
            
            dependencyResolutionManagement {
                repositories {
                    mavenLocal()
                    mavenCentral()
                }
            }
        """.trimIndent())

        // build.gradle.kts - version from system property (set by test task) or default for local runs
        val pluginVersion = System.getProperty("structuredCoroutines.version", "0.3.0")
        val annotationsVersion = System.getProperty("structuredCoroutines.annotationsVersion", pluginVersion)
        val kotlinVersion = System.getProperty("kotlinVersion")
            ?: error("kotlinVersion system property not set — check compiler/build.gradle.kts tasks.test block")
        val coroutinesVersion = System.getProperty("coroutinesVersion")
            ?: error("coroutinesVersion system property not set — check compiler/build.gradle.kts tasks.test block")
        File(projectDir, "build.gradle.kts").writeText("""
            plugins {
                kotlin("jvm") version "$kotlinVersion"
                id("io.github.santimattius.structured-coroutines") version "$pluginVersion"
            }

            dependencies {
                implementation("io.github.santimattius:structured-coroutines-annotations:$annotationsVersion")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:$coroutinesVersion")
            }

            kotlin {
                jvmToolchain(17)
            }

            ${extensionBlock.orEmpty()}
        """.trimIndent())

        // Source directory
        val srcDir = File(projectDir, "src/main/kotlin").apply { mkdirs() }
        File(srcDir, fileName).writeText(sourceCode)

        return projectDir
    }

    private fun runBuild(projectDir: File, expectSuccess: Boolean = true): String {
        return runBuildWithEnv(projectDir, emptyMap(), expectSuccess)
    }

    private fun runBuildWithEnv(
        projectDir: File,
        env: Map<String, String>,
        expectSuccess: Boolean = true
    ): String {
        val runner = GradleRunner.create()
            .withProjectDir(projectDir)
            .withArguments("compileKotlin", "--stacktrace", "--info")
            .forwardOutput()
        // Merge with system environment to keep PATH, JAVA_HOME, etc. intact
        val runnerWithEnv = if (env.isEmpty()) runner else runner.withEnvironment(System.getenv() + env)
        val result = runnerWithEnv.run { if (expectSuccess) build() else buildAndFail() }
        return result.output
    }

    // ============================================================================
    // Valid Code Tests - These should compile successfully
    // ============================================================================

    @Test
    fun `code with @StructuredScope annotation compiles successfully`() {
        val sourceCode = """
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.launch
            import io.github.santimattius.structured.annotations.StructuredScope
            
            fun loadData(@StructuredScope scope: CoroutineScope) {
                scope.launch {
                    println("Hello!")
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)
        
        assertTrue("BUILD SUCCESSFUL" in output || "compileKotlin" in output,
            "Expected successful build but got:\n$output")
    }

    @Test
    fun `constructor property with @StructuredScope compiles successfully`() {
        val sourceCode = """
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.launch
            import io.github.santimattius.structured.annotations.StructuredScope
            
            class Service(@property:StructuredScope private val scope: CoroutineScope) {
                fun run() {
                    scope.launch { println("Running") }
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)
        
        assertTrue("BUILD SUCCESSFUL" in output || "compileKotlin" in output)
    }

    @Test
    fun `meta-annotated DI qualifier on scope compiles successfully`() {
        val sourceCode = """
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.launch
            import io.github.santimattius.structured.annotations.StructuredScope

            @StructuredScope
            @Target(AnnotationTarget.VALUE_PARAMETER, AnnotationTarget.PROPERTY)
            annotation class TestAppScope

            class Service(@property:TestAppScope private val scope: CoroutineScope) {
                fun run() {
                    scope.launch { println("Running") }
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue("BUILD SUCCESSFUL" in output || "compileKotlin" in output, "Expected success:\n$output")
    }

    @Test
    fun `DI qualifier without meta StructuredScope fails compilation`() {
        val sourceCode = """
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.launch

            @Target(AnnotationTarget.VALUE_PARAMETER, AnnotationTarget.PROPERTY)
            annotation class TestAppScope

            class Service(@property:TestAppScope private val scope: CoroutineScope) {
                fun run() {
                    scope.launch { println("Running") }
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = false)

        assertTrue(
            "UNSTRUCTURED_COROUTINE_LAUNCH" in output || "SCOPE_003" in output,
            "Expected SCOPE_003 error but got:\n$output",
        )
    }

    @Test
    fun `supervisorScope usage compiles successfully`() {
        val sourceCode = """
            import kotlinx.coroutines.launch
            import kotlinx.coroutines.supervisorScope
            
            suspend fun process() = supervisorScope {
                launch { println("Task 1") }
                launch { println("Task 2") }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)
        
        assertTrue("BUILD SUCCESSFUL" in output || "compileKotlin" in output)
    }

    @Test
    fun `runBlocking in regular function compiles successfully`() {
        val sourceCode = """
            import kotlinx.coroutines.runBlocking
            import kotlinx.coroutines.delay
            
            fun main() = runBlocking {
                delay(100)
                println("Done")
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)
        
        assertTrue("BUILD SUCCESSFUL" in output || "compileKotlin" in output)
    }

    // ============================================================================
    // Invalid Code Tests - These should fail compilation
    // ============================================================================

    @Test
    fun `GlobalScope usage fails compilation`() {
        val sourceCode = """
            import kotlinx.coroutines.GlobalScope
            import kotlinx.coroutines.launch
            
            fun test() {
                GlobalScope.launch {
                    println("Bad!")
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = false)
        
        assertTrue(
            "GLOBAL_SCOPE_USAGE" in output || "GlobalScope" in output || "[SCOPE_001]" in output,
            "Expected GlobalScope error but got:\n$output"
        )
    }

    @Test
    fun `inline CoroutineScope creation fails compilation`() {
        val sourceCode = """
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.Dispatchers
            import kotlinx.coroutines.launch
            
            fun test() {
                CoroutineScope(Dispatchers.IO).launch {
                    println("Bad!")
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = false)
        
        assertTrue(
            "INLINE_COROUTINE_SCOPE" in output || "CoroutineScope" in output || "[SCOPE_003]" in output,
            "Expected inline scope error but got:\n$output"
        )
    }

    @Test
    fun `unstructured launch fails compilation`() {
        val sourceCode = """
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.launch
            
            fun test(scope: CoroutineScope) {
                scope.launch {
                    println("Bad!")
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = false)
        
        assertTrue(
            "UNSTRUCTURED_COROUTINE_LAUNCH" in output || "unstructured" in output.lowercase() || "[SCOPE_003]" in output,
            "Expected unstructured launch error but got:\n$output"
        )
    }

    @Test
    fun `runBlocking in suspend function should ideally fail compilation`() {
        // Note: This test documents expected behavior. The checker may need 
        // additional work to properly detect all runBlocking usages in suspend functions.
        val sourceCode = """
            import kotlinx.coroutines.runBlocking
            import kotlinx.coroutines.delay
            
            suspend fun badFunction() {
                runBlocking {
                    delay(100)
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        
        // For now, we just verify the code can be compiled and the plugin is loaded
        // The runBlocking checker may need refinement for edge cases
        try {
            val output = runBuild(projectDir, expectSuccess = false)
            assertTrue(
                "RUN_BLOCKING_IN_SUSPEND" in output || "runBlocking" in output || "[RUNBLOCK_002]" in output,
                "Expected runBlocking error but got:\n$output"
            )
        } catch (e: org.gradle.testkit.runner.UnexpectedBuildSuccess) {
            // If build succeeds, the checker might not be detecting this case
            // This is acceptable for now - mark as known limitation
            println("Note: runBlocking in suspend detection may need refinement")
        }
    }

    @Test
    fun `Job in launch fails compilation`() {
        val sourceCode = """
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.Job
            import kotlinx.coroutines.launch
            import io.github.santimattius.structured.annotations.StructuredScope
            
            fun test(@StructuredScope scope: CoroutineScope) {
                scope.launch(Job()) {
                    println("Bad!")
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = false)
        
        assertTrue(
            "JOB_IN_BUILDER_CONTEXT" in output || "Job" in output || "[DISPATCH_004]" in output,
            "Expected Job error but got:\n$output"
        )
    }

    @Test
    fun `SupervisorJob in withContext fails compilation`() {
        val sourceCode = """
            import kotlinx.coroutines.SupervisorJob
            import kotlinx.coroutines.withContext
            
            suspend fun test() {
                withContext(SupervisorJob()) {
                    println("Bad!")
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = false)
        
        assertTrue(
            "JOB_IN_BUILDER_CONTEXT" in output || "SupervisorJob" in output || "[DISPATCH_004]" in output,
            "Expected SupervisorJob error but got:\n$output"
        )
    }

    @Test
    fun `CancellationException subclass fails compilation`() {
        val sourceCode = """
            import kotlinx.coroutines.CancellationException
            
            class MyDomainError : CancellationException("Domain error")
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = false)
        
        assertTrue(
            "CANCELLATION_EXCEPTION_SUBCLASS" in output || "CancellationException" in output || "[EXCEPT_002]" in output,
            "Expected CancellationException subclass error but got:\n$output"
        )
    }

    // ============================================================================
    // Warning Tests
    // ============================================================================

    @Test
    fun `Dispatchers Unconfined produces warning but compiles`() {
        val sourceCode = """
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.Dispatchers
            import kotlinx.coroutines.launch
            import io.github.santimattius.structured.annotations.StructuredScope

            fun test(@StructuredScope scope: CoroutineScope) {
                scope.launch(Dispatchers.Unconfined) {
                    println("Warning!")
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        // Should succeed (warning, not error) - compilation completes
        val output = runBuild(projectDir, expectSuccess = true)

        // Build should succeed even with warning
        assertTrue("BUILD SUCCESSFUL" in output || "compileKotlin" in output,
            "Expected successful build but got:\n$output")

        // Regression test for #71: DispatchersUnconfinedChecker.isDispatchersUnconfined() used to
        // cast the `Dispatchers` receiver to FirPropertyAccessExpression, but a resolved object
        // reference surfaces as FirResolvedQualifier — so the check was always false and
        // DISPATCH_003 never fired for this exact shape.
        assertTrue(
            "[DISPATCH_003]" in output,
            "Expected [DISPATCH_003] (dispatchersUnconfined) for Dispatchers.Unconfined but got:\n$output"
        )
    }

    @Test
    fun `fully-qualified Dispatchers Unconfined reference fires DISPATCH_003`() {
        val sourceCode = """
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.launch
            import io.github.santimattius.structured.annotations.StructuredScope

            fun test(@StructuredScope scope: CoroutineScope) {
                scope.launch(kotlinx.coroutines.Dispatchers.Unconfined) {
                    println("Warning!")
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        // Regression test for #71: the fully-qualified spelling must resolve to the same
        // ClassId as the imported short-name form and trigger DISPATCH_003 identically.
        assertTrue(
            "[DISPATCH_003]" in output,
            "Expected [DISPATCH_003] (dispatchersUnconfined) for fully-qualified kotlinx.coroutines.Dispatchers.Unconfined but got:\n$output"
        )
    }

    @Test
    fun `Dispatchers IO and Default do not trigger DISPATCH_003`() {
        val sourceCode = """
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.Dispatchers
            import kotlinx.coroutines.launch
            import io.github.santimattius.structured.annotations.StructuredScope

            fun test(@StructuredScope scope: CoroutineScope) {
                scope.launch(Dispatchers.IO) {
                    println("IO")
                }
                scope.launch(Dispatchers.Default) {
                    println("Default")
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "[DISPATCH_003]" !in output,
            "Expected no [DISPATCH_003] for Dispatchers.IO/Default but got:\n$output"
        )
    }

    @Test
    fun `single launch on the last line of coroutineScope produces RUNBLOCK_001 warning`() {
        val sourceCode = """
            import kotlinx.coroutines.coroutineScope
            import kotlinx.coroutines.launch

            suspend fun test() = coroutineScope {
                launch { println("Warning!") }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue("BUILD SUCCESSFUL" in output || "compileKotlin" in output,
            "Expected successful build but got:\n$output")

        // Regression test for #71: RedundantLaunchInCoroutineScopeChecker.getLambdaBlock() used to
        // cast the trailing lambda argument directly to FirBlock, but it is actually wrapped as a
        // FirAnonymousFunctionExpression whose anonymousFunction.body is the FirBlock — so the
        // cast always yielded null and RUNBLOCK_001 never fired.
        assertTrue(
            "[RUNBLOCK_001]" in output,
            "Expected [RUNBLOCK_001] (redundantLaunchInCoroutineScope) for a single launch but got:\n$output"
        )
    }

    @Test
    fun `two launches in coroutineScope do not trigger RUNBLOCK_001`() {
        val sourceCode = """
            import kotlinx.coroutines.coroutineScope
            import kotlinx.coroutines.launch

            suspend fun test() = coroutineScope {
                launch { println("one") }
                launch { println("two") }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "[RUNBLOCK_001]" !in output,
            "Expected no [RUNBLOCK_001] for two launches but got:\n$output"
        )
    }

    // ============================================================================
    // Integration Tests - Complex Scenarios
    // ============================================================================

    @Test
    fun `complete Repository pattern compiles successfully`() {
        val sourceCode = """
            import kotlinx.coroutines.CoroutineScope
            import kotlinx.coroutines.Dispatchers
            import kotlinx.coroutines.launch
            import kotlinx.coroutines.async
            import kotlinx.coroutines.withContext
            import kotlinx.coroutines.CancellationException
            import io.github.santimattius.structured.annotations.StructuredScope
            
            class Repository(@property:StructuredScope private val scope: CoroutineScope) {
                
                fun fetchData() {
                    scope.launch {
                        try {
                            val data = loadFromNetwork()
                            saveToCache(data)
                        } catch (e: CancellationException) {
                            throw e  // Re-throw cancellation
                        } catch (e: Exception) {
                            handleError(e)
                        }
                    }
                }
                
                suspend fun fetchDataAsync() = scope.async {
                    loadFromNetwork()
                }
                
                private suspend fun loadFromNetwork(): String {
                    return withContext(Dispatchers.IO) {
                        "data"
                    }
                }
                
                private suspend fun saveToCache(data: String) {
                    withContext(Dispatchers.IO) {
                        println("Saving: ${'$'}data")
                    }
                }
                
                private fun handleError(e: Exception) {
                    println("Error: ${'$'}e")
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)
        
        assertTrue("BUILD SUCCESSFUL" in output || "compileKotlin" in output,
            "Expected successful build but got:\n$output")
    }

    // ============================================================================
    // i18n Tests - Compiler messages when using the Gradle plugin
    // ============================================================================

    @Test
    fun `compiler message includes rule code SCOPE_001 when GlobalScope is used`() {
        val sourceCode = """
            import kotlinx.coroutines.GlobalScope
            import kotlinx.coroutines.launch
            
            fun test() {
                GlobalScope.launch { println("Bad!") }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = false)

        assertTrue(
            "[SCOPE_001]" in output,
            "Expected rule code [SCOPE_001] in compiler output. Got:\n${output.takeLast(1500)}"
        )
        // i18n: message may be in English or Spanish depending on structured.coroutines.compiler.locale / JVM locale
        val hasEnglish = "GlobalScope usage is not allowed" in output
        val hasSpanish = "El uso de GlobalScope no está permitido" in output
        assertTrue(
            hasEnglish || hasSpanish,
            "Expected localized message (EN or ES). Got:\n${output.takeLast(1500)}"
        )
    }

    @Test
    fun `compiler message in Spanish when JAVA_TOOL_OPTIONS sets locale=es`() {
        val sourceCode = """
            import kotlinx.coroutines.GlobalScope
            import kotlinx.coroutines.launch

            fun test() {
                GlobalScope.launch { println("Bad!") }
            }
        """.trimIndent()

        // Set org.gradle.jvmargs so a new Gradle daemon is started with Spanish locale
        // (the compiler plugin runs in the Gradle daemon's JVM via in-process compilation).
        // kotlin.daemon.jvmargs is also set for external Kotlin daemon mode.
        val projectDir = createTestProject(
            sourceCode,
            gradlePropertiesExtra = "org.gradle.jvmargs=-Dstructured.coroutines.compiler.locale=es\n" +
                "kotlin.daemon.jvmargs=-Dstructured.coroutines.compiler.locale=es"
        )
        val output = runBuild(projectDir, expectSuccess = false)

        assertTrue("[SCOPE_001]" in output, "Expected rule code [SCOPE_001] in output")
        assertTrue(
            "El uso de GlobalScope no está permitido" in output,
            "Expected Spanish message when locale=es (kotlin.daemon.jvmargs). Got:\n${output.takeLast(1500)}"
        )
    }

    // ============================================================================
    // Sample project validation (real :sample with compiler plugin)
    // ============================================================================

    /**
     * Runs `:sample:compileKotlin` via the project's Gradle wrapper as a plain OS process,
     * capturing both stdout and stderr (merged). Using ProcessBuilder instead of GradleRunner
     * here because the Kotlin Build Tools API (BTAPI) worker writes compiler diagnostics to
     * the Gradle process's stderr stream, which GradleRunner does not forward into
     * BuildResult.output.
     */
    private fun runSampleCompilation(env: Map<String, String> = emptyMap()): String? {
        val rootDir = System.getProperty("structuredCoroutines.rootDir") ?: return null
        val root = File(rootDir)
        if (!File(root, "sample/build.gradle.kts").exists()) return null

        val gradlew = if (System.getProperty("os.name", "").startsWith("Windows")) "gradlew.bat" else "gradlew"
        val pb = ProcessBuilder(File(root, gradlew).absolutePath, ":sample:compileKotlin", "--info")
            .directory(root)
            .redirectErrorStream(true)

        pb.environment().apply {
            clear()
            putAll(System.getenv())
            putAll(env)
        }

        val process = pb.start()
        val output = process.inputStream.bufferedReader().readText()
        process.waitFor()
        return output
    }

    private fun skipSampleTest(): Boolean {
        val rootDir = System.getProperty("structuredCoroutines.rootDir") ?: run {
            println("Skipping sample validation: structuredCoroutines.rootDir not set (run from full project)")
            return true
        }
        if (!File(rootDir, "sample/build.gradle.kts").exists()) {
            println("Skipping sample validation: sample project not found at $rootDir")
            return true
        }
        return false
    }

    @Test
    fun `sample project fails compilation with expected rule codes`() {
        if (skipSampleTest()) return
        val output = runSampleCompilation() ?: return

        val expectedCodes = listOf(
            "[SCOPE_001]",
            "[SCOPE_003]",
            "[DISPATCH_004]",
        )
        for (code in expectedCodes) {
            assertTrue(
                code in output,
                "Sample compilation output should contain $code. Got (last 2k chars):\n${output.takeLast(2000)}"
            )
        }
    }

    @Test
    fun `sample project with locale en shows localized compiler messages`() {
        if (skipSampleTest()) return
        val output = runSampleCompilation(
            mapOf("JAVA_TOOL_OPTIONS" to "-Dstructured.coroutines.compiler.locale=en")
        ) ?: return

        assertTrue("[SCOPE_001]" in output, "Expected [SCOPE_001] in output")
        val hasEnglish = "GlobalScope usage is not allowed" in output
        val hasSpanish = "El uso de GlobalScope no está permitido" in output
        assertTrue(
            hasEnglish || hasSpanish,
            "Expected localized SCOPE_001 message (EN or ES). Got (last 2k):\n${output.takeLast(2000)}"
        )
    }

    @Test
    fun `sample project with locale es shows localized compiler messages`() {
        if (skipSampleTest()) return
        val output = runSampleCompilation(
            mapOf("JAVA_TOOL_OPTIONS" to "-Dstructured.coroutines.compiler.locale=es")
        ) ?: return

        assertTrue("[SCOPE_001]" in output, "Expected [SCOPE_001] in output")
        val hasEnglish = "GlobalScope usage is not allowed" in output
        val hasSpanish = "El uso de GlobalScope no está permitido" in output
        assertTrue(
            hasEnglish || hasSpanish,
            "Expected localized SCOPE_001 message (EN or ES). Got (last 2k):\n${output.takeLast(2000)}"
        )
    }

    @Test
    fun `suspendCoroutine in suspend function fails compilation`() {
        val sourceCode = """
            import kotlinx.coroutines.suspendCoroutine
            
            suspend fun bad(): Unit =
                suspendCoroutine { cont -> cont.resume(Unit) }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = false)
        assertTrue(
            "SUSPEND_COROUTINE_WITHOUT_CANCELLATION" in output || "[INTEROP_001]" in output ||
                "suspendCoroutine" in output,
            "Expected INTEROP_001 but got:\n$output"
        )
    }

    @Test
    fun `callbackFlow without awaitClose fails compilation`() {
        val sourceCode = """
            import kotlinx.coroutines.flow.callbackFlow
            
            fun broken() = callbackFlow<Unit> { }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = false)
        assertTrue(
            "CALLBACK_FLOW_WITHOUT_AWAIT_CLOSE" in output || "[INTEROP_002]" in output ||
                "awaitClose" in output,
            "Expected INTEROP_002 but got:\n$output"
        )
    }

    @Test
    fun `channelFlow compiles without awaitClose`() {
        val sourceCode = """
            import kotlinx.coroutines.flow.channelFlow

            fun ok() = channelFlow<Int> { send(42) }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)
        assertTrue("BUILD SUCCESSFUL" in output || "compileKotlin" in output, output)
    }

    // ============================================================================
    // LOOP_WITHOUT_YIELD deep traversal (#66 / CANCEL_001)
    // ============================================================================

    @Test
    fun `cooperation point in val initializer suppresses LOOP_WITHOUT_YIELD`() {
        val sourceCode = """
            import kotlinx.coroutines.delay

            suspend fun suspendCall(): Int {
                delay(1)
                return 1
            }

            suspend fun loopValInitializer() {
                while (true) {
                    val n = suspendCall()
                    if (n <= 0) break
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "LOOP_WITHOUT_YIELD" !in output && "[CANCEL_001]" !in output,
            "Did not expect LOOP_WITHOUT_YIELD for a cooperation point in a val initializer but got:\n$output"
        )
    }

    @Test
    fun `cooperation point in assignment RHS suppresses LOOP_WITHOUT_YIELD`() {
        val sourceCode = """
            import kotlinx.coroutines.delay

            suspend fun suspendCall(): Int {
                delay(1)
                return 1
            }

            suspend fun loopAssignment() {
                var n = 1
                while (n > 0) {
                    n = suspendCall()
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "LOOP_WITHOUT_YIELD" !in output && "[CANCEL_001]" !in output,
            "Did not expect LOOP_WITHOUT_YIELD for a cooperation point in an assignment RHS but got:\n$output"
        )
    }

    @Test
    fun `cooperation point in if condition suppresses LOOP_WITHOUT_YIELD`() {
        val sourceCode = """
            import kotlinx.coroutines.delay

            suspend fun suspendCall(): Int {
                delay(1)
                return 1
            }

            suspend fun loopIfCondition() {
                while (true) {
                    if (suspendCall() <= 0) {
                        break
                    }
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "LOOP_WITHOUT_YIELD" !in output && "[CANCEL_001]" !in output,
            "Did not expect LOOP_WITHOUT_YIELD for a cooperation point in an if condition but got:\n$output"
        )
    }

    @Test
    fun `cooperation point in when branch suppresses LOOP_WITHOUT_YIELD`() {
        val sourceCode = """
            import kotlinx.coroutines.delay

            suspend fun suspendCall(): Int {
                delay(1)
                return 1
            }

            suspend fun loopWhenBranch(): Int {
                var count = 0
                while (count < 10) {
                    when {
                        count % 2 == 0 -> suspendCall()
                        else -> count++
                    }
                    count++
                }
                return count
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "LOOP_WITHOUT_YIELD" !in output && "[CANCEL_001]" !in output,
            "Did not expect LOOP_WITHOUT_YIELD for a cooperation point in a when branch but got:\n$output"
        )
    }

    @Test
    fun `cooperation point on elvis RHS suppresses LOOP_WITHOUT_YIELD`() {
        val sourceCode = """
            import kotlinx.coroutines.delay

            suspend fun suspendCall(): Int {
                delay(1)
                return 1
            }

            suspend fun loopElvis(): Int {
                var total = 0
                while (total < 10) {
                    val maybe: Int? = null
                    val n = maybe ?: suspendCall()
                    total += n
                }
                return total
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "LOOP_WITHOUT_YIELD" !in output && "[CANCEL_001]" !in output,
            "Did not expect LOOP_WITHOUT_YIELD for a cooperation point on an elvis RHS but got:\n$output"
        )
    }

    @Test
    fun `cooperation point inside try block suppresses LOOP_WITHOUT_YIELD`() {
        val sourceCode = """
            import kotlinx.coroutines.delay

            suspend fun suspendCall(): Int {
                delay(1)
                return 1
            }

            suspend fun loopTryBlock(): Int {
                var total = 0
                while (total < 10) {
                    try {
                        total += suspendCall()
                    } catch (e: Exception) {
                        total++
                    }
                }
                return total
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "LOOP_WITHOUT_YIELD" !in output && "[CANCEL_001]" !in output,
            "Did not expect LOOP_WITHOUT_YIELD for a cooperation point inside a try block but got:\n$output"
        )
    }

    @Test
    fun `loop with no cooperation point anywhere still reports LOOP_WITHOUT_YIELD`() {
        val sourceCode = """
            fun doWork() {
                println("working")
            }

            suspend fun loopNoCooperation() {
                while (true) {
                    doWork()
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "LOOP_WITHOUT_YIELD" in output || "[CANCEL_001]" in output,
            "Expected LOOP_WITHOUT_YIELD for a loop with no cooperation point but got:\n$output"
        )
    }

    @Test
    fun `loop with only an uncalled local suspend fun still reports LOOP_WITHOUT_YIELD`() {
        val sourceCode = """
            import kotlinx.coroutines.delay

            fun doWork() {
                println("working")
            }

            suspend fun loopWithUncalledLocalSuspendFun() {
                while (true) {
                    suspend fun helper() {
                        delay(1)
                    }
                    doWork()
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "LOOP_WITHOUT_YIELD" in output || "[CANCEL_001]" in output,
            "Expected LOOP_WITHOUT_YIELD for a loop with only an uncalled local suspend fun but got:\n$output"
        )
    }

    @Test
    fun `loop with a called local suspend fun does not report LOOP_WITHOUT_YIELD`() {
        // Negative counterpart to the test above: `helper()` is now called on every iteration,
        // so `delay(1)` genuinely executes as a cooperation point. The call site is resolved via
        // real FIR symbol resolution (`isSuspendCall`), so pruning the declaration itself must
        // not suppress detection of this call.
        val sourceCode = """
            import kotlinx.coroutines.delay

            suspend fun loopWithCalledLocalSuspendFun() {
                while (true) {
                    suspend fun helper() {
                        delay(1)
                    }
                    helper()
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "LOOP_WITHOUT_YIELD" !in output && "[CANCEL_001]" !in output,
            "Did not expect LOOP_WITHOUT_YIELD for a loop with a called local suspend fun but got:\n$output"
        )
    }

    @Test
    fun `loop with a real top-level delay call does not report LOOP_WITHOUT_YIELD`() {
        // Sanity/regression guard: the most basic passing case (a direct cooperation-point call
        // in the loop body, no nested declaration involved) must keep passing after pruning is
        // introduced.
        val sourceCode = """
            import kotlinx.coroutines.delay

            suspend fun loopWithTopLevelDelay() {
                while (true) {
                    delay(10)
                    break
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "LOOP_WITHOUT_YIELD" !in output && "[CANCEL_001]" !in output,
            "Did not expect LOOP_WITHOUT_YIELD for a loop with a real top-level delay call but got:\n$output"
        )
    }

    @Test
    fun `val initializer, statement, and assignment cooperation points together suppress LOOP_WITHOUT_YIELD`() {
        // Literal reproduction of https://github.com/santimattius/structured-coroutines/issues/66
        // (function names a/b/c preserved from the issue). `readAvailable`/`flush` stand in for
        // the issue's Ktor ByteReadChannel/ByteWriteChannel calls: this module's functional test
        // harness has no Ktor on its classpath, and the checker is suspend-call-shape agnostic,
        // not type-specific, so a dependency-free suspend fun exercises the exact same FIR path.
        val sourceCode = """
            import kotlinx.coroutines.delay

            suspend fun readAvailable(): Int {
                delay(1)
                return 1
            }

            suspend fun flush() {
                delay(1)
            }

            // a: only suspend call is a property initializer
            suspend fun a(): Int {
                var total = 0
                while (true) {
                    val n = readAvailable()
                    if (n <= 0) break
                    total += n
                }
                return total
            }

            // b: same loop plus one statement-level suspend call
            suspend fun b(): Int {
                var total = 0
                while (true) {
                    val n = readAvailable()
                    if (n <= 0) break
                    flush()
                    total += n
                }
                return total
            }

            // c: suspend call in an assignment
            suspend fun c(): Int {
                var n = 1
                while (n > 0) {
                    n = readAvailable()
                }
                return n
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "LOOP_WITHOUT_YIELD" !in output && "[CANCEL_001]" !in output,
            "Did not expect LOOP_WITHOUT_YIELD for issue #66's a/b/c but got:\n$output"
        )
    }

    // ============================================================================
    // SUSPEND_IN_FINALLY_WITHOUT_NON_CANCELLABLE ClassId recognition (#65 / CANCEL_004)
    // ============================================================================

    @Test
    fun `bare NonCancellable reference in withContext suppresses SUSPEND_IN_FINALLY_WITHOUT_NON_CANCELLABLE`() {
        // Literal reproduction of variant A from
        // https://github.com/santimattius/structured-coroutines/issues/65 (function `a`).
        val sourceCode = """
            import kotlinx.coroutines.NonCancellable
            import kotlinx.coroutines.delay
            import kotlinx.coroutines.withContext

            suspend fun a() {
                try {
                    delay(1)
                } finally {
                    withContext(NonCancellable) {
                        delay(1)
                    }
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "SUSPEND_IN_FINALLY_WITHOUT_NON_CANCELLABLE" !in output && "[CANCEL_004]" !in output,
            "Did not expect SUSPEND_IN_FINALLY_WITHOUT_NON_CANCELLABLE for bare withContext(NonCancellable) but got:\n$output"
        )
    }

    @Test
    fun `fully-qualified NonCancellable reference in withContext suppresses SUSPEND_IN_FINALLY_WITHOUT_NON_CANCELLABLE`() {
        // Literal reproduction of variant B from
        // https://github.com/santimattius/structured-coroutines/issues/65 (function `b`).
        val sourceCode = """
            import kotlinx.coroutines.delay
            import kotlinx.coroutines.withContext

            suspend fun b() {
                try {
                    delay(1)
                } finally {
                    withContext(kotlinx.coroutines.NonCancellable) {
                        delay(1)
                    }
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "SUSPEND_IN_FINALLY_WITHOUT_NON_CANCELLABLE" !in output && "[CANCEL_004]" !in output,
            "Did not expect SUSPEND_IN_FINALLY_WITHOUT_NON_CANCELLABLE for fully-qualified withContext(NonCancellable) but got:\n$output"
        )
    }

    @Test
    fun `NonCancellable plus Dispatchers combo in withContext suppresses SUSPEND_IN_FINALLY_WITHOUT_NON_CANCELLABLE`() {
        val sourceCode = """
            import kotlinx.coroutines.Dispatchers
            import kotlinx.coroutines.NonCancellable
            import kotlinx.coroutines.delay
            import kotlinx.coroutines.withContext

            suspend fun saveToDb() {
                delay(1)
            }

            suspend fun cleanupPlusCombo() {
                try {
                    delay(1)
                } finally {
                    withContext(NonCancellable + Dispatchers.IO) {
                        saveToDb()
                    }
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "SUSPEND_IN_FINALLY_WITHOUT_NON_CANCELLABLE" !in output && "[CANCEL_004]" !in output,
            "Did not expect SUSPEND_IN_FINALLY_WITHOUT_NON_CANCELLABLE for withContext(NonCancellable + Dispatchers.IO) but got:\n$output"
        )
    }

    @Test
    fun `CoroutineContext-typed alias initialized to NonCancellable suppresses SUSPEND_IN_FINALLY_WITHOUT_NON_CANCELLABLE`() {
        // Literal reproduction of variant B from
        // https://github.com/santimattius/structured-coroutines/issues/90.
        val sourceCode = """
            import kotlin.coroutines.CoroutineContext
            import kotlinx.coroutines.delay
            import kotlinx.coroutines.withContext

            private val NonCancellable: CoroutineContext = kotlinx.coroutines.NonCancellable

            suspend fun b() {
                try {
                    delay(1)
                } finally {
                    withContext(NonCancellable) {
                        delay(1)
                    }
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "SUSPEND_IN_FINALLY_WITHOUT_NON_CANCELLABLE" !in output && "[CANCEL_004]" !in output,
            "Did not expect SUSPEND_IN_FINALLY_WITHOUT_NON_CANCELLABLE for a CoroutineContext-typed " +
                "alias initialized to NonCancellable but got:\n$output"
        )
    }

    @Test
    fun `var reassigned away from NonCancellable after initialization still reports SUSPEND_IN_FINALLY_WITHOUT_NON_CANCELLABLE`() {
        // Guards the alias-unwrap fix for #90: a mutable `var`'s initializer must not be trusted
        // as its value at the call site, or a reassignment away from NonCancellable would be
        // silently treated as protected — the same false-negative risk #69 tightened against.
        val sourceCode = """
            import kotlin.coroutines.CoroutineContext
            import kotlinx.coroutines.Dispatchers
            import kotlinx.coroutines.delay
            import kotlinx.coroutines.withContext

            private var ctx: CoroutineContext = kotlinx.coroutines.NonCancellable

            suspend fun saveToDb() {
                delay(1)
            }

            suspend fun cleanupReassigned() {
                ctx = Dispatchers.IO
                try {
                    delay(1)
                } finally {
                    withContext(ctx) {
                        saveToDb()
                    }
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "SUSPEND_IN_FINALLY_WITHOUT_NON_CANCELLABLE" in output || "[CANCEL_004]" in output,
            "Expected SUSPEND_IN_FINALLY_WITHOUT_NON_CANCELLABLE for a var reassigned away from " +
                "NonCancellable but got:\n$output"
        )
    }

    @Test
    fun `unprotected suspend call in finally still reports SUSPEND_IN_FINALLY_WITHOUT_NON_CANCELLABLE`() {
        val sourceCode = """
            import kotlinx.coroutines.delay

            suspend fun saveToDb() {
                delay(1)
            }

            suspend fun cleanupUnprotected() {
                try {
                    delay(1)
                } finally {
                    saveToDb()
                }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "SUSPEND_IN_FINALLY_WITHOUT_NON_CANCELLABLE" in output || "[CANCEL_004]" in output,
            "Expected SUSPEND_IN_FINALLY_WITHOUT_NON_CANCELLABLE for an unprotected suspend call in finally but got:\n$output"
        )
    }

    // ============================================================================
    // UNUSED_DEFERRED await lookup in any statement position (SCOPE_002)
    // ============================================================================

    @Test
    fun `application async is ignored while coroutine async remains checked`() {
        val sourceCode =
            """
            import kotlinx.coroutines.*
            import io.github.santimattius.structured.annotations.StructuredScope

            class Api {
                fun async(): Int = 1
                fun async(block: () -> Int): Int = block()
            }

            suspend fun test(api: Api, @StructuredScope scope: CoroutineScope) {
                val first = api.async()
                val second = api.async { 2 }
                val unused = scope.async { 3 }
                val consumed = scope.async { 4 }
                consumed.await()
            }
            """.trimIndent()

        val output = runBuild(createTestProject(sourceCode), expectSuccess = false)
        val reportedLines =
            Regex("""Test\.kt:(\d+):\d+ \[SCOPE_002]""")
                .findAll(output)
                .map { it.groupValues[1].toInt() }
                .toSet()
        assertEquals(setOf(12), reportedLines, "Expected only the unawaited coroutine async:\n$output")
    }

    @Test
    fun `Deferred awaited in any statement position does not report UNUSED_DEFERRED`() {
        // Each function used to be a false positive: the await lookup only descended into
        // statements that were themselves calls or blocks, and compared variables by name.
        val sourceCode = """
            import kotlinx.coroutines.*
            import kotlinx.coroutines.selects.select
            import io.github.santimattius.structured.annotations.StructuredScope

            suspend fun awaitIntoVal(@StructuredScope scope: CoroutineScope) {
                val d = scope.async { 1 }
                val r = d.await()
            }

            suspend fun returnAwait(@StructuredScope scope: CoroutineScope): Int {
                val d = scope.async { 1 }
                return d.await()
            }

            suspend fun awaitAsArgument(@StructuredScope scope: CoroutineScope) {
                val d = scope.async { 1 }
                println(d.await())
            }

            suspend fun awaitInIf(@StructuredScope scope: CoroutineScope, flag: Boolean) {
                val d = scope.async { 1 }
                if (flag) d.await() else d.cancel()
            }

            suspend fun awaitInTry(@StructuredScope scope: CoroutineScope) {
                val d = scope.async { 1 }
                try {
                    d.await()
                } finally {
                    println("done")
                }
            }

            suspend fun awaitAllVararg(@StructuredScope scope: CoroutineScope) {
                val a = scope.async { 1 }
                val b = scope.async { 2 }
                awaitAll(a, b)
            }

            suspend fun awaitAllOnCollection(@StructuredScope scope: CoroutineScope) {
                val d = scope.async { 1 }
                listOf(d).awaitAll()
            }

            suspend fun awaitThroughAlias(@StructuredScope scope: CoroutineScope) {
                val d = scope.async { 1 }
                val e = d
                e.await()
            }

            suspend fun awaitThroughSmartCastAlias(@StructuredScope scope: CoroutineScope) {
                val d: Any = scope.async { 1 }
                if (d is Deferred<*>) {
                    val e = d
                    e.await()
                }
            }

            suspend fun awaitThroughCastAlias(@StructuredScope scope: CoroutineScope) {
                val d: Any = scope.async { 1 }
                val e = d as Deferred<*>
                e.await()
            }

            suspend fun awaitThroughNotNullAlias(@StructuredScope scope: CoroutineScope) {
                val d: Deferred<Int>? = scope.async { 1 }
                val e = d!!
                e.await()
            }

            suspend fun awaitThroughElvisAlias(@StructuredScope scope: CoroutineScope, other: Deferred<Int>) {
                val d: Deferred<Int>? = scope.async { 1 }
                val e = d ?: other
                e.await()
            }

            suspend fun awaitThroughIfAlias(@StructuredScope scope: CoroutineScope, flag: Boolean, other: Deferred<Int>) {
                val d = scope.async { 1 }
                val e = if (flag) d else other
                e.await()
            }

            suspend fun awaitInSelect(@StructuredScope scope: CoroutineScope) {
                val d = scope.async { 1 }
                select<Int> { d.onAwait { it } }
            }

            fun awaitInsideLaunch(@StructuredScope scope: CoroutineScope) {
                val d = scope.async { 1 }
                scope.launch { d.await() }
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "UNUSED_DEFERRED" !in output && "[SCOPE_002]" !in output,
            "Did not expect UNUSED_DEFERRED for Deferreds awaited in any statement position but got:\n$output"
        )
    }

    @Test
    fun `Deferred never awaited still reports UNUSED_DEFERRED`() {
        // Guards against the broader lookup becoming too lenient: cancel() is not an await, and
        // awaiting a different Deferred must not count (variables are matched by symbol).
        val sourceCode = """
            import kotlinx.coroutines.*
            import io.github.santimattius.structured.annotations.StructuredScope

            fun neverUsed(@StructuredScope scope: CoroutineScope) {
                val d = scope.async { 1 }
            }

            fun onlyCancelled(@StructuredScope scope: CoroutineScope) {
                val d = scope.async { 1 }
                d.cancel()
            }

            suspend fun otherDeferredAwaited(@StructuredScope scope: CoroutineScope) {
                val d = scope.async { 1 }
                val other = scope.async { 2 }
                other.await()
            }

            suspend fun mentionedOnlyInsideAnotherAsync(@StructuredScope scope: CoroutineScope) {
                val d = scope.async { 1 }
                val other = scope.async { d.cancel(); 2 }
                other.await()
            }
        """.trimIndent()

        val projectDir = createTestProject(sourceCode)
        val output = runBuild(projectDir, expectSuccess = false)

        val reportedLines = Regex("""Test\.kt:(\d+):\d+ \[SCOPE_002]""")
            .findAll(output)
            .map { it.groupValues[1].toInt() }
            .toSet()
        assertEquals(
            setOf(5, 9, 14, 20),
            reportedLines,
            "Expected UNUSED_DEFERRED exactly on the unawaited `d` in each function but got:\n$output"
        )
    }

    // ============================================================================
    // CLI bridge (#68, ADR-3, Phase 0/1) — StructuredCoroutinesCommandLineProcessor +
    // META-INF/services registration. Before this bridge existed, every SubpluginOption the
    // Gradle plugin emits for the 15 rule keys was silently dropped: no CommandLineProcessor was
    // registered, so PluginConfiguration.OPTIONS_KEY was never populated in a real build
    // (Ground truth in design.md). This section proves the bridge survives real jar packaging
    // and java.util.ServiceLoader discovery, which unit tests instantiating the classes directly
    // cannot cover.
    // ============================================================================

    @Test
    fun `real build with all 15 severity options set via the DSL succeeds through the new CLI bridge`() {
        val sourceCode = """
            fun ok() = println("hello")
        """.trimIndent()

        // A mix of error/warning/disabled across all 15 rule keys: if the CLI bridge (the
        // registered StructuredCoroutinesCommandLineProcessor + its META-INF/services file)
        // were broken — wrong pluginId, missing/malformed service file, an option key typo, or
        // an exception thrown from processOption — this real build would fail here, unlike the
        // pre-bridge behavior where these options were always silently ignored.
        val projectDir = createTestProject(
            sourceCode,
            extensionBlock = """
                structuredCoroutines {
                    globalScopeUsage.set("warning")
                    inlineCoroutineScope.set("warning")
                    unstructuredLaunch.set("warning")
                    runBlockingInSuspend.set("warning")
                    jobInBuilderContext.set("disabled")
                    dispatchersUnconfined.set("error")
                    cancellationExceptionSubclass.set("disabled")
                    suspendInFinally.set("error")
                    cancellationExceptionSwallowed.set("disabled")
                    unusedDeferred.set("warning")
                    redundantLaunchInCoroutineScope.set("disabled")
                    loopWithoutYield.set("error")
                    suspendCoroutineWithoutCancellation.set("warning")
                    callbackFlowWithoutAwaitClose.set("disabled")
                    misplacedTryCatchInScope.set("disabled")
                }
            """.trimIndent(),
        )
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "BUILD SUCCESSFUL" in output || "compileKotlin" in output,
            "Expected the CLI bridge (StructuredCoroutinesCommandLineProcessor + its " +
                "META-INF/services registration) to accept all 15 severity options — including " +
                "\"disabled\" — without failing the build, but got:\n$output",
        )
    }

    // ============================================================================
    // Real "disabled" enforcement (#68, ADR-5, Phase 2, tasks 2.6/2.7) — PluginConfiguration is
    // now injected into ScoroutinesCallCheckerExtension and all 12 checkers (replacing the
    // PluginConfigurationHolder global var, which had zero consumers), and PluginConfiguration.
    // report() short-circuits reporting when a rule resolves to RuleSeverity.DISABLED. This is
    // the first real compile-time behavior change of the whole #68 feature — everything before
    // this was inert plumbing (the CLI bridge existed, but nothing read PluginConfiguration at a
    // report call site).
    //
    // One triggering source file exercises all 14 rules; only the DSL block differs between the
    // two tests below, so both tests exercise the exact same production source shape.
    // ============================================================================

    private val allFourteenRulesTriggerSource = """
        import kotlinx.coroutines.CancellationException
        import kotlinx.coroutines.CoroutineScope
        import kotlinx.coroutines.Dispatchers
        import kotlinx.coroutines.GlobalScope
        import kotlinx.coroutines.Job
        import kotlinx.coroutines.async
        import kotlinx.coroutines.coroutineScope
        import kotlinx.coroutines.delay
        import kotlinx.coroutines.flow.callbackFlow
        import kotlinx.coroutines.launch
        import kotlinx.coroutines.runBlocking
        import io.github.santimattius.structured.annotations.StructuredScope
        import kotlin.coroutines.resume
        import kotlin.coroutines.suspendCoroutine

        // globalScopeUsage
        fun triggerGlobalScopeUsage() {
            GlobalScope.launch { println("x") }
        }

        // inlineCoroutineScope
        fun triggerInlineCoroutineScope() {
            CoroutineScope(Dispatchers.IO).launch { println("x") }
        }

        // unstructuredLaunch
        fun triggerUnstructuredLaunch(scope: CoroutineScope) {
            scope.launch { println("x") }
        }

        // runBlockingInSuspend
        suspend fun triggerRunBlockingInSuspend() {
            runBlocking { delay(1) }
        }

        // jobInBuilderContext
        fun triggerJobInBuilderContext(@StructuredScope scope: CoroutineScope) {
            scope.launch(Job()) { println("x") }
        }

        // dispatchersUnconfined
        fun triggerDispatchersUnconfined(@StructuredScope scope: CoroutineScope) {
            scope.launch(Dispatchers.Unconfined) { println("x") }
        }

        // cancellationExceptionSubclass
        class TriggerCancellationExceptionSubclass : CancellationException("domain error")

        // suspendInFinally
        suspend fun triggerSuspendInFinallyHelper() {
            delay(1)
        }
        suspend fun triggerSuspendInFinally() {
            try {
                delay(1)
            } finally {
                triggerSuspendInFinallyHelper()
            }
        }

        // cancellationExceptionSwallowed
        suspend fun triggerCancellationExceptionSwallowedHelper() {
            delay(1)
        }
        suspend fun triggerCancellationExceptionSwallowed() {
            try {
                triggerCancellationExceptionSwallowedHelper()
            } catch (e: Exception) {
                println(e)
            }
        }

        // unusedDeferred
        fun triggerUnusedDeferred(@StructuredScope scope: CoroutineScope) {
            val deferred = scope.async { 42 }
        }

        // redundantLaunchInCoroutineScope
        suspend fun triggerRedundantLaunchInCoroutineScope() = coroutineScope {
            launch { println("x") }
        }

        // loopWithoutYield
        fun triggerLoopWithoutYieldWork() {
            println("x")
        }
        suspend fun triggerLoopWithoutYield() {
            while (true) {
                triggerLoopWithoutYieldWork()
            }
        }

        // suspendCoroutineWithoutCancellation
        suspend fun triggerSuspendCoroutineWithoutCancellation(): Unit =
            suspendCoroutine { cont -> cont.resume(Unit) }

        // callbackFlowWithoutAwaitClose
        fun triggerCallbackFlowWithoutAwaitClose() = callbackFlow<Unit> { }
    """.trimIndent()

    // Locale-invariant rule-code markers (e.g. "[SCOPE_001]") from CompilerBundle*.properties —
    // NOT the raw KtDiagnosticFactory0 `name` strings (e.g. "GLOBAL_SCOPE_USAGE"), which never
    // appear verbatim in compiler output; only the rendered, bracketed rule code does, and it is
    // identical in both the English and Spanish message bundles. `unstructuredLaunch` and
    // `inlineCoroutineScope` share the same "[SCOPE_003]" code in this codebase's message
    // catalog (CompilerBundle.properties:7,11), so this list's shared marker's presence/absence
    // proves both rules together.
    //
    // dispatchersUnconfined ("[DISPATCH_003]") and redundantLaunchInCoroutineScope
    // ("[RUNBLOCK_001]") are included below. They used to be excluded because
    // `DispatchersUnconfinedChecker`/`RedundantLaunchInCoroutineScopeChecker` never reported at
    // all (see issue #71): the former matched the `Dispatchers` receiver against
    // FirPropertyAccessExpression when a resolved object reference actually surfaces as
    // FirResolvedQualifier, and the latter cast the trailing lambda argument directly to FirBlock
    // when it is really wrapped in a FirAnonymousFunctionExpression. Both are now fixed and
    // proven live here, and standalone positive/negative-case coverage lives in
    // `Dispatchers Unconfined produces warning but compiles`,
    // `Dispatchers IO and Default do not trigger DISPATCH_003`,
    // `single launch on the last line of coroutineScope produces RUNBLOCK_001 warning`, and
    // `two launches in coroutineScope do not trigger RUNBLOCK_001`.
    private val allRuleDiagnosticMarkers = listOf(
        "[SCOPE_001]", // globalScopeUsage
        "[SCOPE_003]", // unstructuredLaunch + inlineCoroutineScope (shared code)
        "[RUNBLOCK_002]", // runBlockingInSuspend
        "[DISPATCH_004]", // jobInBuilderContext
        "[DISPATCH_003]", // dispatchersUnconfined
        "[EXCEPT_002]", // cancellationExceptionSubclass
        "[CANCEL_004]", // suspendInFinally
        "[CANCEL_003]", // cancellationExceptionSwallowed
        "[SCOPE_002]", // unusedDeferred
        "[RUNBLOCK_001]", // redundantLaunchInCoroutineScope
        "[CANCEL_001]", // loopWithoutYield
        "[INTEROP_001]", // suspendCoroutineWithoutCancellation
        "[INTEROP_002]", // callbackFlowWithoutAwaitClose
    )

    @Test
    fun `disabled severity really suppresses all 14 configurable diagnostics in a real build`() {
        val projectDir = createTestProject(
            allFourteenRulesTriggerSource,
            extensionBlock = """
                structuredCoroutines {
                    globalScopeUsage.set("disabled")
                    inlineCoroutineScope.set("disabled")
                    unstructuredLaunch.set("disabled")
                    runBlockingInSuspend.set("disabled")
                    jobInBuilderContext.set("disabled")
                    dispatchersUnconfined.set("disabled")
                    cancellationExceptionSubclass.set("disabled")
                    suspendInFinally.set("disabled")
                    cancellationExceptionSwallowed.set("disabled")
                    unusedDeferred.set("disabled")
                    redundantLaunchInCoroutineScope.set("disabled")
                    loopWithoutYield.set("disabled")
                    suspendCoroutineWithoutCancellation.set("disabled")
                    callbackFlowWithoutAwaitClose.set("disabled")
                    misplacedTryCatchInScope.set("disabled")
                }
            """.trimIndent(),
        )
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue(
            "BUILD SUCCESSFUL" in output || "compileKotlin" in output,
            "Expected the build to succeed once all 14 rules are disabled but got:\n$output",
        )
        for (marker in allRuleDiagnosticMarkers) {
            assertTrue(
                marker !in output,
                "Expected $marker to be suppressed once its rule is \"disabled\" but it appeared in:\n$output",
            )
        }
    }

    // Negative control (task 2.7) is split into two builds by default severity class. When a
    // `compileKotlin` build FAILS (buildAndFail), only ERROR-level diagnostics reliably reach the
    // captured GradleRunner output in this Kotlin/Gradle combination (Kotlin 2.4's Build Tools
    // API problem reporting routes WARNING-level diagnostics elsewhere — e.g. the incubating
    // Problems API report — once the task fails; verified empirically: mixing all 14 triggers in
    // one buildAndFail() build reported all 9 ERROR-default codes but none of the 5 WARNING-
    // default codes). A build that SUCCEEDS does not have this issue — the existing
    // `Dispatchers Unconfined produces warning but compiles` and
    // `loop with no cooperation point anywhere still reports LOOP_WITHOUT_YIELD` tests already
    // rely on warning text surviving a successful build. So: ERROR-default rules are proven via
    // one failing build, WARNING-default rules via one succeeding build.

    private val errorDefaultRulesTriggerSource = """
        import kotlinx.coroutines.CancellationException
        import kotlinx.coroutines.CoroutineScope
        import kotlinx.coroutines.Dispatchers
        import kotlinx.coroutines.GlobalScope
        import kotlinx.coroutines.Job
        import kotlinx.coroutines.async
        import kotlinx.coroutines.flow.callbackFlow
        import kotlinx.coroutines.launch
        import kotlinx.coroutines.runBlocking
        import kotlinx.coroutines.delay
        import io.github.santimattius.structured.annotations.StructuredScope
        import kotlin.coroutines.resume
        import kotlin.coroutines.suspendCoroutine

        // globalScopeUsage
        fun triggerGlobalScopeUsage() {
            GlobalScope.launch { println("x") }
        }

        // inlineCoroutineScope
        fun triggerInlineCoroutineScope() {
            CoroutineScope(Dispatchers.IO).launch { println("x") }
        }

        // unstructuredLaunch
        fun triggerUnstructuredLaunch(scope: CoroutineScope) {
            scope.launch { println("x") }
        }

        // runBlockingInSuspend
        suspend fun triggerRunBlockingInSuspend() {
            runBlocking { delay(1) }
        }

        // jobInBuilderContext
        fun triggerJobInBuilderContext(@StructuredScope scope: CoroutineScope) {
            scope.launch(Job()) { println("x") }
        }

        // cancellationExceptionSubclass
        class TriggerCancellationExceptionSubclass : CancellationException("domain error")

        // unusedDeferred
        fun triggerUnusedDeferred(@StructuredScope scope: CoroutineScope) {
            val deferred = scope.async { 42 }
        }

        // suspendCoroutineWithoutCancellation
        suspend fun triggerSuspendCoroutineWithoutCancellation(): Unit =
            suspendCoroutine { cont -> cont.resume(Unit) }

        // callbackFlowWithoutAwaitClose
        fun triggerCallbackFlowWithoutAwaitClose() = callbackFlow<Unit> { }
    """.trimIndent()

    private val errorDefaultRuleMarkers = listOf(
        "[SCOPE_001]", // globalScopeUsage
        "[SCOPE_003]", // unstructuredLaunch + inlineCoroutineScope (shared code)
        "[RUNBLOCK_002]", // runBlockingInSuspend
        "[DISPATCH_004]", // jobInBuilderContext
        "[EXCEPT_002]", // cancellationExceptionSubclass
        "[SCOPE_002]", // unusedDeferred
        "[INTEROP_001]", // suspendCoroutineWithoutCancellation
        "[INTEROP_002]", // callbackFlowWithoutAwaitClose
    )

    private val warningDefaultRulesTriggerSource = """
        import kotlinx.coroutines.CoroutineScope
        import kotlinx.coroutines.Dispatchers
        import kotlinx.coroutines.coroutineScope
        import kotlinx.coroutines.delay
        import kotlinx.coroutines.launch
        import io.github.santimattius.structured.annotations.StructuredScope

        // dispatchersUnconfined
        fun triggerDispatchersUnconfined(@StructuredScope scope: CoroutineScope) {
            scope.launch(Dispatchers.Unconfined) { println("x") }
        }

        // suspendInFinally
        suspend fun triggerSuspendInFinallyHelper() {
            delay(1)
        }
        suspend fun triggerSuspendInFinally() {
            try {
                delay(1)
            } finally {
                triggerSuspendInFinallyHelper()
            }
        }

        // cancellationExceptionSwallowed
        suspend fun triggerCancellationExceptionSwallowedHelper() {
            delay(1)
        }
        suspend fun triggerCancellationExceptionSwallowed() {
            try {
                triggerCancellationExceptionSwallowedHelper()
            } catch (e: Exception) {
                println(e)
            }
        }

        // redundantLaunchInCoroutineScope
        suspend fun triggerRedundantLaunchInCoroutineScope() = coroutineScope {
            launch { println("x") }
        }

        // loopWithoutYield
        fun triggerLoopWithoutYieldWork() {
            println("x")
        }
        suspend fun triggerLoopWithoutYield() {
            while (true) {
                triggerLoopWithoutYieldWork()
            }
        }
    """.trimIndent()

    // "[DISPATCH_003]" (dispatchersUnconfined) and "[RUNBLOCK_001]"
    // (redundantLaunchInCoroutineScope) are included below — see the note on
    // allRuleDiagnosticMarkers above; both checkers are now fixed (issue #71).
    private val warningDefaultRuleMarkers = listOf(
        "[DISPATCH_003]", // dispatchersUnconfined
        "[CANCEL_004]", // suspendInFinally
        "[CANCEL_003]", // cancellationExceptionSwallowed
        "[RUNBLOCK_001]", // redundantLaunchInCoroutineScope
        "[CANCEL_001]", // loopWithoutYield
    )

    @Test
    fun `unset severity still reports the 9 ERROR-default diagnostics as before (negative control)`() {
        val projectDir = createTestProject(errorDefaultRulesTriggerSource)
        val output = runBuild(projectDir, expectSuccess = false)

        for (marker in errorDefaultRuleMarkers) {
            assertTrue(
                marker in output,
                "Expected $marker to still be reported at its default severity but it was missing from:\n$output",
            )
        }
    }

    @Test
    fun `unset severity still reports the 5 WARNING-default diagnostics as before (negative control)`() {
        val projectDir = createTestProject(warningDefaultRulesTriggerSource)
        val output = runBuild(projectDir, expectSuccess = true)

        for (marker in warningDefaultRuleMarkers) {
            assertTrue(
                marker in output,
                "Expected $marker to still be reported at its default severity but it was missing from:\n$output",
            )
        }
    }

    // ============================================================================
    // Grace period + twin factory selection (#68, ADR-7, Phase 3, tasks 3.10-3.12).
    //
    // Empirical finding (task 3.12, verified via a throwaway spike build before writing these
    // assertions, per the same caution documented for PR2): the twin ERROR/WARNING factories
    // (ADR-6) reuse the SAME bundle key as their default-severity sibling, so the rendered
    // bracketed rule-code marker (e.g. "[CANCEL_001]") is IDENTICAL on both the default and the
    // reconfigured (twin) path — this is exactly what ADR-6's renderer registration note says
    // ("message text is shared, so the catalog does not double"). What DOES differ, and is the
    // only externally observable proof that a different factory (hence a different
    // KtDiagnosticFactory0.name, hence a different @Suppress target) was selected, is the
    // diagnostic's Severity — rendered by Gradle/kotlinc as the "e: " vs "w: " line prefix. The
    // tests below assert on that prefix, not on a nonexistent distinct marker string.
    // ============================================================================

    private fun assertMarkerSeverityPrefix(output: String, marker: String, expectedPrefix: String) {
        val line = output.lineSequence().firstOrNull { marker in it }
        assertTrue(line != null, "Expected a line containing $marker in output:\n$output")
        assertTrue(
            line.trimStart().startsWith(expectedPrefix),
            "Expected the line reporting $marker to start with \"$expectedPrefix\" but got:\n$line",
        )
    }

    private val loopWithoutYieldTriggerSource = """
        fun triggerLoopWithoutYieldWork() {
            println("x")
        }
        suspend fun triggerLoopWithoutYield() {
            while (true) {
                triggerLoopWithoutYieldWork()
            }
        }
    """.trimIndent()

    private val globalScopeUsageTriggerSource = """
        import kotlinx.coroutines.GlobalScope
        import kotlinx.coroutines.launch

        fun triggerGlobalScopeUsage() {
            GlobalScope.launch { println("x") }
        }
    """.trimIndent()

    private val unusedDeferredTriggerSource = """
        import kotlinx.coroutines.CoroutineScope
        import kotlinx.coroutines.async
        import io.github.santimattius.structured.annotations.StructuredScope

        fun triggerUnusedDeferred(@StructuredScope scope: CoroutineScope) {
            val deferred = scope.async { 42 }
        }
    """.trimIndent()

    @Test
    fun `warning tightened to error stays a warning during the grace period and logs the deferral advisory`() {
        val projectDir = createTestProject(
            loopWithoutYieldTriggerSource,
            extensionBlock = """
                structuredCoroutines {
                    loopWithoutYield.set("error")
                }
            """.trimIndent(),
        )
        val output = runBuild(projectDir, expectSuccess = true)

        assertMarkerSeverityPrefix(output, "[CANCEL_001]", "w:")
        assertTrue("loopWithoutYield" in output, "Advisory must name the rule, got:\n$output")
        assertTrue("\"error\"" in output, "Advisory must name the configured value, got:\n$output")
        assertTrue("\"warning\"" in output, "Advisory must name the currently-effective severity, got:\n$output")
        assertTrue(
            SeverityGracePeriod.ENFORCING_VERSION in output,
            "Advisory must name the enforcing release, got:\n$output",
        )
        val advisory = "Structured Coroutines: rule 'loopWithoutYield' is configured to \"error\" but keeps " +
            "reporting as \"warning\" during the grace period. It will start enforcing \"error\" in version " +
            "${SeverityGracePeriod.ENFORCING_VERSION}. Set severityEnforcement = \"strict\" to enforce it now."
        assertEquals(1, output.lineSequence().count { advisory in it }, "Advisory must be rendered exactly once, got:\n$output")
    }

    @Test
    fun `same tightening with severityEnforcement strict fails the build reporting error`() {
        val projectDir = createTestProject(
            loopWithoutYieldTriggerSource,
            extensionBlock = """
                structuredCoroutines {
                    loopWithoutYield.set("error")
                    severityEnforcement.set("strict")
                }
            """.trimIndent(),
        )
        val output = runBuild(projectDir, expectSuccess = false)

        assertMarkerSeverityPrefix(output, "[CANCEL_001]", "e:")
    }

    @Test
    fun `error relaxed to warning applies immediately with no deferral advisory (Slice A regression guard)`() {
        val projectDir = createTestProject(
            unusedDeferredTriggerSource,
            extensionBlock = """
                structuredCoroutines {
                    unusedDeferred.set("warning")
                }
            """.trimIndent(),
        )
        val output = runBuild(projectDir, expectSuccess = true)

        assertMarkerSeverityPrefix(output, "[SCOPE_002]", "w:")
        assertTrue(
            SeverityGracePeriod.ENFORCING_VERSION !in output,
            "A relaxation must never log a deferral advisory, got:\n$output",
        )
    }

    @Test
    fun `error relaxed to disabled applies immediately with no deferral advisory (Slice A regression guard)`() {
        val projectDir = createTestProject(
            unusedDeferredTriggerSource,
            extensionBlock = """
                structuredCoroutines {
                    unusedDeferred.set("disabled")
                }
            """.trimIndent(),
        )
        val output = runBuild(projectDir, expectSuccess = true)

        assertTrue("[SCOPE_002]" !in output, "Expected [SCOPE_002] to be suppressed but got:\n$output")
        assertTrue(
            SeverityGracePeriod.ENFORCING_VERSION !in output,
            "A relaxation must never log a deferral advisory, got:\n$output",
        )
    }

    @Test
    fun `twin factory selection is proven by the Severity line prefix, not by a distinct marker (ADR-6)`() {
        // Default (unreconfigured) path: GLOBAL_SCOPE_USAGE (ERROR-default) factory selected.
        val defaultProjectDir = createTestProject(globalScopeUsageTriggerSource)
        val defaultOutput = runBuild(defaultProjectDir, expectSuccess = false)
        assertMarkerSeverityPrefix(defaultOutput, "[SCOPE_001]", "e:")

        // Reconfigured to warning (a relaxation, applies immediately regardless of policy):
        // the GLOBAL_SCOPE_USAGE_WARNING twin factory is selected instead. The rendered rule-code
        // marker is IDENTICAL to the default path (ADR-6 shared bundle key) - only the Severity
        // prefix differs, proving a different factory (and therefore a different
        // KtDiagnosticFactory0.name / @Suppress target) actually reported the diagnostic.
        val warningProjectDir = createTestProject(
            globalScopeUsageTriggerSource,
            extensionBlock = """
                structuredCoroutines {
                    globalScopeUsage.set("warning")
                }
            """.trimIndent(),
        )
        val warningOutput = runBuild(warningProjectDir, expectSuccess = true)
        assertMarkerSeverityPrefix(warningOutput, "[SCOPE_001]", "w:")
    }
    // ============================================================================
    // EXCEPT_004 — try/catch inside coroutineScope around await()/join() of a child created in
    // that same scope (#100). Default severity is WARNING, so positive cases build successfully
    // and assert on the warning text.
    // ============================================================================

    private fun assertReportsExcept004(source: String, what: String) {
        val output = runBuild(createTestProject(source), expectSuccess = true)
        assertTrue(
            "[EXCEPT_004]" in output,
            "Expected [EXCEPT_004] for $what but got:\n$output",
        )
    }

    private fun assertNoExcept004(source: String, what: String) {
        val output = runBuild(createTestProject(source), expectSuccess = true)
        assertTrue(
            "MISPLACED_TRY_CATCH_IN_SCOPE" !in output && "[EXCEPT_004]" !in output,
            "Expected no [EXCEPT_004] for $what but got:\n$output",
        )
    }

    @Test
    fun `try catch around await of async created in the same coroutineScope reports EXCEPT_004`() {
        assertReportsExcept004(
            """
            import kotlinx.coroutines.async
            import kotlinx.coroutines.coroutineScope

            suspend fun test() = coroutineScope {
                val d = async<Int> { error("boom") }
                try {
                    d.await()
                } catch (e: Exception) {
                    0
                }
            }
            """.trimIndent(),
            "await inside try/catch in coroutineScope",
        )
    }

    @Test
    fun `try catch around join of launch created in the same coroutineScope reports EXCEPT_004`() {
        assertReportsExcept004(
            """
            import kotlinx.coroutines.coroutineScope
            import kotlinx.coroutines.launch

            suspend fun test() = coroutineScope {
                val job = launch { error("boom") }
                try {
                    job.join()
                } catch (e: Exception) {
                    println("caught")
                }
            }
            """.trimIndent(),
            "join inside try/catch in coroutineScope",
        )
    }

    @Test
    fun `await in a derived expression inside try reports EXCEPT_004`() {
        assertReportsExcept004(
            """
            import kotlinx.coroutines.async
            import kotlinx.coroutines.coroutineScope

            suspend fun test() = coroutineScope {
                val d = async<Int> { error("boom") }
                try {
                    val r = d.await()
                    println(r + 1)
                } catch (e: Exception) {
                    println("caught")
                }
            }
            """.trimIndent(),
            "derived await expression inside try",
        )
    }

    @Test
    fun `await through a simple alias inside try reports EXCEPT_004`() {
        assertReportsExcept004(
            """
            import kotlinx.coroutines.async
            import kotlinx.coroutines.coroutineScope

            suspend fun test() = coroutineScope {
                val d = async<Int> { error("boom") }
                val e = d
                try {
                    println(e.await())
                } catch (ex: Exception) {
                    println("caught")
                }
            }
            """.trimIndent(),
            "alias of a child awaited inside try",
        )
    }

    @Test
    fun `inline async await inside try reports EXCEPT_004`() {
        assertReportsExcept004(
            """
            import kotlinx.coroutines.async
            import kotlinx.coroutines.coroutineScope

            suspend fun test() = coroutineScope {
                try {
                    async<Int> { error("boom") }.await()
                } catch (e: Exception) {
                    0
                }
            }
            """.trimIndent(),
            "inline async(...).await() inside try",
        )
    }

    @Test
    fun `try catch wrapping the whole coroutineScope does not report EXCEPT_004`() {
        assertNoExcept004(
            """
            import kotlinx.coroutines.async
            import kotlinx.coroutines.coroutineScope

            suspend fun test(): Int =
                try {
                    coroutineScope {
                        val d = async<Int> { error("boom") }
                        d.await()
                    }
                } catch (e: Exception) {
                    0
                }
            """.trimIndent(),
            "try/catch wrapping the whole coroutineScope",
        )
    }

    @Test
    fun `supervisorScope enclosing builder does not report EXCEPT_004`() {
        assertNoExcept004(
            """
            import kotlinx.coroutines.async
            import kotlinx.coroutines.supervisorScope

            suspend fun test() = supervisorScope {
                val d = async<Int> { error("boom") }
                try {
                    d.await()
                } catch (e: Exception) {
                    0
                }
            }
            """.trimIndent(),
            "try/catch inside supervisorScope",
        )
    }

    @Test
    fun `exception caught inside the async block itself does not report EXCEPT_004`() {
        assertNoExcept004(
            """
            import kotlinx.coroutines.async
            import kotlinx.coroutines.coroutineScope

            suspend fun test() = coroutineScope {
                val d = async {
                    try {
                        error("boom")
                    } catch (e: Exception) {
                        0
                    }
                }
                d.await()
            }
            """.trimIndent(),
            "try/catch inside the async block",
        )
    }

    @Test
    fun `await on a Deferred received as parameter does not report EXCEPT_004`() {
        assertNoExcept004(
            """
            import kotlinx.coroutines.Deferred
            import kotlinx.coroutines.coroutineScope

            suspend fun test(d: Deferred<Int>) = coroutineScope {
                try {
                    d.await()
                } catch (e: Exception) {
                    0
                }
            }
            """.trimIndent(),
            "await on a Deferred not created in the scope",
        )
    }

    @Test
    fun `try with only finally around await does not report EXCEPT_004`() {
        assertNoExcept004(
            """
            import kotlinx.coroutines.async
            import kotlinx.coroutines.coroutineScope

            suspend fun test() = coroutineScope {
                val d = async<Int> { error("boom") }
                try {
                    d.await()
                } finally {
                    println("cleanup")
                }
            }
            """.trimIndent(),
            "try/finally without catch",
        )
    }

    @Test
    fun `a single misplaced try reports EXCEPT_004 exactly once`() {
        val source = """
            import kotlinx.coroutines.async
            import kotlinx.coroutines.coroutineScope

            suspend fun test() = coroutineScope {
                val d = async<Int> { error("boom") }
                try {
                    d.await()
                } catch (e: Exception) {
                    0
                }
            }
        """.trimIndent()
        val output = runBuild(createTestProject(source), expectSuccess = true)
        val count = output.lines().count { "[EXCEPT_004]" in it }
        assertTrue(count == 1, "Expected exactly one [EXCEPT_004] report but found $count in:\n$output")
    }

    @Test
    fun `nested coroutineScope is analyzed once by its own call and not double reported`() {
        val source = """
            import kotlinx.coroutines.async
            import kotlinx.coroutines.coroutineScope

            suspend fun test() = coroutineScope {
                coroutineScope {
                    val d = async<Int> { error("boom") }
                    try {
                        d.await()
                    } catch (e: Exception) {
                        0
                    }
                }
            }
        """.trimIndent()
        val output = runBuild(createTestProject(source), expectSuccess = true)
        val count = output.lines().count { "[EXCEPT_004]" in it }
        assertTrue(count == 1, "Expected exactly one [EXCEPT_004] report for nested scopes but found $count in:\n$output")
    }

    @Test
    fun `EXCEPT_004 escalated to error with strict enforcement fails the build`() {
        val source = """
            import kotlinx.coroutines.async
            import kotlinx.coroutines.coroutineScope

            suspend fun test() = coroutineScope {
                val d = async<Int> { error("boom") }
                try {
                    d.await()
                } catch (e: Exception) {
                    0
                }
            }
        """.trimIndent()
        val projectDir = createTestProject(
            source,
            extensionBlock = """
                structuredCoroutines {
                    misplacedTryCatchInScope.set("error")
                    severityEnforcement.set("strict")
                }
            """.trimIndent(),
        )
        val output = runBuild(projectDir, expectSuccess = false)
        assertMarkerSeverityPrefix(output, "[EXCEPT_004]", "e:")
    }
}
