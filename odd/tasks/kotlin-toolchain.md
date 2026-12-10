# Kotlin toolchain upgrade
Base: `origin/main`; implementation branch: `build/isolate-stable-detekt`.
Keep the Detekt split independently verifiable before changing the root Kotlin version.

## Specs
- S1: “Necesitamos actualizar a la ultima version soportada de kotlin pero tenemos algunas dependencias como detekt no lo permite, tenemos issue cargado y un PR abierto. Evalua la mejor alternativa para lograr la actualizacion”
- S2: “bien vayamos con ese plan”

## Tasks
- T1 (S1–S2) — Isolate stable Detekt rules and sample; preserve publication and consumer behavior. Inline; Risk: item 5; commit pending.
- T2 (S1–S2) — Validate Kotlin 2.5.0 on main-derived build; reuse applicable FIR changes from #98. Inline; Risk: item 5; commit pending.
- T3 (S1–S2) — Verify supported toolchain and production consumers/targets; keep Detekt 2 and Lint upgrades separate. Inline; Risk: item 5; commit pending.

## Log
- L1: “Necesitamos actualizar a la ultima version soportada de kotlin pero tenemos algunas dependencias como detekt no lo permite, tenemos issue cargado y un PR abierto. Evalua la mejor alternativa para lograr la actualizacion”
- L2: “bien vayamos con ese plan”
- L3: Accepted sequence: isolate Detekt 1.23.8 with root still on 2.4.0; verify local Maven consumer, sample reports and type resolution; examine 2.5.0, keeping #105 and #184 separate and reusing FIR work for #183 without merging #98 as-is.
- L4: Baseline RED: included build task missing. Root sample on JDK 25 fails on both baseline and candidate; corrected CI runs the standalone Detekt build on JDK 17. Observed 202 passing Detekt tests, both reports, and a clean external-GAV consumer in isolated Maven Local.
- L5: Root Maven Local and Central dry runs include Detekt; Central also includes signing, with matching default and explicit enable graphs. Generated POM matches 15 fields. No upload. Aggregate `testAll` dry run was blocked by uncached IntelliJ IDEA 2026.1 in offline scratch; native review and commit pending.
