# What ktlint can check from the coroutine guide

This inventory includes all 60 codes in the [Coroutine Best Practices guide](../docs/BEST_PRACTICES_COROUTINES.md). It tracks **ktlint 2.0** only. ktlint sees the syntax of a file; it does not resolve symbols or types, follow calls across files, or know a project's Gradle source-set graph. A rule marked **Partial** checks only the case described, not the entire guideline.

**Coverage:** 4 direct syntax patterns, 30 partial checks enabled by default, 1 opt-in partial check, and 25 codes not verifiable by ktlint alone.

## Direct syntax patterns

| Code | ktlint status | Visible pattern |
| --- | --- | --- |
| `SCOPE_001` | Implemented | `structured-coroutines:global-scope-usage`: explicit import, alias or qualified `GlobalScope` receiver on `launch` and `async`. |
| `DISPATCH_003` | Implemented | `structured-coroutines:dispatchers-unconfined`: explicit or qualified `Dispatchers.Unconfined` and direct imports of that property. The rule does not infer production intent. |
| `DISPATCH_004` | Implemented | `structured-coroutines:job-in-builder-context`: direct `Job()` in the positional context or `context =` argument to `launch`, `async`, or `withContext`. |
| `EXCEPT_001` | Implemented | `structured-coroutines:job-in-builder-context`: the same context check with `SupervisorJob()`. Composed and indirect job contexts are not checked. |

## Patterns that support partial checks

| Code | ktlint status | Checked local pattern |
| --- | --- | --- |
| `SCOPE_002` | Partial | `structured-coroutines:discarded-async`: a directly discarded, identifiable `async` call in a named function block. No `Deferred` escape or control-flow analysis. |
| `SCOPE_003` | Partial | `structured-coroutines:inline-coroutine-scope`: explicit `CoroutineScope(...)` immediately used as the receiver of a recognized `launch` or `async`. No analysis of scope bindings. |
| `CONCUR_003` | Partial | `structured-coroutines:sequential-async-await`: immediate `async { … }.await()`; not dependency analysis between separate tasks. |
| `RUNBLOCK_001` | Partial | `structured-coroutines:redundant-launch-in-coroutine-scope`: a sole directly invoked `launch` inside an explicit `coroutineScope` lambda. |
| `RUNBLOCK_002` | Partial | `structured-coroutines:run-blocking-in-suspend`: direct `runBlocking` in the body of a named suspend function, excluding nested lambdas or other declarations. |
| `DISPATCH_001` | Partial | `structured-coroutines:blocking-on-wrong-dispatcher`: explicitly identifiable Java `Thread.sleep` directly in `withContext` using known `Dispatchers.Main` or `Default`. No inferred dispatchers or blocking calls. |
| `CONCUR_004` | Partial | `structured-coroutines:redundant-with-context`: a direct nested `withContext` using the same explicitly identifiable standard dispatcher. No inferred binding, composed context, or indirect nesting. |
| `CANCEL_001` | Partial | `structured-coroutines:non-cooperative-loop`: an empty `while (true)` directly in a named suspend body. No analysis of computation cost, general loops, or suspension paths. |
| `CANCEL_002` | Partial | `structured-coroutines:non-cooperative-loop`: a direct `while (true)` in a named suspend body whose only operation is recognizable `Thread.sleep`. No general polling or periodic scheduling analysis. |
| `CANCEL_003` | Partial | `structured-coroutines:empty-cancellation-catch`: an empty catch (including comments) of an explicitly identifiable `CancellationException`. No all-path or non-empty catch analysis. |
| `CANCEL_004` | Partial | `structured-coroutines:suspend-cleanup-without-non-cancellable`: a direct `delay` or `yield` in the `finally` block of a direct `try` statement in a named suspend function. No inferred suspend calls or nested control flow. |
| `CANCEL_005` | Partial | `structured-coroutines:reuse-cancelled-scope`: adjacent `cancel` and `launch` or `async` calls on the same explicitly typed `CoroutineScope` parameter. No aliases, intervening statements, or cross-function analysis. |
| `EXCEPT_002` | Partial | `structured-coroutines:cancellation-exception-subclass`: direct inheritance from an explicitly identifiable Kotlin, kotlinx.coroutines or Java `CancellationException`. No transitive ancestry or typealias expansion. |
| `EXCEPT_004` | Partial | `structured-coroutines:misplaced-coroutine-catch`: a local immutable async child immediately followed by an inner `try` that only awaits that child and an explicit empty general catch. No indirect child, non-empty catch, or join analysis. |
| `TEST_001` | Partial | `structured-coroutines:real-delay-in-test`: a direct, explicitly identifiable `delay` in default-context `runBlocking` under a recognized test annotation. Reports the delay itself, while TEST_004 reports the wrapper. |
| `TEST_004` | Partial | `structured-coroutines:run-blocking-instead-of-run-test`: a direct `runBlocking` call in a known Kotlin Test, JUnit 4 or JUnit Jupiter `@Test` function body. No nested or indirect calls. |
| `CHANNEL_001` | Partial | `structured-coroutines:fresh-channel-drain`: empty exhaustive iteration immediately after creating an unescaped local default `Channel`, with no opportunity for a producer or close. No general channel-lifecycle analysis. |
| `CHANNEL_002` | Partial | `structured-coroutines:competing-consume-each`: sibling plain launches in `coroutineScope` that directly consume the same explicitly typed channel parameter. No alias or cross-file consumer tracking. |
| `CONCUR_001` | Partial | `structured-coroutines:synchronized-in-suspend`: explicit `kotlin.synchronized` in a named suspend function body. No inferred suspend lambdas or default-import resolution. |
| `CONCUR_002` | Partial | `structured-coroutines:sibling-dispatchers-race`: two adjacent plain `launch(Dispatchers.Default)` bodies each incrementing the same immediately preceding local counter. No transitive aliasing, lock analysis or scheduler inference. |
| `ARCH_002` | Partial | `structured-coroutines:direct-lifecycle-collection`: sole direct Flow parameter collection inside `lifecycleScope.launch` in a function on a known Android activity or fragment. No inferred Flow type or lifecycle execution tracking. |
| `COMPOSE_001` | Partial | `structured-coroutines:android-collect-as-state`: direct `collectAsState` on an explicit Flow parameter in a named `@Composable` on a known Android activity or fragment, excluding known previews. No build source-set inference. |
| `COMPOSE_002` | Partial | `structured-coroutines:remembered-scope-init`: a recognized `launch` directly in a named `@Composable` on an inline or immediately preceding `rememberCoroutineScope`. Event callbacks and nested effects are not checked. |
| `COMPOSE_003` | Partial | `structured-coroutines:direct-composable-side-effect`: direct Android `Log` calls in a named `@Composable` block body. No arbitrary side-effect inference or nested callbacks. |
| `FLOW_001` | Partial | `structured-coroutines:blocking-call-in-flow`: an explicitly identifiable Java `Thread.sleep` directly in a `flow` lambda. No transitive blocking or dispatcher analysis. |
| `FLOW_006` | Partial | `structured-coroutines:eager-state-in`: `stateIn` on a direct `flow` or `flowOf` with an explicitly imported `lifecycleScope` or `viewModelScope` and explicit `SharingStarted.Eagerly`. No inference for scopes or Flow receivers. |
| `FLOW_007` | Partial | `structured-coroutines:unstructured-launch-in`: a recognized `flow` or `flowOf` followed by `launchIn` with explicit `GlobalScope` or an inline `CoroutineScope(...)`. No inferred Flow types or lifecycle ownership. |
| `FLOW_008` | Partial (opt-in) | `structured-coroutines:side-effect-in-flow-map`: direct Android `Log` calls before the result of `flowOf(...).map { … }`. No arbitrary side-effect inference. |
| `FLOW_010` | Partial | `structured-coroutines:public-mutable-flow`: a public property with an explicit mutable flow type or direct factory initializer without a read-only declared type. No factory inference or primary constructor properties. |
| `INTEROP_002` | Partial | `structured-coroutines:open-callback-flow`: explicit `callbackFlow` directly returning with an empty body or only `trySend` of a literal. No listener or all-path cleanup analysis. |
| `INTEROP_004` | Partial | `structured-coroutines:blocking-future-get`: a direct no-argument `get()` on a parameter explicitly typed as Java `Future` or `CompletableFuture` in a named suspend body. No local inference, other implementations, or nested calls. |

