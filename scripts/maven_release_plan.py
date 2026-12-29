"""Plan Maven publications from immutable repository release tags. Does not publish."""

import argparse
from dataclasses import dataclass
import json
from pathlib import PurePosixPath
import re
import subprocess
import sys


MODULES = {name: name for name in ("annotations", "compiler", "detekt-rules", "gradle-plugin", "lint-rules")}
RUNTIME_MODULES = ("runtime", "runtime-test", "runtime-test-junit4", "runtime-tracing")
MODULES.update({name: f"coroutines-runtime/{name}" for name in RUNTIME_MODULES})
BASELINE = {module: "0.1.1" if module in RUNTIME_MODULES else "1.2.2" for module in MODULES}
SHARED_BUILD_FILES = {"build.gradle.kts", "settings.gradle.kts", "gradle.properties"}
TAG = re.compile(r"v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(?:-([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?", re.ASCII)
HEADER = re.compile(r"^([a-z]+)(?:\([^\n]+?\))?(!)?: ")
BREAKING_FOOTER = re.compile(r"^BREAKING CHANGE: ", re.MULTILINE)
FENCED_BLOCK = re.compile(r"(?ms)^(`{3,}|~{3,})[^\n]*\n.*?^\1[ \t]*$")


class PlanError(Exception):
    pass


@dataclass(frozen=True)
class Release:
    core: tuple
    suffix: str = ""

    @property
    def precedence(self):
        ids = tuple((0, int(i)) if i.isdigit() else (1, i) for i in self.suffix.split(".")) if self.suffix else ()
        return self.core, not self.suffix, ids

    def version(self, core=None):
        number = ".".join(map(str, self.core if core is None else core))
        return f"{number}-{self.suffix}" if self.suffix else number


def parse_tag(tag):
    match = TAG.fullmatch(tag)
    if match:
        *core, suffix = match.groups()
        if not suffix or all(not part.isdigit() or str(int(part)) == part for part in suffix.split(".")):
            return Release(tuple(map(int, core)), suffix or "")
    raise PlanError("expected a canonical vMAJOR.MINOR.PATCH[-PRERELEASE] tag")


def git(*args, stdin=None):
    result = subprocess.run(("git", *args), input=stdin, capture_output=True, text=True, errors="surrogateescape")
    if result.returncode:
        raise PlanError(result.stderr.strip() or f"git {args[0]} failed")
    return result.stdout


def tag_commit(tag):
    return git("rev-parse", "--verify", f"refs/tags/{tag}^{{commit}}").strip()


def paths_changed(before, after):
    # Treat a rename as delete/add so moves between modules affect both builds.
    return set(git("diff", "--no-renames", "--name-only", "-z", before, after, "--").split("\0")) - {""}


def affected(path):
    if path in SHARED_BUILD_FILES or path.startswith("gradle/"):
        return MODULES.keys()
    if path.startswith("detekt-legacy/"):
        return ("detekt-rules",) if path.endswith((".gradle.kts", ".properties", ".toml")) else ()
    for module, directory in MODULES.items():
        prefix = directory + "/"
        if not path.startswith(prefix):
            continue
        relative = PurePosixPath(path[len(prefix):])
        if relative.name in {"build.gradle.kts", "gradle.properties", "api-changes.txt"}:
            return (module,)
        if len(relative.parts) > 2 and relative.parts[0] == "src" and relative.parts[1].lower().endswith("main"):
            return (module,)
        if module == "lint-rules" and relative.parts[0] == "libs":
            return (module,)
    return ()


def changes(before, after):
    return {module for path in paths_changed(before, after) for module in affected(path)}


def commit_kind(commit):
    message = git("show", "-s", "--format=%B", commit)
    header = HEADER.match(message)
    if header and header.group(2):
        return 3
    trailer_input = BREAKING_FOOTER.sub("BREAKING-CHANGE: ", FENCED_BLOCK.sub("[example]", message))
    if re.search(r"^BREAKING-CHANGE: ", trailer_input, re.MULTILINE):
        trailers = git("-c", "trailer.separators=:", "interpret-trailers", "--parse", stdin=trailer_input)
        if re.search(r"^BREAKING-CHANGE: ", trailers, re.MULTILINE):
            return 3
    return 2 if header and header.group(1) == "feat" else 1


def shipped_commits(revisions, relevant_paths):
    for commit in git("rev-list", "--first-parent", *revisions).splitlines():
        parents = git("show", "-s", "--format=%P", commit).split()
        if not parents:
            continue
        shipped_paths = relevant_paths & paths_changed(parents[0], commit)
        if not shipped_paths:
            continue
        yield commit, shipped_paths
        for branch in parents[1:]:
            # A side branch can label only content that entered the mainline
            # unchanged. Conflict resolutions belong to the merge commit.
            accepted = shipped_paths - paths_changed(branch, commit)
            if accepted:
                yield from shipped_commits((branch, "--not", parents[0]), accepted)


