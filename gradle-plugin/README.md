# Gradle Plugin for Structured Coroutines

Gradle plugin that integrates the Structured Coroutines Kotlin Compiler Plugin for enforcing
structured concurrency best practices.

## Table of Contents

- [Installation](#installation)
- [Configuration](#configuration)
- [Profiles (strict / gradual / relaxed)](#profiles-strict--gradual--relaxed)
- [Excluding source sets and projects](#excluding-source-sets-and-projects)
- [Rules Overview](#rules-overview)
- [Usage Examples](#usage-examples)
- [Kotlin Multiplatform Support](#kotlin-multiplatform-support)
- [Configuration Strategies](#configuration-strategies)
- [Testing i18n (Compiler Messages)](#testing-i18n-compiler-messages)
- [Testing from Another Project](#testing-from-another-project)
- [Troubleshooting](#troubleshooting)
- [Quick Start Templates](#quick-start-templates)

---

## Installation

### 1. Publish to Maven Local (Development)

From the plugin project directory:

```bash
./gradlew publishToMavenLocal
```

This publishes artifacts to `~/.m2/repository/`:

| Artifact                                                              | Purpose                                          |
|-----------------------------------------------------------------------|--------------------------------------------------|
| `io.github.santimattius:structured-coroutines-annotations:1.1.1`      | Annotations (`@StructuredScope`) - Multiplatform |
| `io.github.santimattius:structured-coroutines-compiler:1.1.1`         | Kotlin Compiler Plugin                           |
| `io.github.santimattius.structured-coroutines:...gradle.plugin:1.1.1` | Gradle Plugin                                    |

### 2. Configure Repositories

**settings.gradle.kts:**

```kotlin
pluginManagement {
    repositories {
        mavenLocal()  // Add first for local development
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenLocal()  // Add first for local development
        mavenCentral()
        google()
    }
}
```

### 3. Apply the Plugin

**build.gradle.kts:**

```kotlin
plugins {
    kotlin("jvm") version "2.3.0"  // Requires Kotlin 2.0+
    id("io.github.santimattius.structured-coroutines") version "1.1.1"
}

dependencies {
    // Annotations for @StructuredScope
    implementation("io.github.santimattius:structured-coroutines-annotations:1.1.1")

    // Coroutines dependency
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
}
```

---

## Configuration

### Extension DSL

Configure rule severity using the `structuredCoroutines` extension:

```kotlin
structuredCoroutines {
    // Error rules (block compilation by default)
    globalScopeUsage.set("error")              // Default: "error"
    inlineCoroutineScope.set("error")          // Default: "error"
    unstructuredLaunch.set("error")            // Default: "error"
    runBlockingInSuspend.set("error")          // Default: "error"
    jobInBuilderContext.set("error")           // Default: "error"
    cancellationExceptionSubclass.set("error") // Default: "error"
    unusedDeferred.set("error")                // Default: "error"

    // Warning rules (allow compilation by default)
    dispatchersUnconfined.set("warning")               // Default: "warning"
    suspendInFinally.set("warning")                    // Default: "warning"
    cancellationExceptionSwallowed.set("warning")      // Default: "warning"
    redundantLaunchInCoroutineScope.set("warning")     // Default: "warning"
    loopWithoutYield.set("warning")                    // Default: "warning"

    // Interop rules — v0.8.0 (enforcement active in Phase 2; configurable now)
    suspendCoroutineWithoutCancellation.set("error")   // Default: "error"
    callbackFlowWithoutAwaitClose.set("error")         // Default: "error"

    // Exception handling — EXCEPT_004
    misplacedTryCatchInScope.set("warning")            // Default: "warning"
}
```

### Severity Levels

| Level        | Behavior                                                            |
|--------------|----------------------------------------------------------------------|
| `"error"`    | Reports as compilation error (blocks build)                        |
| `"warning"`  | Reports as warning (allows build to succeed)                       |
| `"disabled"` | Recorded and shown distinctly in `structuredCoroutinesReport`; as of 1.2.0, `"disabled"` really suppresses the diagnostic at compile time — the check no longer reports at all ([issue #68](https://github.com/santimattius/structured-coroutines/issues/68)). Only the exact string `"disabled"` is recognized (case-insensitive); `"off"` is not accepted. |

```kotlin
structuredCoroutines {
    loopWithoutYield.set("disabled")   // suppressed at compile time — no report, no build failure
}
```

### Severity enforcement grace period

Since 1.2.0, changing a check's severity really takes effect at compile time — but *tightening* a check is deferred during the grace period, including in 2.0.0:

- **Relaxing** a check (`error` → `warning`, or anything → `disabled`) applies **immediately**, since it can only make a previously-failing build pass.
- **Tightening** a check (`warning` → `error`) is **deferred**: the check keeps reporting at its documented default severity, and the build logs a one-time advisory naming the rule, the configured value, the currently-effective severity, and the release (**2.1.0**) where enforcement starts.

```kotlin
structuredCoroutines {
    dispatchersUnconfined.set("error")   // default is "warning" — deferred until 2.1.0; logs an advisory
}
```

### Opting into strict enforcement now (`severityEnforcement`)

Set `severityEnforcement = "strict"` in the `structuredCoroutines { }` block to opt into immediate enforcement of tightened checks now, ahead of 2.1.0:

```kotlin
structuredCoroutines {
    severityEnforcement = "strict"
    dispatchersUnconfined.set("error")   // enforced immediately instead of waiting for 2.1.0
}
```

### Profiles (strict / gradual / relaxed)

You can apply a preset instead of configuring each rule:

```kotlin
structuredCoroutines {
    useStrictProfile()           // Default: 7 error, 5 warning (greenfield)
    // useGradualProfile()       // All rules warning (migration)
    // useRelaxedProfile()       // Same as gradual
    // useAndroidComposeProfile()// Strict + INTEROP rules as errors (Android / Compose)
    // useKmpCommonProfile()     // Same as AndroidCompose (KMP common code)
}
```

| Profile              | When to use | Effect |
|----------------------|-------------|--------|
| **Strict**           | Greenfield projects; fail the build on any violation | 9 rules → error, 6 rules → warning |
| **Gradual**          | Migrating legacy code; build must not fail while you fix issues | All 15 rules → **warning** |
| **Relaxed**          | Same as Gradual | All 15 rules → **warning** |
| **AndroidCompose**   | Android / Jetpack Compose projects; adds INTEROP rules as errors | Strict + INTEROP_001/002 → error |
| **KmpCommon**        | KMP common-code modules | Same as AndroidCompose |

**Severity per rule by profile:**

| Rule                                    | Strict  | Gradual / Relaxed | AndroidCompose / KmpCommon |
|-----------------------------------------|---------|-------------------|----------------------------|
| `globalScopeUsage`                      | error   | warning           | error                      |
| `inlineCoroutineScope`                  | error   | warning           | error                      |
| `unstructuredLaunch`                    | error   | warning           | error                      |
| `runBlockingInSuspend`                  | error   | warning           | error                      |
| `jobInBuilderContext`                   | error   | warning           | error                      |
| `cancellationExceptionSubclass`         | error   | warning           | error                      |
| `unusedDeferred`                        | error   | warning           | error                      |
| `dispatchersUnconfined`                 | warning | warning           | warning                    |
| `suspendInFinally`                      | warning | warning           | warning                    |
| `cancellationExceptionSwallowed`        | warning | warning           | warning                    |
| `redundantLaunchInCoroutineScope`       | warning | warning           | warning                    |
| `loopWithoutYield`                      | warning | warning           | warning                    |
| `suspendCoroutineWithoutCancellation` ¹ | error   | warning           | error                      |
| `callbackFlowWithoutAwaitClose` ¹       | error   | warning           | error                      |
| `misplacedTryCatchInScope`              | warning | warning           | warning                    |

¹ Configuration available now; rule enforcement lands in v0.8.0 Phase 2.

### Excluding source sets and projects

During migration you can disable the compiler plugin for specific source sets or entire projects so legacy code does not fail the build.

**Exclude by source set (compilation name):**

```kotlin
structuredCoroutines {
    useGradualProfile()
    excludeSourceSets("legacyMain", "test")  // "main", "test", "jvmMain", etc.
}
```

**Exclude by project path:**

```kotlin
structuredCoroutines {
    excludeProjects(":legacy-module", ":app:oldFeature")
}
```

- **Source set names** match Kotlin compilation names (e.g. `main`, `test`, `jvmMain`, `commonMain`). Excluded compilations do not run the plugin.
- **Project paths** use Gradle path format (e.g. `:subproject`, `:app:lib`). All compilations of that project are excluded.
- When the plugin is applied to the root only, exclusion lists are read from the root extension. When applied per project, each project’s extension is used.

For a full migration path (relaxed → gradual → strict) and suppression best practices, see the [Gradual adoption guide](../docs/GRADUAL_ADOPTION.md).

### Single entry point for rules

This plugin is the **recommended single entry point** for structured-coroutines: it applies the Kotlin compiler plugin and fits into the same project as **Detekt** and **Android Lint**. For consistent behavior across tools, keep severity choices aligned (e.g. use the same error/warning level for a given rule in the plugin and in `detekt.yml` / Lint config). Rule codes are listed in [docs/rule-codes.yml](../docs/rule-codes.yml) and per-tool suppression IDs in [docs/SUPPRESSING_RULES.md](../docs/SUPPRESSING_RULES.md).

---

## Rules Overview

### Summary Table

| Rule                                    | Default Severity | Description                                              |
|-----------------------------------------|------------------|----------------------------------------------------------|
| `globalScopeUsage`                      | Error            | Detects `GlobalScope.launch/async`                       |
| `inlineCoroutineScope`                  | Error            | Detects `CoroutineScope(...).launch/async`               |
| `unstructuredLaunch`                    | Error            | Detects launch on non-annotated scopes                   |
| `runBlockingInSuspend`                  | Error            | Detects `runBlocking` in suspend functions               |
| `jobInBuilderContext`                   | Error            | Detects `Job()`/`SupervisorJob()` in builders            |
| `cancellationExceptionSubclass`         | Error            | Detects classes extending `CancellationException`        |
| `unusedDeferred`                        | Error            | Detects `async` without `await()`                        |
| `dispatchersUnconfined`                 | Warning          | Detects `Dispatchers.Unconfined` usage                   |
| `suspendInFinally`                      | Warning          | Detects suspend in `finally` without `NonCancellable`    |
| `cancellationExceptionSwallowed`        | Warning          | Detects `catch(Exception)` swallowing cancellation       |
| `redundantLaunchInCoroutineScope`       | Warning          | Detects redundant `launch` inside `coroutineScope`       |
| `loopWithoutYield`                      | Warning          | Detects loops in suspend functions with no yield point   |
| `suspendCoroutineWithoutCancellation` ¹ | Error            | Detects `suspendCoroutine` without cancellation support  |
| `callbackFlowWithoutAwaitClose` ¹       | Error            | Detects `callbackFlow` without `awaitClose`              |
| `misplacedTryCatchInScope`              | Warning          | Detects `try/catch` around `await`/`join` of a child inside `coroutineScope` |

¹ Configuration available now; rule enforcement lands in v0.8.0 Phase 2.

### Rules Count

| Severity                          | Count  |
|-----------------------------------|--------|
| Error (default, active)           | 7      |
| Warning (default, active)         | 6      |
| Error (default, v0.8.0 Phase 2) ¹ | 2      |
| **Total configurable**            | **15** |

---

## Usage Examples

### Using a profile

**New project (strict):** one line applies the default strict behavior.

```kotlin
plugins {
    kotlin("jvm") version "2.3.0"
    id("io.github.santimattius.structured-coroutines") version "1.1.1"
}

structuredCoroutines {
    useStrictProfile()
}
```

**Legacy project (gradual):** all rules as warnings so the build does not fail while you fix issues.

```kotlin
structuredCoroutines {
    useGradualProfile()
}
```

**Android / Compose project:** strict defaults plus INTEROP rules (suspendCoroutine, callbackFlow)
as errors — the right choice for Compose-heavy codebases.

```kotlin
structuredCoroutines {
    useAndroidComposeProfile()
}
```

**Kotlin Multiplatform (common code):** same as AndroidCompose; Compose-specific Lint checks are
a no-op on non-Android targets so this profile is safe everywhere.

```kotlin
structuredCoroutines {
    useKmpCommonProfile()
}
```

**Ktor/JVM backend (v0.9.0):** strict compiler defaults; pair with the bundled Detekt preset
`ktor-backend-detekt.yml` from the plugin JAR resources.

```kotlin
structuredCoroutines {
    useKtorBackendProfile()
}
```

**Spring / JVM backend (v1.0.0):** same compiler strictness as Ktor; apply `spring-backend-detekt.yml` from plugin resources.

```kotlin
structuredCoroutines {
    useSpringBackendProfile()
}
```

**Note:** `@Transactional suspend fun` with JDBC blocks a thread. For non-blocking stacks use **R2DBC** (or keep blocking work inside `withContext(Dispatchers.IO)`).

**Gradual Detekt adoption (v0.9.0 MVP):** baseline file + `generateCoroutinesBaseline` task.

```kotlin
structuredCoroutines {
    baselineFile.set(rootProject.file("coroutines-baseline.xml"))
    baselineEnabled.set(true)
    baselineMode.set(BaselineMode.REPORT_NEW_ONLY.name)
    baselineAutoUpdate.set(false)
}
```

Run `./gradlew generateCoroutinesBaseline` to refresh the baseline template (reads `build/reports/detekt/detekt.xml`
when the Detekt plugin is applied). With `baselineEnabled.set(true)`, Detekt tasks finalize with
`applyCoroutinesBaseline`, which writes `baseline-apply-summary.txt` under the report output dir
(REPORT_NEW_ONLY → `info` for fingerprints in `coroutines-baseline.xml`).

### Using @StructuredScope

```kotlin
import io.github.santimattius.structured.annotations.StructuredScope
import kotlinx.coroutines.*

// ✅ GOOD: Parameter annotated with @StructuredScope
fun loadData(@StructuredScope scope: CoroutineScope) {
    scope.launch {
        fetchData()
    }
}

// ✅ GOOD: Property annotated with @StructuredScope
class DataRepository(
    @StructuredScope private val scope: CoroutineScope
) {
    fun refresh() {
        scope.launch {
            loadFromNetwork()
        }
    }
}

// ✅ GOOD: Using structured concurrency patterns
suspend fun processAll() = coroutineScope {
    launch { task1() }
    launch { task2() }
}
```

### What Gets Flagged as Errors

```kotlin
// ❌ ERROR: GlobalScope usage
GlobalScope.launch { }

// ❌ ERROR: Inline CoroutineScope creation
CoroutineScope(Dispatchers.IO).launch { }

// ❌ ERROR: Unstructured launch (scope not annotated)
fun bad(scope: CoroutineScope) {
    scope.launch { }  // scope is not @StructuredScope
}

// ❌ ERROR: runBlocking in suspend function
suspend fun bad() {
    runBlocking { }
}

// ❌ ERROR: Job/SupervisorJob in builder
launch(Job()) { }
launch(SupervisorJob()) { }

// ❌ ERROR: Extending CancellationException
class MyError : CancellationException()

// ❌ ERROR: async without await
val deferred = scope.async { compute() }
// deferred never used
```

### What Gets Flagged as Warnings

```kotlin
// ⚠️ WARNING: Dispatchers.Unconfined
launch(Dispatchers.Unconfined) { }

// ⚠️ WARNING: Suspend in finally without NonCancellable
try {
} finally {
    suspendFunction()  // Should be wrapped in withContext(NonCancellable)
}

// ⚠️ WARNING: catch(Exception) may swallow CancellationException
suspend fun process() {
    try {
        work()
    } catch (e: Exception) {
        log(e)
    }  // Should handle CancellationException
}

// ⚠️ WARNING: Redundant launch
suspend fun bad() = coroutineScope {
    launch { work() }  // Unnecessary wrapper
}
```

---

## Kotlin Multiplatform Support

The plugin fully supports Kotlin Multiplatform projects.

### Supported Targets

| Platform | Artifacts                                               |
|----------|---------------------------------------------------------|
| JVM      | `annotations-jvm`                                       |
| JS       | `annotations-js`                                        |
| iOS      | `annotations-iosarm64`, `annotations-iossimulatorarm64` |
| macOS    | `annotations-macosx64`, `annotations-macosarm64`        |
| watchOS  | `annotations-watchosarm64`, etc.                        |
| tvOS     | `annotations-tvosarm64`, etc.                           |
| Linux    | `annotations-linuxx64`, `annotations-linuxarm64`        |
| Windows  | `annotations-mingwx64`                                  |
| WASM     | `annotations-wasmjs`, `annotations-wasmwasi`            |

### KMP Configuration

**build.gradle.kts:**

```kotlin
plugins {
    kotlin("multiplatform") version "2.3.0"
    id("io.github.santimattius.structured-coroutines") version "1.1.1"
}

kotlin {
    jvm()
    iosArm64()
    iosSimulatorArm64()
    js(IR) {
        browser()
        nodejs()
    }

    sourceSets {
        commonMain {
            dependencies {
                // Multiplatform annotations
                implementation("io.github.santimattius:structured-coroutines-annotations:1.1.1")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
            }
        }
    }
}

structuredCoroutines {
    globalScopeUsage.set("error")
    unstructuredLaunch.set("error")
}
```

### KMP Usage Example

```kotlin
// commonMain/kotlin/MyRepository.kt
import io.github.santimattius.structured.annotations.StructuredScope
import kotlinx.coroutines.*

class DataRepository(
    @StructuredScope private val scope: CoroutineScope
) {
    fun refresh() {
        // ✅ Works on all platforms: JVM, iOS, JS, etc.
        scope.launch {
            fetchData()
        }
    }

    private suspend fun fetchData() {
        // Platform-agnostic suspend function
    }
}
```

---

## Configuration Strategies

### Gradual Migration

For existing projects, start with warnings and gradually move to errors:

```kotlin
structuredCoroutines {
    // Start with warnings to identify issues
    globalScopeUsage.set("warning")
    unstructuredLaunch.set("warning")
    inlineCoroutineScope.set("warning")

    // Keep critical rules as errors
    runBlockingInSuspend.set("error")
    jobInBuilderContext.set("error")
}
```

### Strict Enforcement

For new projects, enforce all rules strictly:

```kotlin
structuredCoroutines {
    // All rules as errors
    globalScopeUsage.set("error")
    unstructuredLaunch.set("error")
    inlineCoroutineScope.set("error")
    runBlockingInSuspend.set("error")
    jobInBuilderContext.set("error")
    cancellationExceptionSubclass.set("error")
    unusedDeferred.set("error")

    // Even warnings become errors
    dispatchersUnconfined.set("error")
    suspendInFinally.set("error")
    cancellationExceptionSwallowed.set("error")
    redundantLaunchInCoroutineScope.set("error")
}
```

### Relaxed Mode

For projects wanting guidance without strict enforcement:

```kotlin
structuredCoroutines {
    // All rules as warnings
    globalScopeUsage.set("warning")
    unstructuredLaunch.set("warning")
    inlineCoroutineScope.set("warning")
    runBlockingInSuspend.set("warning")
    jobInBuilderContext.set("warning")
    cancellationExceptionSubclass.set("warning")
    unusedDeferred.set("warning")
    dispatchersUnconfined.set("warning")
    suspendInFinally.set("warning")
    cancellationExceptionSwallowed.set("warning")
    redundantLaunchInCoroutineScope.set("warning")
}
```

---

## Testing i18n (Compiler Messages)

The Gradle plugin does not show its own messages; the texts you see when a rule is violated (e.g. `[SCOPE_001] GlobalScope usage...`) come from the **compiler plugin**. **The default language is English** so builds are consistent regardless of system locale.

### See messages in Spanish

Set the compiler locale system property so diagnostics use `CompilerBundle_es.properties`:

**Option A – one-off (Unix/macOS):**

```bash
JAVA_TOOL_OPTIONS="-Dstructured.coroutines.compiler.locale=es" ./gradlew compileKotlin
```

**Option B – Gradle JVM args (project-wide):**

In `gradle.properties`:

```properties
org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8 -Dstructured.coroutines.compiler.locale=es
```

**Trigger a diagnostic:** Use code that triggers a rule, e.g. `GlobalScope.launch { }`. The error message should appear in Spanish (e.g. *"El uso de GlobalScope no está permitido..."*).

**Back to English:** Omit the property or remove `-Dstructured.coroutines.compiler.locale=es`. **Use system locale:** `-Dstructured.coroutines.compiler.locale=default`.

---

## Testing from Another Project

To try the plugin from a **different project** (e.g. another repo or a folder outside this one):

### 1. Publish to Maven Local (from this repo)

In the **structured-coroutines** repo root:

```bash
./gradlew :annotations:publishToMavenLocal :compiler:publishToMavenLocal :gradle-plugin:publishToMavenLocal
```

Use `PROJECT_VERSION` from the root `gradle.properties` for the Gradle plugin (2.0.0 in this checkout). Use the independent `ANNOTATIONS_VERSION` for the annotations dependency. The published 1.2.2 Gradle plugin cannot be substituted for this checkout’s 2.0.0 build on Kotlin 2.4.21.

### 2. Create a minimal project

In another directory (e.g. `~/my-app` or another repo), create:

**settings.gradle.kts:**

```kotlin
rootProject.name = "my-app"

pluginManagement {
    repositories {
        mavenLocal()   // Must be first so it picks up your published plugin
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
```

**build.gradle.kts:**

```kotlin
plugins {
    kotlin("jvm") version "2.4.21"
    id("io.github.santimattius.structured-coroutines") version "2.0.0"  // PROJECT_VERSION, built locally
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation("io.github.santimattius:structured-coroutines-annotations:1.2.2") // ANNOTATIONS_VERSION
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
}
```

**src/main/kotlin/Main.kt** (code that triggers an error on purpose):

```kotlin
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

fun main() {
    GlobalScope.launch { println("Hello") }  // Will fail with [SCOPE_001]
}
```

### 3. Run the build

From the **other project** directory:

```bash
./gradlew compileKotlin
```

The build should **fail** with a message like `[SCOPE_001] GlobalScope usage is not allowed...` and a link to the docs. That confirms the plugin and compiler are applied.

### 4. Optional: Spanish messages

In the **other project**, create or edit `gradle.properties`:

```properties
org.gradle.jvmargs=-Xmx1024m -Dstructured.coroutines.compiler.locale=es
```

Run `./gradlew compileKotlin` again; the error should appear in Spanish (e.g. *El uso de GlobalScope no está permitido...*).

### 5. Successful build (no errors)

Remove or change the offending code (e.g. use `coroutineScope { launch { ... } }` or inject a `CoroutineScope` with `@StructuredScope`) so that the project compiles successfully.

---

**Automated validation:** The compiler module’s functional tests (which use the Gradle plugin) include i18n checks: they verify that a failing build shows the rule code `[SCOPE_001]` and the localized message (English or Spanish), and that `JAVA_TOOL_OPTIONS=-Dstructured.coroutines.compiler.locale=es` yields the Spanish message. Run `./gradlew :compiler:test` (after `publishToMavenLocal` for the plugin/compiler/annotations).

---

## Troubleshooting

### Plugin Not Found

| Issue                     | Solution                                                                                                     |
|---------------------------|--------------------------------------------------------------------------------------------------------------|
| Plugin not found          | Run `publishToMavenLocal` in the plugin project                                                              |
| Repository not configured | Add `mavenLocal()` to both `pluginManagement.repositories` and `dependencyResolutionManagement.repositories` |
| Wrong Kotlin version      | Requires Kotlin 2.0+ (K2 compiler)                                                                           |

### Configuration Not Working

| Issue                | Solution                                                                 |
|----------------------|--------------------------------------------------------------------------|
| Severity not applied | Use `set("error")` or `set("warning")` syntax                            |
| Stale configuration  | Run `./gradlew clean build`                                              |
| Wrong file           | Ensure `structuredCoroutines` block is in the correct `build.gradle.kts` |

### Annotations Not Found

```kotlin
// For JVM projects
implementation("io.github.santimattius:structured-coroutines-annotations:1.1.1")

// For KMP projects (in commonMain)
implementation("io.github.santimattius:structured-coroutines-annotations:1.1.1")
```

### Verify Maven Local

```bash
ls ~/.m2/repository/io/github/santimattius/
```

Expected directories:

- `annotations/`
- `structured-coroutines-compiler/`
- `structured-coroutines/` (plugin marker)

---

## Quick Start Templates

### JVM Project

**settings.gradle.kts:**

```kotlin
rootProject.name = "my-coroutines-project"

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
```

**build.gradle.kts:**

```kotlin
plugins {
    kotlin("jvm") version "2.3.0"
    id("io.github.santimattius.structured-coroutines") version "1.1.1"
}

dependencies {
    implementation("io.github.santimattius:structured-coroutines-annotations:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
}

kotlin {
    jvmToolchain(17)
}
```

**src/main/kotlin/Main.kt:**

```kotlin
import io.github.santimattius.structured.annotations.StructuredScope
import kotlinx.coroutines.*

fun main() = runBlocking {
    val processor = DataProcessor(this)
    processor.process()
}

class DataProcessor(@StructuredScope private val scope: CoroutineScope) {
    fun process() {
        scope.launch {
            println("Processing...")
            delay(100)
            println("Done!")
        }
    }
}
```

### KMP Project

**settings.gradle.kts:**

```kotlin
rootProject.name = "my-kmp-project"

pluginManagement {
    repositories {
        mavenLocal()
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenLocal()
        mavenCentral()
        google()
    }
}
```

**build.gradle.kts:**

```kotlin
plugins {
    kotlin("multiplatform") version "2.3.0"
    id("io.github.santimattius.structured-coroutines") version "1.1.1"
}

kotlin {
    jvm()
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain {
            dependencies {
                implementation("io.github.santimattius:structured-coroutines-annotations:1.1.1")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
            }
        }
    }
}

structuredCoroutines {
    globalScopeUsage.set("error")
    unstructuredLaunch.set("error")
}
```

---

## Build Output Examples

### Error Output

```
e: MyFile.kt:10:5: GlobalScope usage is not allowed. GlobalScope bypasses
   structured concurrency and can lead to resource leaks. Use a CoroutineScope
   annotated with @StructuredScope instead.
```

### Warning Output

```
w: MyFile.kt:15:9: Dispatchers.Unconfined usage detected. Dispatchers.Unconfined
   runs coroutines on the calling thread, which can lead to unpredictable behavior.
   Consider using Dispatchers.Default or Dispatchers.IO instead.
```

---

## Sample: Compilation examples per rule

The **sample** project in this repository includes a `compilation` package with one Kotlin file per compiler rule (7 errors, 4 warnings). Use it to verify the plugin in your environment or to see exactly what code triggers each rule. See [sample/compilation/README.md](../sample/src/main/kotlin/io/github/santimattius/structured/sample/compilation/README.md) for the package layout and build commands. With the plugin enabled, the sample fails compilation by design due to the error examples.

---

## License

```
Copyright 2026 Santiago Mattiauda

Licensed under the Apache License, Version 2.0
```
