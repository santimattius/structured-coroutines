"""Validate selective Maven release plans before publication."""

import argparse
import json
import re
import sys
from urllib.error import HTTPError
from urllib.request import Request, urlopen

MODULES = frozenset((
    "annotations", "compiler", "detekt-rules", "gradle-plugin", "lint-rules",
    "runtime", "runtime-test", "runtime-test-junit4", "runtime-tracing",
))
KMP_MODULES = {"annotations", "runtime", "runtime-test", "runtime-tracing"}
CENTRAL_GROUP = "io.github.santimattius"
CENTRAL = "https://repo.maven.apache.org/maven2"
VERSION = re.compile(r"(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)(?:-[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?\Z", re.ASCII)


def validate_plan(plan):
    if not isinstance(plan, dict):
        raise ValueError("invalid release plan")
    selected = plan.get("selected")
    if not isinstance(selected, list) or any(not isinstance(x, str) or x not in MODULES for x in selected) or len(set(selected)) != len(selected):
        raise ValueError("invalid selected modules")
    for key in ("versions", "previousVersions"):
        versions = plan.get(key)
        if not isinstance(versions, dict) or versions.keys() != MODULES or any(not isinstance(v, str) or not VERSION.fullmatch(v) for v in versions.values()):
            raise ValueError(f"invalid {key}")


def coordinate_url(group, artifact, version, extension):
    return f"{CENTRAL}/{group.replace('.', '/')}/{artifact}/{version}/{artifact}-{version}.{extension}"


def pom_visible(group, artifact, version):
    request = Request(coordinate_url(group, artifact, version, "pom"), method="HEAD")
    try:
        with urlopen(request, timeout=20) as response:
            if response.status != 200:
                raise ValueError(f"unexpected Maven Central HTTP {response.status} for {artifact}:{version}")
            return True
    except HTTPError as error:
        if error.code != 404:
            raise
        return False


def kmp_target_poms(artifact, version):
    request = Request(coordinate_url(CENTRAL_GROUP, artifact, version, "module"))
    try:
        with urlopen(request, timeout=20) as response:
            metadata = json.load(response)
    except HTTPError as error:
        if error.code != 404:
            raise
        return [False]
    targets = set()
    for variant in metadata.get("variants", []):
        if "available-at" not in variant:
            continue
        link = variant["available-at"]
        target = link.get("module", "")
        if (link.get("group") != CENTRAL_GROUP or link.get("version") != version
                or not re.fullmatch(re.escape(artifact) + r"-[a-z0-9-]+", target)):
            raise ValueError(f"unexpected KMP target in Maven metadata for {artifact}:{version}")
        targets.add(target)
    return [pom_visible(CENTRAL_GROUP, target, version) for target in sorted(targets)] or [False]


def central_poms(module, version):
    artifact = f"structured-coroutines-{module}"
    root_visible = pom_visible(CENTRAL_GROUP, artifact, version)
    if module == "gradle-plugin":
        marker_group = f"{CENTRAL_GROUP}.structured-coroutines"
        return [root_visible, pom_visible(marker_group, f"{marker_group}.gradle.plugin", version)]
    if module in KMP_MODULES and root_visible:
        return [root_visible, *kmp_target_poms(artifact, version)]
    return [root_visible]


def pending_publications(plan, *, probe=central_poms, retry=False):
    validate_plan(plan)
    for module, previous in sorted(plan["previousVersions"].items()):
        if not all(probe(module, previous)):
            raise ValueError(f"previous publication {module}:{previous} is not visible on Maven Central")
    pending = []
    for module in plan["selected"]:
        version = plan["versions"][module]
        visible = probe(module, version)
        if not any(visible):
            pending.append(module)
        elif not all(visible):
            raise ValueError(f"{module}:{version} is partially visible; reconcile the Central deployment")
        elif not retry:
            raise ValueError(f"{module}:{version} already exists; refusing a first-attempt upload")
    return pending


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=argparse.FileType(encoding="utf-8"))
    parser.add_argument("--retry", action="store_true", help="skip already public publications on a GitHub rerun")
    args = parser.parse_args()
    try:
        with args.plan as file:
            plan = json.load(file)
        print(json.dumps(pending_publications(plan, retry=args.retry)))
    except (OSError, ValueError) as error:
        print(f"release preflight: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