def bump_kinds(before, after):
    net_paths = paths_changed(before, after)
    kinds = {module: 1 for path in net_paths for module in affected(path)}
    if kinds:
        for commit, paths in shipped_commits((f"{before}..{after}",), net_paths):
            kind = commit_kind(commit)
            for path in paths:
                for module in affected(path):
                    kinds[module] = max(kind, kinds[module])
    return kinds


def history(target, bootstrap):
    tip = tag_commit(target)
    commits = git("rev-list", "--first-parent", tip).splitlines()
    if bootstrap not in commits:
        raise PlanError("v1.2.2 must be on the first-parent history of the release tag")
    order = {sha: i for i, sha in enumerate(reversed(commits[:commits.index(bootstrap)]))}
    # Peel tags explicitly: both annotated and lightweight tags are supported.
    entries = []
    for tag in git("tag", "--merged", tip, "--list", "v*").splitlines():
        if not TAG.fullmatch(tag):
            continue
        release = parse_tag(tag)
        if release.precedence <= parse_tag("v1.2.2").precedence:
            continue
        sha = tag_commit(tag)
        if sha not in order:
            raise PlanError(f"{tag} is not on the release's first-parent history")
        if sha != tip or release.precedence <= parse_tag(target).precedence:
            entries.append((order[sha], release.precedence, tag, release, sha))
    entries.sort()
    if not entries or entries[-1][2] != target:
        raise PlanError("release tag must follow the Maven bootstrap release")
    preceding = parse_tag("v1.2.2").precedence
    for _, precedence, tag, release, sha in entries:
        if precedence <= preceding:
            raise PlanError(f"non-increasing release tag: {tag}")
        preceding = precedence
        yield release, sha


def artifact_version(release, previous, kind):
    major, minor, patch = map(int, previous.split("."))
    return release.version((major, minor + 1, 0) if kind >= 2 else (major, minor, patch + 1))


def make_plan(tag):
    parse_tag(tag)
    base_sha = tag_commit("v1.2.2")
    if tag_commit("runtime-v0.1.1") != base_sha:
        raise PlanError("v1.2.2 and runtime-v0.1.1 must point to the same bootstrap commit")
    stable_major = 1
    stable = BASELINE.copy()
    latest = stable.copy()
    planned_versions = {module: {version} for module, version in stable.items()}
    preceding_rc = None
    for release, sha in history(tag, base_sha):
        major = release.core[0] > stable_major
        previous = latest.copy()
        continuing_rc = bool(release.suffix and preceding_rc and release.core == preceding_rc[0])
        base_delta = preceding_rc[1] if continuing_rc else base_sha
        if major and not continuing_rc:
            selected = sorted(MODULES)
        else:
            selected = sorted(changes(base_delta, sha))
        kinds = {} if major else bump_kinds(base_sha, sha)
        if any(module in selected for module in RUNTIME_MODULES):
            selected = sorted(set(selected).union(RUNTIME_MODULES))
            if not major:
                runtime_kind = max(kinds.get(module, 1) for module in RUNTIME_MODULES)
                kinds.update(dict.fromkeys(RUNTIME_MODULES, runtime_kind))
        # The shipped plugin resource embeds the compiler's Maven version.
        if "compiler" in selected and "gradle-plugin" not in selected:
            selected = sorted([*selected, "gradle-plugin"])
            if not major:
                kinds.setdefault("gradle-plugin", 1)
        if not major and release.suffix:
            # When a prerelease undoes a prior RC change, it still needs a new
            # publication to represent the restored source on that RC stream.
            kinds.update({module: 1 for module in selected if module not in kinds})
        updates = {module: release.version() if major else artifact_version(release, stable[module], kinds[module])
                   for module in selected}
        problem = next((f"{module} has breaking changes; a repository major is required"
                        for module in sorted(kinds) if kinds[module] == 3 and not stable[module].startswith("0.")), None)
        if problem is None:
            problem = next((f"{module} version {version} is already planned; choose another prerelease suffix"
                            for module, version in updates.items() if version in planned_versions[module]), None)
        if problem:
            if tag == f"v{release.version()}":
                raise PlanError(problem)
            # This tag failed deterministically before publication. It is not
            # a baseline; a later tag can correct the rejected release intent.
            continue
        versions = (preceding_rc[2] if continuing_rc else stable) | updates
        latest.update(updates)
        for module, version in updates.items():
            planned_versions[module].add(version)
        if release.suffix:
            preceding_rc = release.core, sha, versions
        else:
            stable_major = release.core[0]
            stable, base_sha = versions, sha
            preceding_rc = None
        plan = {"selected": selected, "versions": versions, "previousVersions": previous}
    return plan


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("tag", help="existing repository tag: vMAJOR.MINOR.PATCH[-PRERELEASE]")
    args = parser.parse_args()
    try:
        print(json.dumps(make_plan(args.tag), sort_keys=True))
    except (PlanError, OSError, ValueError) as error:
        print(f"release plan: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
