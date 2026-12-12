# Kotlin toolchain upgrade
Base: `origin/main`; implementation branch: `build/isolate-stable-detekt`.
Keep the Detekt split independently verifiable before changing the root Kotlin version.

## Specs
- S1: “Necesitamos actualizar a la ultima version soportada de kotlin pero tenemos algunas dependencias como detekt no lo permite, tenemos issue cargado y un PR abierto. Evalua la mejor alternativa para lograr la actualizacion”
- S2: “bien vayamos con ese plan”
- S3: “Probar Kotlin 2.4.21 con el stack alineado”
- S4: “ajustemos lo que haga falta” / “Fijar la próxima versión ahora” / “2.0.0 — marcar el cambio incompatible”
- S5: “Mantener la gracia en 2.0.0 (recomendado)” / “No mezclar el upgrade de Kotlin con un cambio de severidades. Anunciar 2.1.0 como la versión que activará el modo estricto.”

## Tasks
- T1 (S1–S2) — Isolate stable Detekt rules and sample; preserve publication and consumer behavior. Risk: item 5; commit `280d98a`; Detekt-specific gates passed; broad `testAll` probe awaits IntelliJ IDEA 2026.1 availability.
- T2 (S1–S2) — Kotlin 2.5.0 prototype retained uncommitted; deferred after user selected the supported alignment candidate.
- T4 (S1–S3) — Kotlin 2.4.21, AGP 9.3.1 and Gradle 9.7.0 candidate over `280d98a`, reusing FIR migration. Risk: items 3 and 5; verified, commit pending.
- T3 (S1–S3) — Verify supported toolchain and production consumers/targets; keep Detekt 2 and Lint upgrades separate. Inline; Risk: item 5; commit pending.

- T5 (S4–S5) — Set the next toolkit coordinate to 2.0.0 in PR #195; independently versioned artifacts stay untouched. Keep severity grace in 2.0.0 and announce 2.1.0 as the enforcing release. Risk: items 3 and 5; commit pending.

## Log
- L1: “Necesitamos actualizar a la ultima version soportada de kotlin pero tenemos algunas dependencias como detekt no lo permite, tenemos issue cargado y un PR abierto. Evalua la mejor alternativa para lograr la actualizacion”
- L2: “bien vayamos con ese plan”
- L3: Accepted sequence: isolate Detekt 1.23.8 with root still on 2.4.0; verify local Maven consumer, sample reports and type resolution; examine 2.5.0, keeping #105 and #184 separate and reusing FIR work for #183 without merging #98 as-is.
- L4: Baseline RED: included build task missing. Root sample on JDK 25 fails on both baseline and candidate; corrected CI runs the standalone Detekt build on JDK 17. Observed 202 passing Detekt tests, both reports, and a clean external-GAV consumer in isolated Maven Local.
- L5: Root Maven Local and Central dry runs include Detekt; Central also includes signing, with matching default and explicit enable graphs. Generated POM matches 15 fields. No upload. Aggregate `testAll` dry run was blocked by uncached IntelliJ IDEA 2026.1 in offline scratch; native review subsequently approved and acknowledged (`review-4635f2d1a079b0d5`); change committed as `280d98a`.
- L6: 2.5.0 FIR APIs verified upstream; prototype carries the two named-function checker changes and the sourceless warning migration. Pin-only probe stopped in Gradle configuration because the Kotlin JVM 2.5.0 plugin marker was not cached and downloads were not permitted. No FIR RED was observed.
- L7: Kotlin 2.5.0 is outside the repository's AGP 9.5.2 range. AGP 9.4.1 is in JetBrains' KMP range, but Google's D8/R8 support table does not list Kotlin 2.5. No production AGP or Gradle downgrade has been applied.
- L8: Migrated prototype Gradle probe `:compiler:compileKotlin :compiler:test :gradle-plugin:test --no-daemon` exited 1 during plugin resolution (uncached Kotlin 2.5.0 marker, external downloads unavailable). No compilation, test execution, or AGP verdict. The local cache also lacks the Kotlin 2.4.21 marker, AGP 9.3.1, and Gradle 9.7.0.
- L9: “Probar Kotlin 2.4.21 con el stack alineado”.
- L10: The candidate is in `build/kotlin-2421-supported`. `git diff --check` and rule manifest sync passed. The verifier could not launch Gradle (`gradle-9.7.0-bin.zip` not cached and downloads unavailable). No Gradle exit code or tests. Compiler/Gradle plugin/Lint tests, runtime Android/JVM/JS, and ABI/Yarn remain pending. The Kotlin upgrade has not been committed or pushed.
- L11: “ejecuta y validalo tu”.
- L12: Run from the main session with isolated Gradle home, Maven Local and JVM temp. First run: 5/127 compiler functional tests failed because TestKit builds resolved a stale 1.2.2 plugin from the real `~/.m2`; with Maven Local also isolated for TestKit: compiler 127/127, Gradle plugin 14/14, Lint 120/120. Runtime: JVM 384/384, JS 616/616, Android AARs assembled. #183 deltas reproduced and accepted: additive `SignalThresholds.<init>()V` in `runtime.api`, regenerated `kotlin-js-store/yarn.lock`; apiCheck and Yarn lock check then pass. Standalone `sample-severity` builds and logs the grace-period advisory once. README, CHANGELOG and readiness checklist updated; consumers of the next compiler plugin need Kotlin 2.4.21+.
- L13: “ajustemos lo que haga falta”.
- L14: “Fijar la próxima versión ahora”; “2.0.0 — marcar el cambio incompatible”.
- L15: “Mantener la gracia en 2.0.0 (recomendado)”. Milestone assertion RED: expected 2.1.0, observed 1.3.0. GREEN: 127 compiler tests and 14 Gradle plugin tests passed on rebuilt 2.0.0; standalone GRACE shows one advisory for 2.1.0. Generated Detekt and Lint POMs, Gradle plugin marker and embedded plugin version confirm 2.0.0; annotations stayed 1.2.2. No remote artifact publication.
