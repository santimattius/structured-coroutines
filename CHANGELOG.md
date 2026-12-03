# Changelog

All notable changes to **Structured Coroutines** are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions track [Semantic Versioning](https://semver.org/).

---

## [Unreleased]

### Added

- **`runTestWithMain`** in `:runtime-test` (multiplatform): like `runTest`, but installs a test dispatcher as `Dispatchers.Main` and always resets it, including when the block throws. Defaults to a `StandardTestDispatcher` on the `TestScope`'s scheduler, so `Main` and `testDispatcherProvider()` share one virtual clock (#167).
- **`:runtime-test-junit4`** (`io.github.santimattius:structured-coroutines-runtime-test-junit4`, JVM only): `MainCoroutinesTestRule`, a JUnit4 `TestWatcher` that sets/resets `Dispatchers.Main`. Separate artifact so `:runtime-test` keeps its no-transitive-test-libraries guarantee (#167).

### Changed

- Runtime family version bumped to `0.2.0` (minor, because dropping targets is a breaking change on the `0.x` line) (`RUNTIME_VERSION`); install snippets in the runtime READMEs now use it.
- **Maven Central file count**: `structured-coroutines-annotations` now has its own release train (`ANNOTATIONS_VERSION`, `annotations-v<version>` tag, `publishAnnotationsToMavenCentral`) and is no longer re-published by every toolkit release.
- **Breaking (runtime family)**: `:runtime` and `:runtime-test` no longer publish the `watchos*`, `tvos*` and `wasmWasi` targets, which cuts ~170 published files per module per release.
- `:runtime` family now publishes an empty javadoc jar per target instead of the full Dokka HTML (~1.3 MB x ~18 targets), cutting the runtime release from ~31 MB to ~5 MB. The API reference on GitHub Pages is unchanged.

### Fixed

- **`AndroidTraceSink` span slices truncated under concurrency**: the async slice `span:<name>` could receive `begin`/`end` out of order when segments of one span started and finished on several threads, which made Perfetto show only the first fraction of the span (observed on an Android 15 emulator: ~110 ms of a 1.3 s span). The span transition and its trace call are now one atomic operation, so `begin`/`end` strictly alternate. Covered by a multi-threaded regression test.

### Changed

- Runtime family version bumped to `0.1.0-ALPHA02` (`RUNTIME_VERSION`); install snippets in the runtime READMEs now use it.

- **`:runtime-tracing-jvm` is now `:runtime-tracing`**, a Kotlin Multiplatform module (JVM + Android) published as `io.github.santimattius:structured-coroutines-runtime-tracing`. `PerfettoTraceSink` now also works on Android with an `androidx.tracing` `Tracer`, adding slice arguments (`queue_delay_ns`, `span_name`, ...) and span flows that `AndroidTraceSink` cannot express (#170). Migration from `0.1.0-ALPHA01`: replace the `...-tracing-jvm` artifact with `...-tracing`; the package and API are unchanged. Verified on an Android 15 emulator by an instrumented test.

- The runtime modules moved under a single `coroutines-runtime/` directory (`coroutines-runtime/runtime`, `runtime-test`, `runtime-tracing`, `runtime-benchmark`) with a new family README. Gradle project paths (`:runtime`, `:runtime-test`, ...), Maven coordinates and API dumps are unchanged; no behavior change.

- Runtime artifacts now have an independent release train. The ordinary
  `publishToMavenCentral` task publishes only `PROJECT_VERSION` toolkit artifacts;
  `:runtime`, `:runtime-test`, and `:runtime-tracing` publish together through
  `publishRuntimeToMavenCentral` with their shared `RUNTIME_VERSION`. Runtime releases
  require a `runtime-v<RUNTIME_VERSION>` tag that is validated before tests, ABI checks,
  publication-graph verification, or credential use.

---

## [1.2.2] — 2026-12-02

IntelliJ plugin `1.2.3`.

### Fixed

- **AsyncWithoutAwait false positives (IntelliJ, Android Lint, and compiler)**: application `async` calls are no longer mistaken for coroutine builders.
- **LifecycleAwareScope and ViewModelScopeLeak false positives (Android Lint)**: application `CoroutineScope` factories and `launch`/`async` builders are no longer mistaken for kotlinx.coroutines APIs.
- **SCOPE_003 false positive (IntelliJ plugin and Android Lint)**: `launch`/`async` calls resolved outside `kotlinx.coroutines`, such as Compose/AndroidX `ActivityResultLauncher.launch(input)`, are no longer reported. The IntelliJ inspection still reports calls it cannot resolve.
- **SCOPE_003 (IntelliJ plugin 1.2.3 and Android Lint/toolkit 1.2.2)** — Recognize `rememberCoroutineScope()` captured by local functions without ignoring shadowing, and honor local-function `@Suppress`.

---

## [1.2.1] — 2026-10-30

### Fixed

- **Detekt false positives (#155)**:
  - **CANCEL_003** `CancellationExceptionSwallowed` now accepts `ensureActive()` (plain or `currentCoroutineContext().ensureActive()`) in the catch block, matching the compiler checker.
  - **CANCEL_001** `LoopWithoutYield` now treats `while (currentCoroutineContext().isActive)` and `while (coroutineContext.isActive)` as cooperation points; a bare `while (isActive)` is accepted only inside a scope-builder lambda.
  - **RUNBLOCK_001** `RedundantLaunchInCoroutineScope` only reports when the single `launch` is the last statement of the scope; a `launch` followed by other work runs concurrently and is no longer reported.
  - **SCOPE_002 / SCOPE_003** `UnusedDeferred` and `ExternalScopeLaunch` ignore `async()`/`launch()` calls with no arguments (e.g. Lettuce `connection.async()`), since kotlinx builders always take a block.
  - `CoroutineDetektUtils.isInsideScopeBuilderBlock` now recognizes lambdas passed as trailing arguments (it looked at the wrong PSI parent).

---

## [1.2.0] — 2026-10-27

### Added

- **`:runtime` module** (`io.github.santimattius:structured-coroutines-runtime`) — new optional Kotlin Multiplatform library with the compliant replacements for patterns the toolkit flags: `safeCallbackFlow`, `runCatchingCancellable`, `withCleanup`, `withTimeoutResult`, `parallel`, `supervisedAll`, `concurrentOrdered`, `hedged`, `warmIn`, `DispatcherProvider` / `DefaultDispatcherProvider`, `Dispatchers.ioCompat`, `instrumented()` (`InstrumentedDispatcher`), `StateHolder`, `EventChannel`, `launchInSafely` and `stateInWhileSubscribed`. Versioned independently on a `0.x` line via `RUNTIME_VERSION` (decoupled from `PROJECT_VERSION`); every declaration requires opting in to `@ExperimentalStructuredCoroutines`; binary-compatibility checking (`apiCheck`) is advisory in CI. See [runtime/README.md](runtime/README.md). (#115, #116, #117, #118, #119, #121, #124, #125, #126)
- **`:runtime-test` module** (`io.github.santimattius:structured-coroutines-runtime-test`) — `TestDispatcherProvider` and `TestScope.testDispatcherProvider()`, a `DispatcherProvider` whose dispatchers share one test scheduler. Separate artifact so production consumers of `:runtime` never get `kotlinx-coroutines-test` transitively; same `RUNTIME_VERSION` line and experimental opt-in as `:runtime`. See [runtime-test/README.md](runtime-test/README.md). (#123)
- **EXCEPT_004** `MisplacedTryCatchInScope` — Compiler (FIR): detects a `try/catch` placed inside a `coroutineScope { }` lambda around `await()`/`join()` of an `async`/`launch` created in that same lambda. The child is a structural child of the scope, so its failure cancels the scope and `coroutineScope` rethrows to its caller; the catch cannot contain it. Wrap the whole `coroutineScope` call, catch inside the child block, or use `supervisorScope`. Default severity `warning`; configurable via `misplacedTryCatchInScope`. (#100)
- **EXCEPT_004** `MisplacedTryCatchInScope` — Detekt: PSI-based, name-matching heuristic with the same detection as the compiler checker (children tracked via local variables and simple aliases, inline `async { }.await()`, `await`/`join`/`awaitAll`/`joinAll`; does not enter `async`/`launch`, `supervisorScope` or nested `coroutineScope` lambdas). Warning severity. Known limitations: `async(SupervisorJob()) { }` is still reported, a catch that rethrows is still reported, and smart-cast receivers are not unwrapped. Detekt rule count goes from 40 to 41. (#100)
- **EXCEPT_004** `MisplacedTryCatchInScope` — Android Lint: detects a `try/catch` placed inside a `coroutineScope { }` lambda around `await()`/`join()`/`awaitAll()`/`joinAll()` of an `async`/`launch` created in that same lambda (local variables, simple aliases and inline `async { }.await()`). Mirrors the compiler rule; does not descend into child builders, `supervisorScope` or nested `coroutineScope`. Default severity `warning`. Known limitations: smart-cast receivers are not unwrapped, `async`/`launch` arguments are not inspected (so `async(SupervisorJob()) { }` is reported), and a catch that rethrows is still reported. (#100)
- **EXCEPT_004** `MisplacedTryCatchInScope` — IntelliJ: new inspection (WARNING, enabled by default) with the same detection as the compiler checker, name-based (no type resolution): reports a `try/catch` inside `coroutineScope { }` around `await()`/`join()`/`awaitAll`/`joinAll` of an `async`/`launch` created in that same lambda. Known limitations: smart-cast receivers are not unwrapped, `async(SupervisorJob()) { }` is still reported, and a catch that rethrows is still reported. No quick fix. (#100)

- **`:runtime` Android target** — `:runtime` now declares an Android target (`minSdk` 23, `compileSdk` 36) using the AGP KMP library plugin (`com.android.kotlin.multiplatform.library`) and publishes `androidJvm` Gradle variants alongside the `jvm` ones. `Dispatchers.ioCompat` on Android is `Dispatchers.IO` (the JVM actual now lives in a shared `jvmAndAndroid` source set). The Android variant is not covered by `apiCheck` (BCV 0.18.1 has no support for it); the JVM dump moved from `runtime/api/runtime.api` to `runtime/api/jvm/runtime.api` with identical content.

- **`:runtime` tracing** — a trace event model (`TraceEvent.Queued`/`Started`/`Finished`, `TraceLevel`, `TraceOutcome`, `ThreadInfo`) and the `TraceSink` port with `CompositeSink`, `RingBufferSink` and `LoggingSink`; `TracingDispatcher` and `DispatcherProvider.traced(sink)` to observe dispatched segments (zero overhead when the sink is disabled); `StatsSink`, aggregating per-dispatcher counters, concurrency and queue-delay/run-time histograms; and `AndroidTraceSink` (Android target), which writes slices and `pending`/`running` counter tracks per dispatcher to `android.os.Trace` so they appear in Perfetto and Macrobenchmark `TraceSectionMetric`. Experimental; `AndroidTraceSink` is not validated on a device yet. Pool sampling: `PoolSampler` emits periodic `TraceEvent.PoolSample`s from a `StatsSink` (launched explicitly in the caller's scope, never implicitly), `List<PoolSample>.signals()` adds `PoolSignal.BacklogGrowing` and `PoolSignal.PoolSaturated`, and `TracedDispatcherProvider.parallelism(label)` gives an inferred pool limit for `default`/`io` on JVM and Android (`null` elsewhere). See [runtime/README.md](runtime/README.md#tracing).

- **`:runtime-test` tracing helpers** — `RecordingSink`, a thread-safe `TraceSink` that records events in order (`events`, `eventsOf<T>()`, `clear()`, configurable `maxLevel`), and `TraceSinkContract`, an annotation-free reusable contract check for any `TraceSink` (never throws, concurrent emit, stable `isEnabled`). See [runtime-test/README.md](runtime-test/README.md).

- **`:runtime-tracing-jvm` module** (`io.github.santimattius:structured-coroutines-runtime-tracing-jvm`) — `PerfettoTraceSink`, a `TraceSink` that writes dispatch slices, `pending`/`running` counter tracks (plus `PoolSample` counters) and span flows through `androidx.tracing` 2.0.5, and `PerfettoTraceSession`, which owns a file-backed driver and writes a `.perfetto-trace` file you can open in ui.perfetto.dev. Mirrors `AndroidTraceSink`'s mapping; never installs a global tracer. Separate artifact so `:runtime` never depends on `androidx.tracing`; requires JDK 11+. Experimental. See [runtime-tracing-jvm/README.md](runtime-tracing-jvm/README.md).

- **`:runtime-benchmark` module** (not published) — opt-in JVM harness, `./gradlew :runtime-benchmark:tracingBenchmark`, measuring the per-dispatch overhead of `TracingDispatcher` (disabled, no-op sink, `StatsSink`, `RingBufferSink`) against an unwrapped dispatcher. Not part of `build`/`check`/CI and asserts nothing; indicative numbers are in [runtime/README.md](runtime/README.md#overhead).

- **`:runtime` platform capabilities** — the extension seam for new targets: `TraceCapabilities` (`threadIdentity`, `systemTraceIntegration`, `counters`, `flows`), `expect val platformCapabilities` and `expect fun platformTraceSink(): TraceSink?`, with an `actual` on every target. Only Android returns a sink (`AndroidTraceSink`); the rest report none and degrade instead of failing. Additive, experimental. See [runtime/README.md](runtime/README.md#writing-a-platform-backend).

### Changed

- **Building the toolkit now requires Gradle 9.7.1 and AGP 9.4.1** (wrapper bumped from `9.0-milestone-1`; AGP is a build-time dependency of `:runtime` only), plus the Android SDK (platform 36, build-tools 36.0.0) available via `ANDROID_HOME` or `sdk.dir` in `local.properties`. CI installs the Android SDK with `android-actions/setup-android`. Consumers are unaffected.
- Gradle 9 compatibility fixes: `junit-platform-launcher` added to the test runtime classpath of `:compiler`, `:detekt-rules` and `:gradle-plugin`; the baseline tasks of `:gradle-plugin` declare caching behavior; `:sample-detekt` no longer fails on having no discoverable tests.
- The number of configurable compiler rules goes from 14 to 15 (new `misplacedTryCatchInScope` option in the Gradle DSL and CLI bridge). (#100)
- **`"disabled"` severity now really suppresses diagnostics at compile time (#68)** — a `structuredCoroutines { <rule>.set("disabled") }` check no longer just records the value for `structuredCoroutinesReport`; it now actually skips reporting for that rule. This is a real (non-breaking) behavior change: builds that were previously still failing/warning on a check set to `"disabled"` will now pass cleanly for that check. The `PluginConfiguration` object is now injected into every checker via a bound member reference (replacing the internal `PluginConfigurationHolder` global), and the decorative build-time "disabled" advisory warning introduced in 1.1.1 has been removed, since its message is no longer accurate.
- **`"error"`/`"warning"` severity now really applies, with a one-release grace period for tightening (#68)** — relaxing a check (`error` → `warning`, or anything → `disabled`) applies immediately, since it can only make a previously-failing build pass. *Tightening* a check (`warning` → `error`) is deferred: in **1.2.0** the check keeps reporting at its documented default severity, and the build logs a one-time advisory naming the rule, the configured value, the currently-effective severity, and the release (**1.3.0**) where enforcement starts. Set `severityEnforcement = "strict"` in the `structuredCoroutines { }` block to opt into immediate enforcement now, ahead of 1.3.0.
- **BREAKING (release blocker) — `@Suppress("<RULE_NAME>")` may stop matching a reconfigured check (#68, ADR-6)**: every configurable rule now has two diagnostic factories, one for each severity. The factory bound to the rule's **documented default** severity keeps its original name (e.g. `LOOP_WITHOUT_YIELD`, `DISPATCHERS_UNCONFINED_USAGE`) — unreconfigured builds are unaffected. The **opposite**-severity twin is suffixed `_WARNING` (for ERROR-default rules) or `_ERROR` (for WARNING-default rules) — e.g. `GLOBAL_SCOPE_USAGE_WARNING`, `LOOP_WITHOUT_YIELD_ERROR`. If you reconfigure a check away from its default severity (including via `severityEnforcement = "strict"` once a tightened check starts enforcing) **and** suppress it with `@Suppress("<ORIGINAL_NAME>")`, that suppression stops matching on the reconfigured path. **Remedy**: either update the `@Suppress` string to the suffixed twin name, or leave the check at its documented default severity.
- **BREAKING (IntelliJ) — `AsyncWithoutAwaitInspection` (SCOPE_002) and `UnstructuredLaunchInspection` (SCOPE_003) now default to `ERROR`** (previously `WARNING`), matching the compiler, Detekt, and Lint defaults, and matching `UnstructuredLaunchInspection`'s own sibling inspection under SCOPE_003 (`InlineCoroutineScopeInspection`), which was already `ERROR`. Findings that previously showed as warnings in the IDE now show as errors; adjust your inspection profile if you rely on the previous severity.
- **`SideEffectInMapOperatorInspection` (FLOW_008) now defaults to `INFO`** (previously `WARNING`), matching the manifest's documented `info` tier and Detekt's `Severity.Minor` for the same check. This is a relaxation: previously-warning-level findings now show at the lower `INFO` severity.

### Fixed

- **KMP_001 documentation and messages: accurate `Dispatchers.IO` availability** — the explanations claimed `Dispatchers.IO` "does not exist" on Native/JS and "crashes at runtime with `IllegalStateException`". It is not part of the common API (declared for JVM and Native only; on Native it needs `import kotlinx.coroutines.IO`; JS and Wasm have no IO dispatcher), so referencing it from `commonMain` fails to compile. Wording only; rule behavior is unchanged. (#120)
- **`NoSuchMethodError` on `FirResolvedQualifier.getClassId()` under Kotlin 2.4.20`** — `FirResolvedQualifier.classId` was removed as a member in Kotlin 2.4.20 (KT-84522), which broke `SuspendInFinallyChecker` (CANCEL_004), `UnstructuredLaunchChecker` (GlobalScope detection), and `DispatchersUnconfinedChecker` (DISPATCH_003) at runtime against a 2.4.20 `kotlin-compiler-embeddable`. All three checkers now resolve the `ClassId` through a shared `FirResolvedQualifier.resolvedClassId()` helper built from the stable `packageFqName`/`relativeClassFqName` members instead of the removed `.classId` member, and a structural guard test now forbids any direct `.classId` call on a `FirResolvedQualifier` under `compiler/src/main` to prevent the pattern — including the KDoc mutual-precedent citation chain between these three checkers that spread it (#71) — from reappearing. Behavior is unchanged on the pinned Kotlin 2.4.0. (#90)
- **CANCEL_004 false positive on a `CoroutineContext`-typed alias initialized to `NonCancellable`** — `SuspendInFinallyChecker.isNonCancellable` only recognized `NonCancellable` through its static type, so the pre-fix workaround for the crash above (`val NonCancellable: CoroutineContext = kotlinx.coroutines.NonCancellable`) still reported `CANCEL_004` even though the value assigned is genuinely `NonCancellable`. The checker now also unwraps one level through the resolved initializer of a property/variable reference (via `FirVariableSymbol.resolvedInitializer`) and re-checks it with the same rules, so the alias is recognized without reopening the false-negative risk `#69` tightened against (a `CoroutineContext`-typed value that isn't actually `NonCancellable` still reports). (#90 follow-up)
- **SCOPE_002 `UNUSED_DEFERRED` — Compiler: false positive on awaited `Deferred`s** — no longer reported when the await is not a top-level call statement (`val r = d.await()`, `return d.await()`, an `if`/`try` branch, a lambda, `listOf(d).awaitAll()`, a `select` `onAwait` clause) or goes through a local alias (including `as`, `!!`, elvis, `if` and smart casts). (#102, #128)
- **SCOPE_002 (`AsyncWithoutAwaitInspection`) — IntelliJ: false positive on wrapped aliases and `onAwait`** — `ScopeAnalyzer.isDeferredAwaited` now follows the same wrappers as the compiler checker (`val e = d as Deferred<*>`, `d!!`, `d ?: other`, `if (c) d else other`) and counts `select { d.onAwait { } }` as an await. Name-based, so it can only suppress a report, never add one. (#128 follow-up)
- **SCOPE_002 `UnusedDeferred` — Detekt: false positive on awaited `Deferred`s** — no longer reported when the `Deferred` is awaited through a call chain (`scope.async { }.await()`, `xs.map { async { } }.awaitAll()`) or through a `val`. (#103)
- **SCOPE_002 (`AsyncWithoutAwait`) Lint false positives on awaited `Deferred`s** — `AsyncWithoutAwaitDetector` no longer reports an `async` whose result is awaited through a call chain or a `val`: `async { }.await()` (including in a `val` initializer or inside a `launch` assigned to a `val`), `d.await()` / `val r = d.await()` / `return d.await()`, `xs.map { async { } }.awaitAll()` and `val defs = xs.map { async { } }; defs.awaitAll()`, `listOf(d).awaitAll()`, an alias of the `Deferred`, and a `Deferred` returned from a lambda whose result is awaited. Matching through `val`s is name-based, so name shadowing can only suppress a report, never create one. (#104)
- **DISPATCH_003 silent no-fire on `Dispatchers.Unconfined`** — `DispatchersUnconfinedChecker` matched the `Dispatchers` receiver against `FirPropertyAccessExpression`, but a resolved object reference (e.g. the `Dispatchers` in `Dispatchers.Unconfined`) surfaces as `FirResolvedQualifier` — so the check always returned false and the rule never fired, even for the exact pattern documented in its own KDoc. It now also resolves via `FirResolvedQualifier.classId`, with a `ConeClassLikeType` lookup-tag fallback for a receiver reached through a property alias. (#71)
- **RUNBLOCK_001 silent no-fire on a single trailing `launch`** — `RedundantLaunchInCoroutineScopeChecker` cast the trailing lambda argument of `coroutineScope { }` directly to `FirBlock`, but it is actually wrapped in a `FirAnonymousFunctionExpression` whose `anonymousFunction.body` is the real block — so the cast always returned null and the rule never fired. The checker's statement counter also now unwraps `FirReturnExpression` (the implicit-return wrapper for a lambda's last expression) so a trailing `launch` reached via implicit return is counted correctly. (#71)
- **CANCEL_001 (`LoopWithoutYield`) false negative when the only apparent cooperation point was dead code** — Detekt's `LoopWithoutYieldRule` and Lint's `LoopWithoutYieldDetector` now prune declared-but-never-invoked local `suspend fun`s and property accessors while searching a loop body for a cooperation point, mirroring the compiler's `CooperationPointFinder` pruning fixed in 1.1.1 (#66). Previously, a loop such as `while (true) { suspend fun helper() { delay(1) } }` — where `helper()` is declared but never called — silently passed in Detekt and Lint even though the loop never actually cooperates with cancellation; the compiler check was already correct. (#82)
- **4 Lint detectors were never running, unconditionally, since they were added** — `SuspendInFinallyDetector` (CANCEL_004), `CancellationExceptionSubclassDetector` (EXCEPT_002), `CancellationExceptionSwallowedDetector` (CANCEL_003), and the custom-scope-field check inside `LifecycleAwareScopeDetector` (ARCH_002) all relied on Android Lint's `SourceCodeScanner.visitClass(context, declaration)` without registering `applicableSuperClasses()` — a combination Lint's dispatcher never invokes. They now use `getApplicableUastTypes()` + `createUastHandler()`, the correctly-dispatched mechanism already used by every other detector in this module. **Behavior change you will notice**: these four Lint checks previously produced zero findings under any input; existing code that triggers them will start showing new Lint warnings/errors after upgrading, for the first time. (#83)
- **RUNBLOCK_002 manifest severity out of sync with every implementation** — `docs/rule-codes.yml` documented `default_severity: warning` for `RunBlockingInSuspend`, but the compiler, Detekt, Lint, and IntelliJ checks all already default to `error`. Doc-only fix; no runtime behavior changed.

---

## [1.1.1] — 2026-08-24

### Added

- **Gradle DSL `"disabled"` severity value** — every per-check `structuredCoroutines { ... }` property (all 14 rules) now accepts `"disabled"` in addition to `"error"`/`"warning"`. Setting a check to `"disabled"` emits a one-time build-time advisory warning (once per project, not once per Kotlin Multiplatform compilation) naming the check, and `structuredCoroutinesReport` renders it as a distinct `DISABLED` state instead of coercing it to error/warning. `"disabled"` is decorative this release — the check still reports at its default severity — because no `CommandLineProcessor` is registered to carry DSL values into the compiler plugin yet. Real compile-time suppression is tracked in [#68](https://github.com/santimattius/structured-coroutines/issues/68). Only the exact string `"disabled"` is recognized (case-insensitive); `"off"` is not an alias, and unrecognized/typo values keep the existing silent fallback to the check's default severity. (#67)
### Fixed

- **CANCEL_001 false negatives on non-top-level cooperation points** — `LoopWithoutYieldChecker` now performs a deep, structural search for cooperation points (`yield`, `ensureActive`, `delay`, `suspendCancellableCoroutine`, `withTimeout`, `withTimeoutOrNull`, or any resolved suspend call) anywhere in a loop body's statement tree — including `val`/`var` initializers, assignment RHS, `if`/`when` conditions and branches, elvis (`?:`) RHS, and `try`/`catch` blocks — instead of only top-level statements. Previously, `while (true) { val n = suspendCall() }` was incorrectly flagged even though the loop suspends on every iteration. (#66)
- **CANCEL_004 false positive on the recommended `withContext(NonCancellable)` pattern** — `SuspendInFinallyChecker` now recognizes a resolved reference to `kotlinx.coroutines.NonCancellable` (via `FirResolvedQualifier.classId`, matching the precedent established in `UnstructuredLaunchChecker.isGlobalScope`), whether written as a bare imported name, fully qualified (`kotlinx.coroutines.NonCancellable`), or combined via `+` (e.g. `NonCancellable + Dispatchers.IO`). Previously, the check could never pass — even the exact pattern the diagnostic message recommends was flagged. (#65)

### Changed

- **Deliberate tightening (#65)** — a user-defined property or variable merely *named* `NonCancellable` no longer suppresses `CANCEL_004`; only a reference that resolves to `kotlinx.coroutines.NonCancellable`'s `ClassId` does. The previous check matched on the bare identifier name only, which was a false negative.

---

## [1.1.0] — 2026-06-27

### Fixed

- **CANCEL_003 false positive on direct rethrow** — `CancellationExceptionSwallowed` (Detekt rule + IntelliJ inspection) no longer fires when a `catch(t: Throwable)` or `catch(e: Exception)` block rethrows the caught parameter unconditionally (`throw t` / `throw e`). `CancellationException` always propagates in this pattern; the previous text-based escape check only recognized explicit `CancellationException` mentions.

### Changed

- Extended IDE compatibility upper bound: `untilBuild` raised from `261.*` to `262.*` so the plugin installs on IntelliJ Platform build 262 IDEs. Compilation target remains 2026.1 (build 261); Marketplace only requires `untilBuild >= sinceBuild`.

---

## [1.0.1] — 2026-06-23

### Fixed

- Kotlin 2.4.0 binary incompatibility in the compiler plugin caused by KT-83341 (`FirExtensionRegistrarAdapter.Companion` no longer extends `ProjectExtensionDescriptor`). The plugin is now compiled and published against Kotlin 2.4.0.
- Added `@OptIn(CompilerConfiguration.Internals::class)` in `ScoroutinesCallCheckerExtension` and `PluginConfigurationInteropOptionsTest` to satisfy the new opt-in requirement introduced in Kotlin 2.4.0.

### Changed

- Bumped Kotlin from `2.3.20` to `2.4.0` in the version catalog (`gradle/libs.versions.toml`).
- Functional test scratch project template now derives `kotlin` and `kotlinx-coroutines-core` versions from system properties injected by Gradle (`compiler/build.gradle.kts`) instead of hardcoded literals.
- Added `CatalogVersionConsistencyTest` to detect version drift between the catalog and functional test template — prevents silent reintroduction of the KT-83341 ABI crash.
- Updated comment on `kotlin-stdlib:2.0.21` force pin in `lint-rules/build.gradle.kts` to document the 2.4.0 catalog bump and Lint 31.4.0 constraint.

---

## [1.0.0] — 2026-06-04

### Added

- **COMPOSE_002** `RememberScopeForInit` — Lint, IntelliJ + LaunchedEffect quick-fix
- **COMPOSE_003** `SideEffectInComposable` — Lint
- **TEST_005** `HardcodedDispatcherInClass` — Detekt, IntelliJ
- **TEST_006** `CoroutineNotCompletedInTest` — IntelliJ
- **FLOW_009** `FlatMapOperatorChoice` — IntelliJ (info guidance)
- **FLOW_011** `SharedFlowForOneshotEvents` — Detekt, IntelliJ + Channel quick-fix
- **INTEROP_003** `ChannelFlowVsCallbackFlow` — Detekt, IntelliJ
- **INTEROP_004** `BlockingFutureGet` — Detekt, Lint, IntelliJ + await quick-fix
- **DEBUG_001** `MissingCoroutineName` — Detekt (opt-in, inactive by default)
- IntelliJ **Flow Chain Analyzer** intention (`AnalyzeFlowChainIntention`)
- Gradle **`useSpringBackendProfile()`** + `spring-backend-detekt.yml`
- Docs: platform guides, migration guide v0.7→v1.0, **51** entries in `rule-codes.yml`
- **COMPOSE_001** quick-fix: `collectAsStateWithLifecycle`
- BEST_PRACTICES §§1.5, 8.3–8.5, 6.5–6.6, 9.10–9.11, 10.3–10.4, 14.1

## [0.9.0] — 2026-06-04

### Changed

- Bumped **kotlinx-coroutines** (core + test) from **1.10.2** to **1.11.0** in the version catalog (`gradle/libs.versions.toml`).

### Added

- **CONCUR_001** `SynchronizedInCoroutine` — Detekt, Lint, IntelliJ
- **CONCUR_002** `SharedMutableStateInCoroutine` — Detekt (default info)
- **CONCUR_004** `RedundantWithContext` — Detekt (inactive by default), IntelliJ
- **FLOW_006** `StateInWithEagerlyStrategy` — Detekt, Lint, IntelliJ
- **FLOW_007** `LaunchInWithUnstructuredScope` — Lint, IntelliJ
- **FLOW_008** `SideEffectInMapOperator` — Detekt (inactive by default), IntelliJ
- **KMP_002** `RunBlockingInCommonMain` — Detekt, Lint
- **KMP_003** `MainScopeWithoutCancel` — Detekt
- **BACKEND_001** `BlockingCallInCoroutineBackend` — Detekt
- **BACKEND_002** `ThreadLocalNotPropagated` — Detekt (MDC classpath gate)
- Gradle: `useKtorBackendProfile()`, `baseline { }` DSL, `generateCoroutinesBaseline` task (MVP)
- Gradle: HTML report **Suggested Learning Path**; `ktor-backend-detekt.yml` preset
- `docs/rule-codes.yml`: 10 new entries with `learning_path` metadata

## [0.8.0] — 2026-05-11

### Added

- **INTEROP_001** `SuspendCoroutineWithoutCancellation` — Compiler (FIR), Detekt, IntelliJ: detects `suspendCoroutine` usage which does not support coroutine cancellation. Use `suspendCancellableCoroutine` instead.
- **INTEROP_002** `CallbackFlowWithoutAwaitClose` — Compiler (FIR), Detekt, IntelliJ: detects `callbackFlow { }` without `awaitClose { }`, which causes `IllegalStateException` at runtime (kotlinx-coroutines >= 1.6) and leaks listeners.
- **FLOW_010** `MutableFlowExposed` — Detekt, IntelliJ: detects `MutableStateFlow`/`MutableSharedFlow` exposed as public. Use backing property with `asStateFlow()`/`asSharedFlow()`.
- **FLOW_005** `MissingCatchInFlow` — Detekt, Android Lint, IntelliJ: detects Flow chains missing a `.catch {}` operator before the terminal operator.
- **CONCUR_003** `SequentialAsyncAwait` — Detekt, IntelliJ: detects `async { }.await()` patterns that are equivalent to `withContext` but create unnecessary overhead without parallelism.
- **TEST_004** `RunBlockingInsteadOfRunTest` — Detekt, Android Lint, IntelliJ: detects `runBlocking` in test functions. Use `runTest` from `kotlinx-coroutines-test` for virtual time control.
- **COMPOSE_001** `CollectAsStateWithoutLifecycle` — Android Lint, IntelliJ: detects `collectAsState()` in Composables; use `collectAsStateWithLifecycle()` for lifecycle-aware collection.
- **KMP_001** `DispatchersIOInCommonMain` — Detekt, Android Lint: detects `Dispatchers.IO` usage in `commonMain` source sets, which crashes on iOS/JS.
- Annotations: `@IoDispatcher`, `@MainDispatcher`, `@DefaultDispatcher` qualifier annotations in `:annotations` module.
- Gradle plugin: `useAndroidComposeProfile()` and `useKmpCommonProfile()` extension functions.
- Version catalog: `kotlinx-coroutines-test` and `lifecycle-runtime-compose` library coordinates.
- `docs/BEST_PRACTICES_COROUTINES.md`: new sections §6.4, §9.5, §9.6, §10 (Interoperability), §11 (Kotlin Multiplatform).
- `sample-detekt`: seven new fixture files covering all six Detekt-backed rules from this iteration.

## [0.7.1] — 2026-05-07

### Fixed — Compiler

- **`UnstructuredLaunchChecker`** — multiple false-positive cases for `[SCOPE_003]`:
  - `kotlinx.coroutines` package gating: `launch` / `async` are now matched only when resolved to `kotlinx.coroutines.launch` / `kotlinx.coroutines.async`. Other functions named `launch` (e.g. `androidx.activity.result.ActivityResultLauncher.launch`) are no longer flagged.
  - **Compose UI** `androidx.compose.ui.Modifier.Node.coroutineScope` is now recognized as a structured scope. Launches inside `onAttach()` / other node callbacks no longer trigger `[SCOPE_003]`.
  - **Decompose / Essenty** `com.arkivanov.essenty.lifecycle.coroutines.coroutineScope()` (extension on `LifecycleOwner`) is now treated like `rememberCoroutineScope()` — both as a direct call and when stored in a local `val`.
  - **MVIKotlin** `CoroutineBootstrapper.scope` and `CoroutineExecutor.scope` are now recognized. The checker walks the dispatch-receiver type's super-type chain so inherited (fake-override) accesses from user subclasses are also detected.

## [0.7.0] — 2026-04-07

### Changed — Compiler

- **Kotlin 2.3.20** — `libs.versions.toml` bumped from `2.3.0` to `2.3.20`; functional test updated to compile against the new toolchain.
- **FIR API migration** — all compiler checkers adapted to breaking API changes introduced in Kotlin 2.3.20:
  - `ConeKotlinType.toClassSymbol` (removed) replaced with `(type as? ConeClassLikeType)?.lookupTag?.classId` across `CancellationExceptionSubclassChecker`, `CancellationExceptionSwallowedChecker`, `RunBlockingInSuspendChecker`, and `UnusedDeferredChecker`.
  - `context.containingDeclarations` now returns `List<FirBasedSymbol<*>>`; `.fir` access annotated with `@OptIn(SymbolInternals::class)` added where needed.
  - `FirSimpleFunction` references updated to `FirNamedFunction` (declarations package) where the compiler requires the concrete type.
  - `LoopWithoutYieldChecker` — minor call-site adjustment for 2.3.20 API shape.

### Fixed — Lint rules

- **`CoroutineLintUtils`** — `UParenthesizedExpression.expression` and `UQualifiedReferenceExpression.selector` usages updated to non-null access following UAST nullable-to-non-null promotions in the new toolchain.
- **`ChannelNotClosedDetector`** / **`LifecycleAwareFlowCollectionDetector`** — minor utility call updates for compatibility.

---

## [0.6.1] — 2026-03-22

### Fixed — Compiler

- **`UnstructuredLaunchChecker`** — local variables initialized from framework scope functions (e.g. `rememberCoroutineScope()`) are now recognized as structured scopes and no longer flagged as unstructured launches.

### Fixed — IntelliJ plugin

- **`CoroutineInspectionBase`** — all inspections now honor `@Suppress("RuleName")` on the flagged element and `@file:Suppress` at the file level, eliminating false positives in intentionally suppressed code.
- **`GlobalScopeInspection`** — `getShortName()` override added to align the runtime ID with the registered inspection ID, fixing suppression not working for this rule.
- **`CoroutinePsiUtils`** — new PSI utilities to detect local variables initialized from framework scope functions.

### Fixed — Lint rules

- **`CoroutineLintUtils`** — parenthesized receivers are now unwrapped before analysis; PSI fallback added to detect call- and name-based framework scopes (e.g. `rememberCoroutineScope()`); new helper traces local variable initializers for accurate scope detection.
- **`UnstructuredLaunchDetector`** — inline `CoroutineScope` construction detection improved; new test coverage with a Compose runtime stub verifying true-positive and false-positive guard cases.

---

## [0.6.0] — 2026-03-19

### Added — Gradle plugin

- **`structuredCoroutinesReport` task** — new `@CacheableTask` (group `reporting`) that generates an HTML and a plain-text report of the active compiler-plugin configuration. Reports are written to `build/reports/structured-coroutines/` and list all 12 rule codes with their configured severity and a direct link to the relevant section of the best-practices guide.
- **`reportOutputDir`** and **`reportFormat`** (`"html"` | `"text"` | `"all"`) extension properties with sensible defaults.
- **[`docs/CI_INTEGRATION.md`](docs/CI_INTEGRATION.md)** — full GitHub Actions workflow reference covering SARIF upload, artifact archiving, and PR comment automation.

### Added — IntelliJ plugin

- **"Scan Project for Coroutine Issues" action** — available in the **Analyze** menu and as a toolbar button in the Structured Coroutines tool window. Runs all 13 inspections across every Kotlin source file in a background thread, reports real-time progress per file, and populates the tool window with aggregated findings.
- **`StructuredCoroutinesInspectionRunner`** — singleton engine used by the scan action. Uses `StructuredCoroutinesInspectionProvider` as the single source of truth (new inspections are automatically included), filters out `build/` and generated-code directories, and wraps all PSI access in `ReadAction.compute` for thread safety.
- **`CoroutinesImportFilter`** (IntelliJ) — fast import-based guard that short-circuits all 13 inspections when a file does not import `kotlinx.coroutines`, eliminating false positives from name collisions with non-coroutines APIs (e.g. `ActivityScenario.launch`, custom `async {}`).

### Added — Detekt

- **`CoroutinesImportFilter`** (Detekt) — same guard applied to all 19 Detekt rules; files without a `kotlinx.coroutines` import are skipped before any analysis runs.

### Fixed

- **`SuspendInFinallyInspection`** — replaced the brittle hard-coded `nonSuspendCalls` blocklist (`println`, `let`, `run`, …) with a proper delegation to `CoroutinePsiUtils.isSuspendCall`, which uses IntelliJ's type-resolution pipeline.
- **`ScopeAnalyzer`** — `findScopeDeclarationByName` now resolves `@StructuredScope`-annotated scopes injected via primary constructor parameters.
- **`sample-detekt`** — corrected `consumeEach` import path in `ConsumeEachMultipleConsumersExample.kt`.

### Changed

- Plugin and project version bumped to **0.6.0**.

---

## [0.5.0] — 2026-03-09

### Added — IntelliJ plugin

- **Tool window "What to do"** — the Structured Coroutines tool window now shows a short actionable summary and an inline "See guide →" link for every finding. Implemented via a new `InspectionGuideRegistry` that maps all 15 inspections to a `GuideEntry` (`whatToDo` text + `guideUrl`).
- **`WithTimeoutScopeCancellationInspection`** — detects `withTimeout` calls outside a `try/catch` that handles `TimeoutCancellationException`; mirrors the new Detekt rule.
- **`ReplaceWithTimeoutOrNullQuickFix`** — one-click replacement of `withTimeout` with `withTimeoutOrNull`.
- **Extended `AsyncWithoutAwait` description** — now cites §5.3 EXCEPT_003 to explain that exceptions inside `async` are deferred until `await()` and are not propagated to `CoroutineExceptionHandler`.

### Added — Detekt

- **`WithTimeoutScopeCancellationRule`** (`CANCEL_006` §4.6, severity `Warning`) — heuristic that flags `withTimeout` not wrapped in a try/catch covering `TimeoutCancellationException`, `CancellationException`, `Exception`, or `Throwable`. Suppress with `@Suppress("WithTimeoutScopeCancellation")` when scope cancellation is intentional.

### Added — Documentation

- **`docs/DECISION_GUIDE.md`** — 10 decision sections with tables, trees, and code examples covering: `launch` vs `async`, which scope to use, `viewModelScope` vs `lifecycleScope`, `runTest` vs `runBlocking`, dispatcher selection, error handling, `cancel()` vs `cancelChildren()`, loops, `withTimeout` vs `withTimeoutOrNull`, and cold vs hot Flow.
- **`kotlin-coroutines-skill` v2.0.0** — 13 new reference files covering §§1.4, 3.2, 3.5, 4.2, 4.6–4.7, 5.3, 6.3, 8.2, 9.1–9.4. `SKILL.md` triage table extended to 34 entries; `SYSTEM_PROMPT.md` updated with strict rules for all new practices; `CONFIG.json` version → `2.0.0`, `referenceIndex` → 32 files.

### Fixed

- **IDE compatibility** — extended support for IntelliJ builds `253.*` (Android Studio / IntelliJ AI 253.x).
- **`plugin.xml`** — `LoopWithoutYieldInspection` `implementationClass` corrected.

---

## [0.4.0] — 2026-02-26

### Added — New rules (all layers)

| Rule | Code | § | Detekt | Lint | IDE |
|------|------|---|:------:|:----:|:---:|
| ChannelNotClosed | CHANNEL_001 | 7.1 | ✅ | ✅ | — |
| ConsumeEachMultipleConsumers | CHANNEL_002 | 7.2 | ✅ | ✅ | — |
| LoopWithoutYield | CANCEL_001 | 4.1 | existing | existing | ✅ quick fix |
| FlowBlockingCall | FLOW_001 | 9.1 | ✅ | ✅ | — |
| LifecycleAwareFlowCollection | ARCH_002 | 8.2 | — | ✅ | ✅ |

- **`ChannelNotClosedRule` / `ChannelNotClosedDetector`** — detects manual `Channel()` creation without a `close()` call; recommends `produce { }`.
- **`ConsumeEachMultipleConsumersRule` / `ConsumeEachMultipleConsumersDetector`** — detects `consumeEach` on the same channel from multiple coroutines; recommends `for (value in channel)` for fan-out.
- **`LoopWithoutYieldChecker`** (Compiler, FIR) — `LOOP_WITHOUT_YIELD` warning for `while`/`do-while` in suspend functions without a cooperation point (`yield`, `ensureActive`, `delay`). EN/ES messages; configurable via `structuredCoroutines { loopWithoutYield = ... }`.
- **`LoopWithoutYieldInspection`** (IDE) — mirrors the compiler checker; quick fixes insert `ensureActive()`, `currentCoroutineContext().ensureActive()`, `yield()`, or `delay(0)` at the start of the loop body.
- **`FlowBlockingCallRule` / `FlowBlockingCallDetector`** — detects `Thread.sleep`, synchronous I/O, JDBC, and similar blocking calls inside `flow { }`.
- **`LifecycleAwareFlowCollectionInspection` / `LifecycleAwareFlowCollectionDetector`** — detects Flow collection (`collect`, `collectLatest`) in `lifecycleScope.launch` without `repeatOnLifecycle` or `flowWithLifecycle` inside a `LifecycleOwner`.

### Added — IDE

- **`ConvertToRunTestIntention`** — intention available when the cursor is inside `runBlocking { }` containing `delay()`; replaces it with `runTest` for virtual-time test execution.
- **`ChangeSuperclassToExceptionQuickFix`** — replaces `CancellationException` superclass with `Exception` in domain error classes (CANCEL_005, §4.2).
- **`ScopeReuseAfterCancelInspection`** messages reinforced — description and error text explicitly guide the developer to apply `ReplaceCancelWithCancelChildrenQuickFix`.

### Fixed

- **SCOPE_002 (UnusedDeferred / AsyncWithoutAwait)** — `Deferred` is no longer reported as unused when passed to `awaitAll` (e.g. `deferredList.awaitAll()`).
- **RUNBLOCK_001 (RedundantLaunchInCoroutineScope)** — the single `launch` inside a `forEach`/`for`/`while` loop is no longer reported as redundant (the scope correctly waits for all iterations).

---

## [0.3.0] — 2026-02-17

### Added — Rule codes and documentation links

- Every diagnostic across all four layers (Compiler, Detekt, Lint, IDE) now includes a **rule code** (`SCOPE_001`, `CANCEL_003`, etc.) and a **direct link** to the relevant anchor in `BEST_PRACTICES_COROUTINES.md`. Developers can identify a rule and open its documentation in one click.
- `docs/rule-codes.yml` — machine-readable registry of all rule codes, titles, sections, and suppression IDs.
- `docs/SUPPRESSING_RULES.md` — unified suppression IDs usable across all tools (`@Suppress`, `// noinspection`, `baseline.xml`).

### Added — Gradle plugin

- **Configuration profiles** — `useStrictProfile()`, `useGradualProfile()`, `useRelaxedProfile()` presets that set severity levels for all rules in one call.
- **`excludeSourceSets(vararg names)`** and **`excludeProjects(vararg names)`** — skip the plugin for legacy modules without disabling it project-wide.
- `docs/GRADUAL_ADOPTION.md` — step-by-step migration guide (relaxed → gradual → strict), exclusion examples, and suppression best practices.

### Added — Detekt

- New and optimized rules aligned with the Tool Implementation Matrix in `BEST_PRACTICES_COROUTINES.md`.
- Rule descriptions standardized with `[CODE]` prefix and doc link format.

### Changed

- Rule sync across Compiler, Detekt, and Android Lint — consistent naming, codes, and suppression IDs.

---

## [0.2.0] — 2026-02-08

### Added — IntelliJ plugin

- **Structured Coroutines tool window** — project panel listing all active inspection findings with severity, file, and line information. Supports double-click navigation to the source location.
- IDE compatibility extended to **IntelliJ IDEA 2024.3–2025.x** (builds 243–252).

### Added — Kotlin Coroutines Agent Skill

- **`kotlin-coroutines-skill` v1.0.0** — AI/agent guidance system with 19 reference documents, a system prompt, and a triage playbook covering structured concurrency, scopes, Dispatchers, cancellation, exception handling, and testing.

### Added — Samples and tooling

- Compilation sample project (`:sample`) with intentional violations and a `validateSample` Gradle task to assert expected compiler errors.
- `pluginCheckTask` and unified project-version propagation in the Gradle plugin.

### Fixed

- Android Lint rules publish configuration.

---

## [0.1.0] — 2026-02-01

### Added — Initial release

**Compiler plugin (`:compiler`)**
- K2/FIR compiler plugin with **12 rules** enforced at compile time via `FirSimpleFunctionChecker` and `FirCallChecker`.
- Configurable severity per rule (error / warning / none) via the `structuredCoroutines {}` Gradle DSL.
- EN/ES message bundles; locale configurable via JVM args.

| Rule | Code | § |
|------|------|---|
| GlobalScope in production | SCOPE_001 | 1.1 |
| async without await | SCOPE_002 | 1.2 |
| Breaking structured concurrency (launch) | SCOPE_003 | 1.3 |
| Breaking structured concurrency (inline scope) | SCOPE_003 | 1.3 |
| Redundant launch in coroutineScope | RUNBLOCK_001 | 2.1 |
| runBlocking in suspend functions | RUNBLOCK_002 | 2.2 |
| Dispatchers.Unconfined abuse | DISPATCH_003 | 3.3 |
| Job() as coroutine context | DISPATCH_004 | 3.4 |
| Loop without yield | CANCEL_001 | 4.1 |
| Swallowing CancellationException | CANCEL_003 | 4.3 |
| Suspendable cleanup without NonCancellable | CANCEL_004 | 4.4 |
| CancellationException subclass for domain errors | EXCEPT_002 | 5.2 |

**Detekt rules (`:detekt-rules`)**
- **18 rules** covering scopes, dispatchers, cancellation, exception handling, channels, and Flow.
- Each rule includes a `[CODE]` prefix in its description and a link to the best-practices guide.

**Android Lint rules (`:lint-rules`)**
- **21 rules** targeting the same anti-patterns as Detekt; includes automated quick fixes for the most common issues.
- 4 Android-specific rules (e.g. lifecycle-aware collection).

**IntelliJ / Android Studio plugin (`:intellij-plugin`)**
- **11 inspections** with real-time feedback; **9 quick fixes** for automatic corrections; **5 intentions** for refactoring; **2 gutter icon providers**.
- Full K2 compiler mode support.
- Compatible with IntelliJ IDEA 2024.3+ and Android Studio Meerkat+.

**Gradle plugin (`:gradle-plugin`)**
- `structuredCoroutines {}` DSL extension to configure rule severity.
- Applied automatically alongside the Kotlin compiler plugin.

**Annotations (`:annotations`)**
- `@StructuredScope` — marks a `CoroutineScope` as the intended structured scope for a component; used by compiler and IDE inspections.
- Kotlin Multiplatform (JVM, Android, iOS, JS, Linux).

**Documentation**
- `docs/BEST_PRACTICES_COROUTINES.md` — canonical best-practices guide (~55 KB) covering 9 sections and 30+ practices with code examples and a Tool Implementation Matrix.

---

[0.8.0]: https://github.com/santimattius/structured-coroutines/compare/0.7.0...0.8.0
[0.7.0]: https://github.com/santimattius/structured-coroutines/compare/0.6.1...0.7.0
[0.6.1]: https://github.com/santimattius/structured-coroutines/compare/0.6.0...0.6.1
[0.6.0]: https://github.com/santimattius/structured-coroutines/compare/0.5.0...0.6.0
[0.5.0]: https://github.com/santimattius/structured-coroutines/compare/0.4.0...0.5.0
[0.4.0]: https://github.com/santimattius/structured-coroutines/compare/0.3.0...0.4.0
[0.3.0]: https://github.com/santimattius/structured-coroutines/compare/0.2.0...0.3.0
[0.2.0]: https://github.com/santimattius/structured-coroutines/compare/0.1.0...0.2.0
[0.1.0]: https://github.com/santimattius/structured-coroutines/releases/tag/0.1.0
