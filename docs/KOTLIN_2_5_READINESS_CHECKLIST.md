# Kotlin 2.5 Bump — Readiness Checklist

Production is on Kotlin 2.4.21 with AGP 9.3.1 and Gradle 9.7.0, the newest combination inside
JetBrains' documented compatibility range. The `forward-compat-kotlin` coordinate
(`gradle/libs.versions.toml`) smoke-compiles the compiler checker sources against Kotlin 2.5.0
in the non-blocking `forwardCompatTest` CI job. A red forward-compat job means a future bump
needs work; it never blocks the pipeline.

| Gate | Required | Source | Status |
|------|----------|--------|--------|
| AGP range | Kotlin 2.5.0 supports AGP 8.8.2–9.4.1 and Gradle 8.14–9.8.1 | [KMP compatibility guide](https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html#version-compatibility) | The current AGP 9.3.1 and Gradle 9.7.0 are in this range; this does not establish D8/R8 support |
| Android D8/R8 support | A Kotlin 2.5 row in Google's table | [Kotlin support in D8/R8](https://developer.android.com/build/kotlin-support) | Blocked — the table stops at Kotlin 2.4 |
| FIR checker API | `FirNamedFunctionChecker` / `namedFunctionCheckers` | Kotlin 2.5.0 sources | Met — already used since the 2.4.21 bump |
| Detekt rules | Unaffected: the `detekt-legacy` included build pins its own Kotlin and detekt | `detekt-legacy/settings.gradle.kts` | Met |

When bumping, also re-run `:runtime:apiCheck` and `:kotlinStoreYarnLock`, and verify the
compiler TestKit tests with an isolated Maven Local (they resolve the plugin via `mavenLocal()`).
