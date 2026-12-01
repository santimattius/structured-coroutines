/**
 * Copyright 2026 Santiago Mattiauda
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.jvm.toolchain.JavaToolchainService

plugins {
    alias(libs.plugins.kotlin.jvm)
    id("org.jetbrains.intellij.platform") version
        libs.versions.intellij.platform
            .get()
}

group = "io.github.santimattius"
version = "1.2.3"

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        intellijIdeaUltimate(
            libs.versions.intellij.ide
                .get(),
        )
        bundledPlugin("org.jetbrains.kotlin")
        bundledPlugin("com.intellij.java")
        pluginVerifier()
        testFramework(org.jetbrains.intellij.platform.gradle.TestFrameworkType.Platform)
    }

    // Jupiter 5.11+ / Platform 1.11+ — Gradle 9's JUnitPlatform worker expects newer platform APIs
    // (e.g. CloseAction.closeAutoCloseables); pinning avoids NoSuchMethodError with mixed transitive versions.
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.4")
    // IntelliJ Platform testFramework still loads JUnit5TestSessionListener (needs JUnit 4 TestCase),
    // and BasePlatformTestCase fixture tests extend junit.framework.TestCase at compile time.
    testImplementation("junit:junit:4.13.2")
    // Runs the JUnit 3/4 style fixture tests (BasePlatformTestCase) next to the JUnit 5 tests.
    testRuntimeOnly("org.junit.vintage:junit-vintage-engine:5.11.4")
    testImplementation(libs.assertj.core)
}

configurations.named("testRuntimeClasspath") {
    resolutionStrategy {
        force(
            "org.junit.jupiter:junit-jupiter-api:5.11.4",
            "org.junit.jupiter:junit-jupiter-engine:5.11.4",
            "org.junit.jupiter:junit-jupiter-params:5.11.4",
            "org.junit.vintage:junit-vintage-engine:5.11.4",
            "org.junit.platform:junit-platform-commons:1.11.4",
            "org.junit.platform:junit-platform-engine:1.11.4",
            "org.junit.platform:junit-platform-launcher:1.11.4",
        )
    }
}

intellijPlatform {
    pluginConfiguration {
        id = "io.github.santimattius.structured-coroutines"
        name = "Structured Coroutines"
        version = project.version.toString()
        description =
            """
            <p>Enforces structured concurrency best practices for Kotlin Coroutines.</p>
            <p>Features:</p>
            <ul>
                <li>Real-time inspections for coroutine anti-patterns</li>
                <li>Quick fixes for automatic code correction</li>
                <li>Intentions for code refactoring</li>
                <li>Gutter icons for scope and dispatcher visualization</li>
            </ul>
            """.trimIndent()
        changeNotes =
            """
            <p><b>v1.2.3</b></p>
            <ul>
                <li><b>SCOPE_003 false-positive fix</b> — Recognizes <code>rememberCoroutineScope()</code> captured by local functions while preserving shadowing behavior.</li>
                <li><b>SCOPE_003 false-positive fix</b> — No longer reports <code>launch</code>/<code>async</code> calls that resolve outside <code>kotlinx.coroutines</code>, such as <code>ActivityResultLauncher.launch(input)</code>.</li>
            </ul>
            <p><b>v1.2.2</b></p>
            <ul>
                <li><b>IDE compatibility extended</b> — Now compatible with IntelliJ Platform build 263.* (raised <code>untilBuild</code> from <code>262.*</code> to <code>263.*</code>)</li>
            </ul>
            <p><b>v1.2.0</b></p>
            <ul>
                <li><b>MisplacedTryCatchInScope (EXCEPT_004, WARNING)</b> — Detects a <code>try/catch</code> inside <code>coroutineScope { }</code> around <code>await()</code>/<code>join()</code> of a child created in the same scope; the catch cannot stop the failure from propagating</li>
                <li><b>BREAKING — AsyncWithoutAwaitInspection (SCOPE_002) and UnstructuredLaunchInspection (SCOPE_003) now default to ERROR</b> (previously WARNING), matching the compiler, Detekt, and Lint defaults. Findings that previously showed as warnings now show as errors; adjust your inspection profile if you rely on the previous severity.</li>
                <li><b>SideEffectInMapOperatorInspection (FLOW_008) now defaults to INFO</b> (previously WARNING), matching Detekt's Minor severity for the same check. Previously-warning-level findings now show at the lower INFO severity.</li>
            </ul>
            <p><b>v1.1.0</b></p>
            <ul>
                <li><b>CANCEL_003 false-positive fix</b> — <code>CancellationExceptionSwallowed</code> (Detekt + IntelliJ) no longer fires when a <code>catch(t: Throwable)</code> or <code>catch(e: Exception)</code> block rethrows the caught parameter unconditionally (<code>throw t</code> / <code>throw e</code>). <code>CancellationException</code> always propagates in this pattern.</li>
                <li><b>IDE compatibility extended</b> — Now compatible with IntelliJ Platform build 262.* (raised <code>untilBuild</code> from <code>261.*</code> to <code>262.*</code>)</li>
            </ul>
            <p><b>v1.0.0</b></p>
            <ul>
                <li><b>9 new inspections (35 total)</b> — Production-ready iteration: Compose lifecycle, test dispatchers, Flow guidance, interop, and debug opt-in aligned with toolkit v1.0.0</li>
                <li><b>RememberScopeForInit (COMPOSE_002, WARNING)</b> — Detects <code>rememberCoroutineScope().launch { }</code> for one-shot init; quick fix replaces with <code>LaunchedEffect</code></li>
                <li><b>HardcodedDispatcherInClass (TEST_005, WARNING)</b> — Detects hardcoded <code>Dispatchers.IO/Default/Main</code> in classes; recommends constructor injection</li>
                <li><b>CoroutineNotCompletedInTest (TEST_006, WARNING)</b> — Detects <code>runTest</code> without <code>advanceUntilIdle()</code> when coroutines may still be pending</li>
                <li><b>FlatMapOperatorChoice (FLOW_009, INFO)</b> — Informational guidance on <code>flatMapConcat</code> vs <code>flatMapMerge</code> vs <code>flatMapLatest</code></li>
                <li><b>SharedFlowForOneshotEvents (FLOW_011, WARNING)</b> — Detects <code>MutableSharedFlow</code> for one-shot events; quick fix replaces with <code>Channel</code></li>
                <li><b>ChannelFlowVsCallbackFlow (INTEROP_003, WARNING)</b> — Detects wrong Flow builder for callback APIs</li>
                <li><b>BlockingFutureGet (INTEROP_004, WARNING)</b> — Detects <code>Future.get()</code> / <code>CompletableFuture.get()</code>; quick fix replaces with <code>await()</code></li>
                <li><b>Flow Chain Analyzer intention</b> — <code>AnalyzeFlowChainIntention</code> summarizes operator chain semantics from the caret</li>
                <li><b>COMPOSE_001 quick-fix</b> — <code>collectAsState()</code> → <code>collectAsStateWithLifecycle()</code></li>
                <li><b>Tool window &amp; Scan Project</b> — All inspections registered with <code>InspectionGuideRegistry</code> entries and BEST_PRACTICES links</li>
            </ul>
            <p><b>v0.9.0</b></p>
            <ul>
                <li><b>5 new inspections (26 total)</b> — Shared-state concurrency and Flow patterns aligned with toolkit v0.9.0 (Concurrency, KMP &amp; Backend iteration)</li>
                <li><b>SynchronizedInCoroutine (CONCUR_001, WARNING)</b> — Detects <code>synchronized { }</code> inside suspend functions or coroutine builders; quick fix replaces with <code>mutex.withLock { }</code></li>
                <li><b>StateInWithEagerlyStrategy (FLOW_006, WARNING)</b> — Detects <code>stateIn(..., SharingStarted.Eagerly, ...)</code> on <code>viewModelScope</code> / <code>lifecycleScope</code>; quick fix replaces with <code>SharingStarted.WhileSubscribed(5_000)</code></li>
                <li><b>LaunchInWithUnstructuredScope (FLOW_007, WARNING)</b> — Detects <code>Flow.launchIn(GlobalScope)</code> or <code>launchIn(CoroutineScope(...))</code>; offers structured-scope quick fixes (<code>viewModelScope</code>, <code>lifecycleScope</code>, <code>coroutineScope</code>)</li>
                <li><b>RedundantWithContext (CONCUR_004, WARNING, opt-in)</b> — Detects nested <code>withContext</code> with the same dispatcher reference; quick fix removes the inner call (disabled by default)</li>
                <li><b>SideEffectInMapOperator (FLOW_008, WARNING, opt-in)</b> — Detects side effects (logging, analytics, etc.) before the return in <code>.map { }</code>; recommends <code>onEach { }</code> (disabled by default)</li>
                <li><b>3 new quick fixes (21 total)</b> — ReplaceSynchronizedWithMutex, ReplaceEagerlyWithWhileSubscribed, RemoveRedundantWithContext</li>
                <li><b>Tool window &amp; Scan Project</b> — All new inspections registered in <code>StructuredCoroutinesInspectionProvider</code> with <code>InspectionGuideRegistry</code> entries and BEST_PRACTICES links</li>
            </ul>
            <p><b>v0.8.0</b></p>
            <ul>
                <li><b>7 new inspections (22 total)</b> — Interop, Flow, concurrency, testing, Compose, and KMP coverage aligned with toolkit v0.8.0</li>
                <li><b>SuspendCoroutineWithoutCancellation (INTEROP_001, ERROR)</b> — Detects <code>suspendCoroutine</code> in suspend functions; quick fix replaces with <code>suspendCancellableCoroutine</code> and adds <code>invokeOnCancellation { }</code></li>
                <li><b>CallbackFlowWithoutAwaitClose (INTEROP_002, ERROR)</b> — Detects <code>callbackFlow { }</code> without <code>awaitClose</code>; quick fix inserts <code>awaitClose { }</code> at the end of the lambda</li>
                <li><b>MutableFlowExposed (FLOW_010, WARNING)</b> — Detects public <code>MutableStateFlow</code> / <code>MutableSharedFlow</code>; quick fix converts to backing-property pattern with <code>asStateFlow()</code> / <code>asSharedFlow()</code></li>
                <li><b>MissingCatchInFlow (FLOW_005, WARNING)</b> — Detects Flow chains with intermediate operators but no <code>.catch { }</code> before <code>collect</code>, <code>collectLatest</code>, or <code>launchIn</code>; quick fix inserts <code>.catch { }</code> before the terminal operator</li>
                <li><b>SequentialAsyncAwait (CONCUR_003, WARNING)</b> — Detects inline <code>async { }.await()</code> with no parallelism benefit; quick fix suggests <code>withContext</code> or parallel <code>coroutineScope</code></li>
                <li><b>RunBlockingInsteadOfRunTest (TEST_004, WARNING)</b> — Detects <code>runBlocking</code> in <code>@Test</code> functions; <b>Convert to runTest</b> intention replaces with <code>runTest</code> and adds the <code>kotlinx.coroutines.test</code> import</li>
                <li><b>CollectAsStateWithoutLifecycle (COMPOSE_001, WARNING)</b> — Detects <code>collectAsState()</code> in Composables; recommends <code>collectAsStateWithLifecycle()</code> (excludes <code>@Preview</code> and non-Compose files)</li>
                <li><b>DispatchersIOInCommonMain (KMP_001, ERROR)</b> — Detects <code>Dispatchers.IO</code> in KMP <code>commonMain</code> / <code>commonTest</code> source sets</li>
                <li><b>5 new quick fixes</b> — ReplaceSuspendCoroutine, AddAwaitClose, AddCatchOperator, ReplaceWithBackingProperty, ReplaceSequentialAsyncAwaitWithContext (18 quick fixes total)</li>
                <li><b>Tool window &amp; Scan Project</b> — All new inspections are registered in <code>StructuredCoroutinesInspectionProvider</code> and picked up automatically by the tool window and <b>Scan Project for Coroutine Issues</b></li>
                <li><b>Inspection guide links</b> — <code>InspectionGuideRegistry</code> entries for each new rule with links to BEST_PRACTICES sections</li>
            </ul>
            <p><b>v0.7.0</b></p>
            <ul>
                <li><b>IDE compatibility extended</b> — Now supports IntelliJ IDEA 2026.1 (build 261.*) and Android Studio Panda 2025.3.3 (build 253.*)</li>
            </ul>
            <p><b>v0.6.1</b></p>
            <ul>
                <li><b>Local framework scope recognition (compiler + IDE + lint)</b> — Scopes created via framework helpers (e.g. <code>rememberCoroutineScope()</code>) stored in local variables are now treated as structured scopes, eliminating false positives in UnstructuredLaunch across all three layers</li>
                <li><b>@Suppress / @file:Suppress support</b> — All IntelliJ inspections now honor <code>@Suppress("RuleName")</code> on the flagged element and <code>@file:Suppress</code> at the file level via <code>CoroutineInspectionBase</code></li>
                <li><b>GlobalScopeInspection short name fix</b> — Overrides <code>getShortName()</code> to align the runtime ID with the registered inspection ID, fixing suppression not working</li>
                <li><b>Lint parenthesized-receiver fix</b> — <code>CoroutineLintUtils</code> unwraps parenthesized receivers and uses a PSI fallback to detect call- and name-based framework scopes; new helper traces local variable initializers</li>
            </ul>
            <p><b>v0.6.0</b></p>
            <ul>
                <li><b>Scan Project action</b> — New "Scan Project for Coroutine Issues" action in the Analyze menu and tool window toolbar; runs all 13 inspections across every Kotlin source file in the background with real-time progress</li>
                <li><b>False-positive guard (CoroutinesImportFilter)</b> — All 13 inspections now exit early when a file does not import kotlinx.coroutines, eliminating false positives from name collisions with non-coroutines APIs (e.g. ActivityScenario.launch)</li>
                <li><b>SuspendInFinallyInspection</b> — Replaced brittle hard-coded name blocklist with proper suspend-call detection via type resolution</li>
                <li><b>structuredCoroutinesReport Gradle task</b> — Generates HTML and plain-text reports of the active compiler-plugin configuration (rule codes, severities, exclusions) for CI auditing</li>
                <li><b>CI integration guide</b> — New public guide (docs/CI_INTEGRATION.md) with full GitHub Actions workflow, SARIF upload, artifact archiving, and PR comment automation</li>
            </ul>
            <p><b>v0.5.0</b></p>
            <ul>
                <li><b>WithTimeoutScopeCancellation (CANCEL_006)</b> — New inspection: withTimeout without handling TimeoutCancellationException may cancel the parent scope; quick fix to replace with withTimeoutOrNull</li>
                <li><b>Tool window — "What to do"</b> — Each finding now shows a 1–2 line action summary and a "See guide" link to the relevant section in BEST_PRACTICES_COROUTINES.md</li>
                <li><b>async description (SCOPE_002)</b> — Inspection description extended with §5.3 EXCEPT_003 context: exceptions in async are stored in the Deferred and not sent to CoroutineExceptionHandler</li>
                <li><b>Decision Guide</b> — New public guide (docs/DECISION_GUIDE.md) with decision tables and trees: launch vs async, which scope, viewModelScope vs lifecycleScope, runTest vs runBlocking, dispatchers, withTimeout, loops, cold vs hot Flow</li>
            </ul>
            <p><b>v0.4.1</b></p>
            <ul>
                <li>IDE compatibility: extended support for build 253.* (e.g. Android Studio / IntelliJ AI-253.x)</li>
            </ul>
            <p><b>v0.4.0</b></p>
            <ul>
                <li><b>LoopWithoutYield (CANCEL_001)</b> — New inspection for loops in suspend functions without cooperation points; quick fixes to insert ensureActive(), currentCoroutineContext().ensureActive(), yield(), or delay(0)</li>
                <li><b>ScopeReuseAfterCancel (CANCEL_005)</b> — Reinforced inspection and messages; error text now guides to the quick fix (replace cancel() with cancelChildren())</li>
                <li><b>LifecycleAwareFlowCollection (ARCH_002)</b> — New inspection: Flow collection in lifecycleScope.launch without repeatOnLifecycle/flowWithLifecycle</li>
                <li><b>Convert to runTest</b> — New intention: replace runBlocking { } with runTest when the body contains delay() (TEST_001, virtual time for tests)</li>
                <li><b>CancellationException subclass</b> — New quick fix: change superclass from CancellationException to Exception for domain errors (4.2)</li>
            </ul>
            <p><b>v0.3.0</b></p>
            <ul>
                <li>12 inspections: GlobalScope, runBlocking in suspend, async/await, Job in builder, suspend in finally, CancellationException, Dispatchers.Unconfined, ScopeReuseAfterCancel, UnstructuredLaunch, MainDispatcherMisuse</li>
                <li>9 quick fixes: Replace cancel with cancelChildren, Wrap with NonCancellable, Replace GlobalScope, Add await, and more</li>
                <li>5 intentions: Migrate to lifecycleScope/viewModelScope, Convert launch to async, Wrap with coroutineScope, Extract suspend function</li>
                <li>Tool window and gutter icons for scope and dispatcher</li>
            </ul>
            <p><b>v0.2.0</b></p>
            <ul>
                <li>IDE compatibility: IntelliJ IDEA 2024.3–2025.x (builds 243–252)</li>
                <li>13 inspections for coroutine best practices</li>
                <li>9 quick fixes for automatic corrections</li>
                <li>5 intentions for refactoring</li>
                <li>2 gutter icon providers</li>
                <li>Structured Coroutines tool window</li>
                <li>Full K2 compiler mode support</li>
            </ul>
            """.trimIndent()
        ideaVersion {
            sinceBuild = "243"
            untilBuild = "263.*"
        }
        vendor {
            name = "Santiago Mattiauda"
            url = "https://github.com/santimattius/structured-coroutines"
            email = "santimattius@gmail.com"
        }
    }

    pluginVerification {
        ides {
            recommended()
        }
    }

    publishing {
        token.set(
            providers
                .gradleProperty("marketplaceToken")
                .orElse(providers.environmentVariable("JB_MARKETPLACE_TOKEN")),
        )
        channels.set(listOf("default"))
    }
}

kotlin {
    jvmToolchain(21)
}

tasks.test {
    useJUnitPlatform()
    val toolchains = project.extensions.getByType(JavaToolchainService::class.java)
    javaLauncher.set(
        toolchains.launcherFor {
            languageVersion.set(JavaLanguageVersion.of(21))
        },
    )
}

// ──────────────────────────────────────────────
// Release pipeline: patch → build → verify → sign
// Usage:
//   ./gradlew :intellij-plugin:releasePipeline
//   ./gradlew :intellij-plugin:releasePipeline -PskipVerify=true  (skip verifyPlugin)
// ──────────────────────────────────────────────
val skipVerify = providers.gradleProperty("skipVerify").map { it.toBoolean() }.getOrElse(false)

tasks.register("releasePipeline") {
    group = "intellij"
    description = "Runs the full plugin release pipeline: patchPluginXml → buildPlugin → verifyPlugin → signPlugin"
    if (skipVerify) {
        dependsOn("patchPluginXml", "buildPlugin", "signPlugin")
    } else {
        dependsOn("patchPluginXml", "buildPlugin", "verifyPlugin", "signPlugin")
    }
    doLast {
        println("releasePipeline completed — plugin is patched, built, verified and signed.")
    }
}

// Enforce explicit execution order (IntelliJ Platform plugin already wires most deps,
// but signPlugin and verifyPlugin are independent siblings of buildPlugin).
tasks.named("buildPlugin") { mustRunAfter("patchPluginXml") }
tasks.named("verifyPlugin") { mustRunAfter("buildPlugin") }
tasks.named("signPlugin") { mustRunAfter("verifyPlugin") }
