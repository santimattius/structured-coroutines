# Detekt Rules for Structured Coroutines

Custom Detekt rules for enforcing structured concurrency best practices in Kotlin Coroutines.

## Table of Contents

- [Installation](#installation)
- [Configuration](#configuration)
- [Rules Overview](#rules-overview)
- [Compiler Plugin Rules](#compiler-plugin-rules)
- [Detekt-Only Rules](#detekt-only-rules)
- [Running Detekt](#running-detekt)
- [Kotlin Multiplatform Configuration](#kotlin-multiplatform-configuration)
- [CI Integration](#ci-integration)
- [Suppressing Rules](#suppressing-rules)

---

## Installation

### 1. Add Detekt to Your Project

```kotlin
// build.gradle.kts
plugins {
    id("io.gitlab.arturbosch.detekt") version "1.23.7"
}
```

### 2. Add Custom Rules Dependency

```kotlin
dependencies {
    // Use the version published on Maven Central, or the same version as in this repo (see gradle.properties PROJECT_VERSION)
    detektPlugins("io.github.santimattius:structured-coroutines-detekt-rules:1.1.1")
}
```

**Important:** Use `detektPlugins(...)`, not `implementation(...)`. Detekt only loads custom rules from the `detektPlugins` configuration.

### 3. Local Development Setup

```kotlin
// settings.gradle.kts
pluginManagement {
    repositories {
        mavenLocal()  // For local version
        gradlePluginPortal()
        mavenCentral()
    }
}
```

---

## Configuration

Create or update your `detekt.yml` configuration file:

```yaml
structured-coroutines:

  # ============================================
  # Compiler Plugin Rules
  # ============================================

  GlobalScopeUsage:
    active: true
    severity: error

  InlineCoroutineScope:
    active: true
    severity: error

  RunBlockingInSuspend:
    active: true
    severity: warning

  DispatchersUnconfined:
    active: true
    severity: warning

  CancellationExceptionSubclass:
    active: true
    severity: error

  CancellationExceptionSwallowed:
    active: true
    severity: warning

  JobInBuilderContext:
    active: true
    severity: warning

  RedundantLaunchInCoroutineScope:
    active: true
    severity: warning

  SuspendInFinally:
    active: true
    severity: warning

  UnusedDeferred:
    active: true
    severity: warning

  # ============================================
  # Detekt-Only Rules (Static Analysis)
  # ============================================

  BlockingCallInCoroutine:
    active: true
    excludes: ['commonMain', 'iosMain', 'jsMain']

  RunBlockingWithDelayInTest:
    active: true

  ExternalScopeLaunch:
    active: true

  LoopWithoutYield:
    active: true

  ScopeReuseAfterCancel:
    active: true

  ChannelNotClosed:
    active: true

  ConsumeEachMultipleConsumers:
    active: true

  FlowBlockingCall:
    active: true

  # EXCEPT_004 (heuristic, name based)
  MisplacedTryCatchInScope:
    active: true
    severity: warning
```

---

## Rules Overview

> **v1.0.0:** **41 Detekt rules** covering **51 documented patterns** (not every pattern has a Detekt rule).  
> Canonical manifest: [`docs/rule-codes.yml`](../docs/rule-codes.yml) · suppressions: [`docs/SUPPRESSING_RULES.md`](../docs/SUPPRESSING_RULES.md).

### Summary Table

| Rule | Category | Severity | Description |
|------|----------|----------|-------------|
| `GlobalScopeUsage` | Compiler Plugin | Error | Detects `GlobalScope.launch/async` |
| `InlineCoroutineScope` | Compiler Plugin | Error | Detects `CoroutineScope(...).launch/async` |
| `RunBlockingInSuspend` | Compiler Plugin | Warning | Detects `runBlocking` in suspend functions |
| `DispatchersUnconfined` | Compiler Plugin | Warning | Detects `Dispatchers.Unconfined` usage |
| `CancellationExceptionSubclass` | Compiler Plugin | Error | Detects classes extending `CancellationException` |
| `CancellationExceptionSwallowed` | Compiler Plugin | Warning | Detects `catch(Exception)` that may swallow `CancellationException` |
| `JobInBuilderContext` | Compiler Plugin | Warning | Detects `Job()`/`SupervisorJob()` passed to launch/async/withContext |
| `RedundantLaunchInCoroutineScope` | Compiler Plugin | Warning | Detects single `launch` inside `coroutineScope`/`supervisorScope` |
| `SuspendInFinally` | Compiler Plugin | Warning | Detects suspend calls in `finally` without `withContext(NonCancellable)` |
| `UnusedDeferred` | Compiler Plugin | Warning | Detects `async` result never awaited |
| `BlockingCallInCoroutine` | Detekt-Only | Warning | Detects blocking calls inside coroutines |
| `RunBlockingWithDelayInTest` | Detekt-Only | Warning | Detects `runBlocking` + `delay` in tests |
| `ExternalScopeLaunch` | Detekt-Only | Warning | Detects launch on external scopes from suspend functions |
| `LoopWithoutYield` | Detekt-Only | Warning | Detects loops without cooperation points |
| `ScopeReuseAfterCancel` | Detekt-Only | Warning | Detects scope.cancel() then scope.launch/async |
| `ChannelNotClosed` | Detekt-Only | Warning | Detects manual Channel() without close() in same function |
| `ConsumeEachMultipleConsumers` | Detekt-Only | Warning | Detects same channel used with consumeEach from multiple coroutines |
| `FlowBlockingCall` | Detekt-Only | Warning | Detects blocking calls inside `flow { }` builder |
| `MisplacedTryCatchInScope` | Compiler Plugin | Warning | Detects `try/catch` inside `coroutineScope` around `await()`/`join()` of a child created in the same scope |

### Best Practices Reference

| Rule | Best Practice |
|------|---------------|
| `GlobalScopeUsage` | 1.1 - Using GlobalScope in Production Code |
| `InlineCoroutineScope` | 1.3 - Breaking Structured Concurrency |
| `RunBlockingInSuspend` | 2.2 - Using runBlocking Inside Suspend Functions |
| `DispatchersUnconfined` | 3.2 - Abusing Dispatchers.Unconfined |
| `CancellationExceptionSubclass` | 5.2 - Extending CancellationException for Domain Errors |
| `CancellationExceptionSwallowed` | 4.3 - Swallowing CancellationException |
| `JobInBuilderContext` | 3.4 - Passing Job() Directly as Context to Builders |
| `RedundantLaunchInCoroutineScope` | 2.1 - Using launch on the Last Line of coroutineScope |
| `SuspendInFinally` | 4.4 - Suspendable Cleanup Without NonCancellable |
| `UnusedDeferred` | 1.2 - Using async Without Calling await |
| `BlockingCallInCoroutine` | 3.1 - Mixing Blocking Code with Wrong Dispatchers |
| `RunBlockingWithDelayInTest` | 6.1 - Slow Tests with Real Delays |
| `ExternalScopeLaunch` | 1.3 - Breaking Structured Concurrency |
| `LoopWithoutYield` | 4.1 - Ignoring Cancellation in Intensive Loops |
| `ScopeReuseAfterCancel` | 4.5 - Reusing a Cancelled CoroutineScope |
| `ChannelNotClosed` | 7.1 - Forgetting to Close Manual Channels |
| `ConsumeEachMultipleConsumers` | 7.2 - Sharing consumeEach Among Multiple Consumers |
| `FlowBlockingCall` | 9.1 - Blocking Code in flow { } Builder |
| `MisplacedTryCatchInScope` | 5.4 - Misplaced try-catch Inside coroutineScope |

---

## Compiler Plugin Rules

These rules replicate the Compiler Plugin functionality as Detekt rules, allowing you to use only Detekt without the compiler plugin.

### 1. GlobalScopeUsage

**Detects:** Usage of `GlobalScope.launch` or `GlobalScope.async`.

```kotlin
// ❌ BAD
GlobalScope.launch {
    fetchData()  // Coroutine without lifecycle
}

GlobalScope.async {
    computeValue()  // Cannot be cancelled from outside
}

// ✅ GOOD - Framework scopes
class MyViewModel : ViewModel() {
    fun load() {
        viewModelScope.launch { fetchData() }
    }
}

// ✅ GOOD - Annotated with @StructuredScope
fun process(@StructuredScope scope: CoroutineScope) {
    scope.launch { fetchData() }
}

// ✅ GOOD - Structured builders
suspend fun process() = coroutineScope {
    launch { fetchData() }
}
```

**Severity:** Error or Warning (configurable)

---

### 2. InlineCoroutineScope

**Detects:** Inline creation of `CoroutineScope(...).launch/async` or properties initialized with `CoroutineScope(...)`.

```kotlin
// ❌ BAD - Inline creation with launch/async
CoroutineScope(Dispatchers.IO).launch {
    fetchData()  // Orphan coroutine
}

// ❌ BAD - Property initialized with CoroutineScope
val viewModelScope = CoroutineScope(Dispatchers.Main)

// ✅ GOOD - Annotated with @StructuredScope
class Repository(@StructuredScope private val scope: CoroutineScope) {
    fun fetch() {
        scope.launch { fetchData() }
    }
}

// ✅ GOOD - Framework scopes
class MyViewModel : ViewModel() {
    fun load() {
        viewModelScope.launch { fetchData() }
    }
}

// ✅ GOOD - Structured builders
suspend fun process() = coroutineScope {
    launch { fetchData() }
}
```

**Severity:** Error or Warning (configurable)

---

### 3. RunBlockingInSuspend

**Detects:** Calls to `runBlocking` inside `suspend` functions.

```kotlin
// ❌ BAD - runBlocking in suspend function
suspend fun fetchData() {
    runBlocking {  // Blocks the thread!
        delay(1000)
        loadFromNetwork()
    }
}

// ✅ GOOD - Direct suspend
suspend fun fetchData() {
    delay(1000)  // Non-blocking
    loadFromNetwork()
}

// ✅ GOOD - runBlocking at top level (entry point)
fun main() = runBlocking {
    fetchData()
}

@Test
fun testSomething() = runBlocking {
    val result = fetchData()
    assertEquals(expected, result)
}
```

**Severity:** Warning

---

### 4. DispatchersUnconfined

**Detects:** Usage of `Dispatchers.Unconfined` in coroutine builders.

```kotlin
// ⚠️ WARNING - Dispatchers.Unconfined
scope.launch(Dispatchers.Unconfined) {
    doWork()  // Unpredictable thread
}

withContext(Dispatchers.Unconfined) {
    processData()  // Can execute on any thread
}

// ✅ GOOD - Appropriate dispatchers
scope.launch(Dispatchers.Default) {  // CPU-bound
    heavyComputation()
}

scope.launch(Dispatchers.IO) {  // IO-bound
    networkCall()
    fileOperation()
}

scope.launch(Dispatchers.Main) {  // UI updates
    updateUI()
}
```

**Severity:** Warning

**Note:** `Dispatchers.Unconfined` may be acceptable in very specific cases (testing, temporary legacy code).

---

### 5. CancellationExceptionSubclass

**Detects:** Classes that extend `CancellationException`.

```kotlin
// ❌ BAD - Domain error extending CancellationException
class UserNotFoundException : CancellationException("User not found")

suspend fun fetchUser(id: String) {
    if (user == null) {
        throw UserNotFoundException()  // Treated as cancellation!
    }
}

// ✅ GOOD - Regular exception for domain errors
class UserNotFoundException : Exception("User not found")

suspend fun fetchUser(id: String) {
    if (user == null) {
        throw UserNotFoundException()  // Proper exception handling
    }
}

// ✅ GOOD - Handle cancellation separately
suspend fun process() {
    try {
        fetchUser(id)
    } catch (e: CancellationException) {
        throw e  // Re-throw cancellation
    } catch (e: UserNotFoundException) {
        handleError(e)  // Handle domain error
    }
}
```

**Severity:** Error or Warning (configurable)

---

### 6. CancellationExceptionSwallowed

**Detects:** `catch(Exception)` or `catch(Throwable)` in coroutine context (suspend functions or builder blocks) that may swallow `CancellationException`. Use a separate `catch (e: CancellationException) { throw e }` or rethrow in the catch block.

**Severity:** Warning

---

### 7. JobInBuilderContext

**Detects:** `Job()` or `SupervisorJob()` passed as context to `launch`, `async`, or `withContext`. Use `supervisorScope { }` for supervision, or omit the context to use the parent's Job.

**Severity:** Warning

---

### 8. RedundantLaunchInCoroutineScope

**Detects:** A single `launch { }` inside `coroutineScope { }` or `supervisorScope { }`. Execute the work directly without wrapping in `launch`.

**Severity:** Warning

---

### 9. SuspendInFinally

**Detects:** Suspend calls (e.g. `delay`, `withContext`) in a `finally` block not wrapped in `withContext(NonCancellable) { }`. Wrap cleanup in `withContext(NonCancellable)` so it runs even when cancelled.

**Severity:** Warning

---

### 10. UnusedDeferred

**Detects:** `async { }` result assigned to a variable that is never awaited (no `.await()` or `awaitAll()` in the same block). Use `launch { }` if no result is needed, or call `.await()`.

**Severity:** Warning

---

## Detekt-Only Rules

These rules are only available as Detekt Rules because they require static analysis that is not possible at compile time.

### 11. BlockingCallInCoroutine

**Detects:** Blocking calls inside coroutines.

```kotlin
// ❌ BAD
scope.launch {
    Thread.sleep(1000)           // Blocks the thread
    inputStream.read()           // Blocking I/O
    jdbcStatement.executeQuery() // Blocking JDBC
    okHttpCall.execute()         // Synchronous HTTP
}

// ✅ GOOD
scope.launch {
    delay(1000)                  // Non-blocking
    withContext(Dispatchers.IO) {
        inputStream.read()       // Wrapped properly
    }
}
```

**Detected Methods:**

| Category | Methods |
|----------|---------|
| Thread | `Thread.sleep()` |
| I/O Streams | `InputStream.read()`, `OutputStream.write()`, `BufferedReader.readLine()` |
| JDBC | `Statement.execute*()`, `Connection.prepareStatement()`, `ResultSet.next()` |
| HTTP | `okhttp3.Call.execute()`, `retrofit2.Call.execute()` |
| Concurrency | `Future.get()`, `BlockingQueue.take()`, `BlockingQueue.put()`, `CountDownLatch.await()`, `Semaphore.acquire()` |

**Platforms:** JVM only

---

### 12. RunBlockingWithDelayInTest

**Detects:** `runBlocking` with `delay()` in test files.

```kotlin
// ❌ BAD - Slow test (waits real time)
@Test
fun `test something`() = runBlocking {
    delay(1000)  // Waits 1 real second
    assertEquals(expected, result)
}

// ✅ GOOD - Fast test (virtual time)
@Test
fun `test something`() = runTest {
    delay(1000)  // Instant - virtual time
    assertEquals(expected, result)
}
```

**Applies to Files:**
- `*Test.kt`
- `*Tests.kt`
- `*Spec.kt`
- Files in `/test/` or `/androidTest/`

---

### 13. ExternalScopeLaunch

**Detects:** Launch on external scope from suspend functions.

```kotlin
// ❌ BAD - Breaks structured concurrency
class MyService(private val scope: CoroutineScope) {
    suspend fun process() {
        scope.launch { work() }  // Not tied to process() lifecycle
    }
}

// ✅ GOOD - Structured concurrency
class MyService {
    suspend fun process() = coroutineScope {
        launch { work() }  // Tied to process() lifecycle
    }
}

// ✅ GOOD - Explicit fire-and-forget (non-suspend)
class MyService(private val scope: CoroutineScope) {
    fun fireAndForget() {
        scope.launch { work() }
    }
}
```

**Excluded Scopes (Framework):**
- `viewModelScope`
- `lifecycleScope`
- `rememberCoroutineScope`

---

### 14. LoopWithoutYield

**Detects:** Loops without cooperation points in suspend functions.

```kotlin
// ❌ BAD - Cannot be cancelled during loop
suspend fun processItems(items: List<Item>) {
    for (item in items) {
        heavyComputation(item)  // No cooperation
    }
}

// ✅ GOOD - With ensureActive()
suspend fun processItems(items: List<Item>) {
    for (item in items) {
        ensureActive()          // Check cancellation
        heavyComputation(item)
    }
}

// ✅ GOOD - With yield()
suspend fun processItems(items: List<Item>) {
    for (item in items) {
        yield()                 // Cooperation point
        heavyComputation(item)
    }
}
```

**Recognized Cooperation Points:**
- `yield()`
- `ensureActive()`
- `delay()`
- `suspendCancellableCoroutine`
- `withTimeout()` / `withTimeoutOrNull()`

---

### 15. ScopeReuseAfterCancel

**Detects:** `scope.cancel()` followed by `scope.launch` or `scope.async` in the same function. A cancelled scope does not accept new children.

**Severity:** Warning

---

### 16. ChannelNotClosed (CHANNEL_001 — §7.1)

**Detects:** Manual `Channel()` (or `Channel<T>()`) creation without a corresponding `close()` call in the same function. Consumers using `for (x in channel)` can block forever if the channel is never closed.

**Heuristic:** Only checks within the same function. Channels closed in another function or via structured concurrency may still be reported; use `@Suppress` when appropriate.

```kotlin
// ❌ BAD
fun main() {
    val ch = Channel<Int>()
    ch.send(1)
    // ch never closed
}

// ✅ GOOD - close in same function
fun main() {
    val ch = Channel<Int>()
    try {
        ch.send(1)
    } finally {
        ch.close()
    }
}

// ✅ GOOD - use produce (closes automatically)
suspend fun flow() = produce {
    send(1)
}
```

**Severity:** Warning

---

### 17. ConsumeEachMultipleConsumers (CHANNEL_002 — §7.2)

**Detects:** The same channel variable used with `consumeEach` from multiple coroutines (sibling `launch`/`async` in the same function). `consumeEach` cancels the channel when finished, breaking other consumers.

```kotlin
// ❌ BAD
scope.launch { ch.consumeEach { } }
scope.launch { ch.consumeEach { } }

// ✅ GOOD - use for (value in channel) per consumer
scope.launch { for (v in ch) { } }
scope.launch { for (v in ch) { } }
```

**Severity:** Warning

---

### 18. FlowBlockingCall (FLOW_001 — §9.1)

**Detects:** Blocking calls (e.g. `Thread.sleep`, synchronous I/O, JDBC) inside `flow { }`. The flow block runs in the collector's context; blocking can freeze the wrong thread and cooperate poorly with cancellation.

**Recommended:** Use `flowOn(Dispatchers.IO)` or suspend APIs inside the flow builder.

```kotlin
// ❌ BAD
flow {
    Thread.sleep(100)
    emit(1)
}

// ✅ GOOD
flow {
    delay(100)
    emit(1)
}.flowOn(Dispatchers.IO)
```

**Severity:** Warning

---

### 19. MisplacedTryCatchInScope (EXCEPT_004 — §5.4)

**Detects:** A `try` with at least one `catch` placed inside a `coroutineScope { }` lambda whose try block calls `await()`, `join()`, `awaitAll(...)` or `joinAll(...)` on a child created by `async`/`launch` in that same lambda (a local variable, a simple alias, or an inline `async { }.await()`). The child is a structural child of the scope, so its failure cancels the scope and `coroutineScope` rethrows to its caller; the catch cannot stop it.

**Recommended:** Wrap the whole `coroutineScope` call, catch inside the `async`/`launch` block, or use `supervisorScope`.

```kotlin
// ❌ BAD: the failure still leaves coroutineScope
suspend fun bad(): Int = coroutineScope {
    val d = async<Int> { error("boom") }
    try { d.await() } catch (e: Exception) { 0 }
}

// ✅ GOOD: wrap the whole coroutineScope call
suspend fun good1(): Int =
    try { coroutineScope { async<Int> { error("boom") }.await() } } catch (e: Exception) { 0 }

// ✅ GOOD: catch inside the child
suspend fun good2(): Int = coroutineScope {
    async { try { error("boom") } catch (e: Exception) { 0 } }.await()
}

// ✅ GOOD: supervisorScope isolates its direct children
suspend fun good3(): Int = supervisorScope {
    val d = async<Int> { error("boom") }
    try { d.await() } catch (e: Exception) { 0 }
}
```

**Not reported:** `try/catch` around the whole `coroutineScope`, `supervisorScope`, exceptions caught inside the `async`/`launch` block, a `Deferred` received as a parameter, and `try` with only `finally`. Lambdas of `async`/`launch`, `supervisorScope` and nested `coroutineScope` are not entered (a nested scope is reported once by its own call).

**Limitations (PSI based, no type resolution):** calls are matched by name and tracked children by variable name; smart-cast receivers are not unwrapped; `async`/`launch` arguments are not inspected, so `async(SupervisorJob()) { }` is reported although the catch can be legitimate; a catch that rethrows is still reported.

**Severity:** Warning

---

## Running Detekt

### Validating rules in this repository

The **sample-detekt** module contains one intentional violation per rule so you can confirm that each rule runs correctly. From the project root:

```bash
./gradlew -p detekt-legacy :sample-detekt:detekt
```

You should see 19 findings from the `structured-coroutines` rule set. See [sample-detekt/README.md](../sample-detekt/README.md) for the list of example files and expected findings.

### In your own project

```bash
# Full analysis
./gradlew detekt

# Specific module analysis (KMP)
./gradlew :composeApp:detekt

# With HTML report (generated in build/reports/detekt/)
./gradlew detekt
# Then open: build/reports/detekt/detekt.html
```

---

## Troubleshooting: Detekt not running in another project

If Detekt runs but the **Structured Coroutines rules** do not report anything (or you get a class-loading error), check the following.

### 1. Use `detektPlugins`, not `implementation`

Custom rules are loaded only from the `detektPlugins` configuration:

```kotlin
// ✅ Correct
dependencies {
    detektPlugins("io.github.santimattius:structured-coroutines-detekt-rules:1.1.1")
}

// ❌ Wrong – rules will not be loaded
dependencies {
    implementation("io.github.santimattius:structured-coroutines-detekt-rules:1.1.1")
}
```

### 2. Config section name must be `structured-coroutines`

In `detekt.yml` (or your config file), the section for these rules **must** be named exactly `structured-coroutines:` (with hyphen):

```yaml
# ✅ Correct
structured-coroutines:
  GlobalScopeUsage:
    active: true
  BlockingCallInCoroutine:
    active: true

# ❌ Wrong – rules will not be configured
structured_coroutines:   # underscore
  ...
```

### 3. Repositories

- **Published artifact:** the project (or its `buildscript`/plugin management) must have `mavenCentral()` so the dependency can be resolved.
- **Local build:** from this repo run `./gradlew :detekt-legacy:detekt-rules:publishToMavenLocal`. In the other project add `mavenLocal()` and use the same version as in this repo’s `gradle.properties` (`PROJECT_VERSION`):

```kotlin
// settings.gradle.kts (or build.gradle.kts)
dependencyResolutionManagement {
    repositories {
        mavenLocal()   // for local testing
        mavenCentral()
    }
}
```

### 4. Detekt version compatibility

These rules are built against **Detekt 1.23.x**. If your project uses a very different Detekt version (e.g. 1.19 or 2.x), you may see `NoClassDefFoundError` or rules not loading. Prefer the same major/minor Detekt version:

```kotlin
plugins {
    id("io.gitlab.arturbosch.detekt") version "1.23.7"
}
```

### 5. Verify that the rule set is loaded

Run Detekt with `--debug` and look for the rule set in the output:

```bash
./gradlew detekt --debug 2>&1 | grep -i structured
```

You should see references to the `structured-coroutines` rule set. If not, the JAR is not on the `detektPlugins` classpath or the version could not be resolved.

---

## Kotlin Multiplatform Configuration

For KMP projects, configure source sets:

```kotlin
// build.gradle.kts
detekt {
    config.setFrom("${project.rootDir}/config/detekt/detekt.yml")
    baseline = file("$rootDir/detekt-baseline.xml")
    autoCorrect = false

    // Configure source sets for KMP
    source = files(
        "src/commonMain/kotlin",
        "src/androidMain/kotlin",
        "src/iosMain/kotlin",
        "src/jvmMain/kotlin",
        "src/jsMain/kotlin"
    )
}
```

### Excluding Specific Source Sets

For KMP projects, you can exclude specific source sets from certain rules:

```yaml
structured-coroutines:
  BlockingCallInCoroutine:
    active: true
    # Only analyze JVM code (Thread.sleep, JDBC don't exist on other platforms)
    excludes: ['commonMain', 'iosMain', 'jsMain', 'wasmMain']
```

---

## CI Integration

### GitHub Actions

```yaml
# .github/workflows/detekt.yml
name: Detekt

on: [push, pull_request]

jobs:
  detekt:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          java-version: '17'
          distribution: 'temurin'
      - name: Run Detekt
        run: ./gradlew detekt
      - name: Upload Report
        uses: actions/upload-artifact@v4
        if: failure()
        with:
          name: detekt-report
          path: build/reports/detekt/
```

---

## Suppressing Rules

For a **unified table** of suppression identifiers across Compiler, Detekt, Lint, and IntelliJ (by rule code), see [Suppressing rules](../docs/SUPPRESSING_RULES.md).

### Suppress for Specific Code

```kotlin
@Suppress("BlockingCallInCoroutine")
suspend fun legitimateBlockingCall() {
    // Documented special case
    Thread.sleep(100)
}
```

### Suppress at File Level

```kotlin
@file:Suppress("LoopWithoutYield")
package com.example.intensive
```

### Suppress in Configuration

```yaml
structured-coroutines:
  GlobalScopeUsage:
    active: true
    excludes:
      - '**/legacy/**'
      - '**/test/**'
```

---

## License

```
Copyright 2026 Santiago Mattiauda

Licensed under the Apache License, Version 2.0
```