## Not verifiable by ktlint alone

These are guide entries, not lint findings. Implementing one requires evidence not guaranteed by syntax alone or a narrower, explicitly defined policy.

| Code | Missing evidence |
| --- | --- |
| `DISPATCH_002` | Effective dispatcher and transitive main-safety. |
| `CANCEL_007` | Resource ownership and cleanup on every asynchronous exit path. |
| `TEST_002` | Ownership and controllability of work started outside the test scope. |
| `TEST_003` | Main replacement through fixtures, extensions and test configuration. |
| `TEST_006` | Scheduler ownership and the ordering of work relative to assertions. |
| `KMP_001` | Actual Gradle source-set membership and target availability. |
| `KMP_002` | Actual Gradle source-set membership, including common test sources. |
| `SCOPE_004` | Whether failures should cancel siblings or be handled independently. |
| `DISPATCH_005` | Project dispatcher-injection policy and how a call is tested. |
| `EXCEPT_003` | Intended exception handling and child-failure propagation. |
| `ARCH_001` | Module boundaries and architectural ownership; the guide contains several recommendations under this code. |
| `FLOW_002` | Whether consumers need cold execution, shared state or a stream of events. |
| `FLOW_003` | Whether cancelling previous work is acceptable for the operation. |
| `FLOW_004` | Required replay, capacity and backpressure behavior. |
| `FLOW_009` | Desired concurrency, cancellation and output ordering. |
| `FLOW_011` | Expected delivery semantics for one-shot events. |
| `INTEROP_003` | Whether the producer wraps an external listener or emits its own channel values. |
| `BACKEND_001` | The DISPATCH_001 check covers explicit Main/Default with Thread.sleep. The backend guideline also needs effective dispatcher, backend scope and transitive blocking evidence; no independent duplicate finding. |
| `BACKEND_002` | Effective MDC or ThreadLocal propagation depends on inherited context elements, instrumentation and the runtime backend. No visible MDCContext is not proof of loss. |
| `CANCEL_006` | A caller may intentionally propagate or handle the deadline. A missing local handler does not establish unwanted parent or sibling cancellation. |
| `TEST_005` | Detecting a literal does not distinguish production policy, a platform adapter or a test fixture. Constructor defaults are permitted; reliable enforcement needs a configured source scope and injection policy. |
| `KMP_003` | A MainScope may be closed by a delegate, owner or helper. File syntax cannot prove lifecycle invocation, cross-file cancellation or KMP scope. |
| `FLOW_005` | Caller-owned failure handling may be deliberate, and test-source membership is not known from a single file. The absence of a local catch is not proof of an unhandled failure. |
| `INTEROP_001` | suspendCoroutine does not establish that a callback is asynchronous or that its registration is owned and cancellable. Inline callbacks and deliberately non-cancellable completion are valid. |
| `DEBUG_001` | A coroutine can inherit CoroutineName. Requiring an inline name or defining non-trivial work is an explicit project policy, not a missing-name check. |
