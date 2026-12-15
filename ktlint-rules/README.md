# Structured Coroutines rules for ktlint

This ruleset targets ktlint **2.0.0**. It is not compatible with the ktlint 1.x ruleset API.

## Run locally

Build the ruleset from the repository root, then pass the resulting JAR to the ktlint 2.0.0 CLI:

```sh
./gradlew :ktlint-rules:jar
ktlint --ruleset=ktlint-rules/build/libs/ktlint-rules-2.0.0.jar 'src/**/*.kt'
```

## Rule coverage

See [the coverage inventory](COVERAGE.md) for rule IDs, the patterns checked by ktlint, and which guide entries remain pending or require semantic information.

## SCOPE_001: GlobalScope usage

`structured-coroutines:global-scope-usage` reports `GlobalScope.launch` and `GlobalScope.async` without autocorrection. It recognizes the Kotlin coroutines object through an explicit import (including an alias) or a fully qualified receiver. Wildcard imports are not inferred. This rule uses syntax, not compiler symbol resolution; use the compiler plugin for semantic analysis.

To disable the rule for matching files:

```editorconfig
[*.kt]
ktlint_structured-coroutines_global-scope-usage = disabled
```

## Optional Flow map check

`FLOW_008` is disabled by default. Enable it for matching files without enabling other experimental rules:

```editorconfig
[*.kt]
ktlint_structured-coroutines_side-effect-in-flow-map = enabled
```

This check only reports direct Android logging inside the map transform of a recognized `flowOf` source.
