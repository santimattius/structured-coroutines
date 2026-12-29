# Release changed Maven modules

Publish one GitHub release from `main` using a repository tag such as `v2.0.0`
or `v2.0.0-rc.1`. The tag sets the release scope; it does **not** set every
artifact version unless the repository major increases. IntelliJ Marketplace
releases are unchanged.

## Before publishing

1. Update `main` and fetch its tags. Use a unique SemVer tag on `main`'s
   first-parent history. Do not use the legacy `runtime-v*` or `annotations-v*` tags.
2. Inspect the plan for the candidate tag. The planner reads Git and writes
   JSON to stdout; it does not build, sign, or upload anything.

   ```sh
   python3 scripts/maven_release_plan.py v2.0.0-rc.1
   ```

3. Check `selected` and `versions` before publishing the GitHub release. Wait for
   its Maven deployments to finish before starting another release. A planned
   tag with missing publications can block subsequent releases.

## What gets a new version?

| Release | Published modules and versions |
| --- | --- |
| Stable patch or minor | Only changed Maven release units. A shipped `feat` bumps the unit's minor version; other shipped changes bump patch. A Conventional Commits `!` or `BREAKING CHANGE` footer for a stable unit requires a repository major. For a pre-1.0 unit it bumps minor. |
| Stable repository major | All nine modules at the repository tag's version, including unchanged modules. |
| Prerelease | The first tag in a major prerelease series aligns all nine modules. Otherwise, publish only changed release units, comparing against the previous prerelease of the same repository version when available. Add the tag's prerelease suffix to the module's planned version. A stable release compares with the previous stable release, not the last RC. |
| No change in shipped files | No upload, except when a repository-major publication must align all versions. |

`annotations`, `compiler`, `detekt-rules`, `gradle-plugin`, and `lint-rules` have
independent versions. The runtime family (`runtime`, `runtime-test`,
`runtime-test-junit4`, `runtime-tracing`) is a single versioned release unit:
a shipped change in any member publishes all four at the same version, using the
highest required SemVer bump across them. This also applies to prereleases.

A KMP module includes its metadata and all its target publications; the Gradle
plugin includes its marker. Publishing a new compiler also republishes the Gradle
plugin because the plugin embeds the compiler version. If that is its only change,
the plugin bumps patch. Changing only docs or test sources does not count as a module change. Shared Gradle build inputs can affect multiple modules. Use a
Conventional Commit in a squash or merge message to describe shipping changes
introduced by conflict resolution.

Local Gradle defaults (`PROJECT_VERSION`, `ANNOTATIONS_VERSION`, `RUNTIME_VERSION`)
are not the publication history. Migration starts from `v1.2.2` and
`runtime-v0.1.1`. CI supplies the complete version map while uploading only the
selected module tasks, so project dependency coordinates can refer to a different
version than the publishing module.

## Recover a failed publication

- If the planner rejects a breaking change, use a repository-major tag. If it
  detects a reused prerelease coordinate, choose an unused prerelease suffix. A
  deterministically rejected plan does not become a publication baseline.
- If upload or Portal promotion failed, inspect the Central Portal deployment
  first. Wait for successful deployments to become public, and resolve pending,
  invalid, or partially visible deployments in the Portal before rerunning. A
  failed workflow alone does not establish which coordinates were uploaded.
- Rerun **failed jobs only** for the same tag. The original plan must have
  established that all selected versions were unused. The publish job checks
  Central again and skips complete coordinates on a rerun. A visible plugin
  must have its marker, and a visible KMP root must have the target POMs named
  in its Gradle module metadata. A collision found by the plan cannot be
  cleared by rerunning. Do not move a published tag, publish the same versions
  out of band, or bypass preflight with an aggregate Gradle publish task.
