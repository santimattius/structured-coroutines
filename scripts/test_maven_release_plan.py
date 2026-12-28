import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


PLANNER = Path(__file__).with_name("maven_release_plan.py").resolve()
TOOLKIT = ("annotations", "compiler", "detekt-rules", "gradle-plugin", "lint-rules")
RUNTIME = ("runtime", "runtime-test", "runtime-test-junit4", "runtime-tracing")
BASELINE = dict.fromkeys(TOOLKIT, "1.2.2") | dict.fromkeys(RUNTIME, "0.1.1")
RUNTIME_SOURCE = "coroutines-runtime/runtime/src/commonMain/kotlin/Main.kt"
COMPILER_SOURCE = "compiler/src/main/kotlin/Compiler.kt"
RUNTIME_TRACING_SOURCE = "coroutines-runtime/runtime-tracing/src/jvmMain/kotlin/Tracing.kt"


class ReleasePlanTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.git("init", "-q")
        self.git("config", "user.name", "Test")
        self.git("config", "user.email", "test@example.invalid")
        self.commit("initial", {RUNTIME_SOURCE: "base", COMPILER_SOURCE: "base"})
        self.git("tag", "v1.2.2")
        self.git("tag", "runtime-v0.1.1")

    def git(self, *args):
        return subprocess.run(["git", *args], cwd=self.root, check=True, capture_output=True, text=True)

    def commit(self, message, files):
        for name, content in files.items():
            path = self.root / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content)
        self.git("add", ".")
        self.git("commit", "-qm", message)

    def plan(self, tag, error=None):
        self.git("tag", tag)
        before = self.git("show-ref").stdout
        result = subprocess.run([sys.executable, str(PLANNER), tag], cwd=self.root,
                                capture_output=True, text=True)
        self.assertEqual(self.git("show-ref").stdout, before)
        self.assertEqual(self.git("status", "--porcelain").stdout, "")
        if error:
            self.assertEqual((result.returncode, result.stdout, result.stderr), (1, "", error + "\n"))
        else:
            self.assertEqual((result.returncode, result.stderr), (0, ""))
            return json.loads(result.stdout)

    def test_independent_feature_and_patch_from_last_versions(self):
        self.commit("feat(runtime): new feature", {RUNTIME_SOURCE: "feature"})
        self.assertEqual(self.plan("v1.2.3"), {
            "selected": list(RUNTIME), "previousVersions": BASELINE,
            "versions": BASELINE | dict.fromkeys(RUNTIME, "0.2.0"),
        })
        self.commit("fix: two shipped changes", {RUNTIME_SOURCE: "fix", COMPILER_SOURCE: "fix"})
        self.assertEqual(self.plan("v1.2.4"), {
            "selected": ["compiler", "gradle-plugin", *RUNTIME],
            "previousVersions": BASELINE | dict.fromkeys(RUNTIME, "0.2.0"),
            "versions": BASELINE | dict.fromkeys(RUNTIME, "0.2.1") | {"compiler": "1.2.3", "gradle-plugin": "1.2.3"},
        })

    def test_runtime_family_uses_highest_bump_across_members(self):
        self.commit("fix(runtime): fix dispatch", {RUNTIME_SOURCE: "fixed"})
        self.commit("feat(runtime-tracing): trace pending blocks", {RUNTIME_TRACING_SOURCE: "trace"})
        self.assertEqual(self.plan("v1.2.3"), {
            "selected": list(RUNTIME), "previousVersions": BASELINE,
            "versions": BASELINE | dict.fromkeys(RUNTIME, "0.2.0"),
        })
        self.commit("fix(runtime-tracing): fix trace", {RUNTIME_TRACING_SOURCE: "fixed trace"})
        self.assertEqual(self.plan("v1.2.4"), {
            "selected": list(RUNTIME), "previousVersions": BASELINE | dict.fromkeys(RUNTIME, "0.2.0"),
            "versions": BASELINE | dict.fromkeys(RUNTIME, "0.2.1"),
        })

    def test_major_publishes_all_nine_even_without_module_changes(self):
        self.commit("docs: release notes", {"README.md": "notes"})
        self.assertEqual(self.plan("v2.0.0"), {
            "selected": sorted(BASELINE), "versions": dict.fromkeys(BASELINE, "2.0.0"),
            "previousVersions": BASELINE,
        })

    def test_plugin_gets_patch_even_when_compiler_gets_minor(self):
        self.commit("feat(compiler): recognize a new construct", {COMPILER_SOURCE: "compiler feature"})
        self.assertEqual(self.plan("v1.3.0"), {
            "selected": ["compiler", "gradle-plugin"],
            "versions": BASELINE | {"compiler": "1.3.0", "gradle-plugin": "1.2.3"},
            "previousVersions": BASELINE,
        })

    def test_stable_breaking_change_requires_repository_major(self):
        self.commit("feat(compiler)!: change API", {COMPILER_SOURCE: "breaking"})
        self.plan("v1.3.0", "release plan: compiler has breaking changes; a repository major is required")

    def test_prerelease_delta_and_stable_promotion(self):
        self.commit("feat(runtime): add API", {RUNTIME_SOURCE: "feature"})
        rc1 = BASELINE | dict.fromkeys(RUNTIME, "0.2.0-rc.1")
        rc2 = rc1 | {"compiler": "1.2.3-rc.2", "gradle-plugin": "1.2.3-rc.2"}
        self.assertEqual(self.plan("v1.3.0-rc.1"), {
            "selected": list(RUNTIME), "versions": rc1, "previousVersions": BASELINE,
        })
        self.commit("fix(compiler): fix checking", {COMPILER_SOURCE: "fix"})
        self.assertEqual(self.plan("v1.3.0-rc.2"), {
            "selected": ["compiler", "gradle-plugin"], "versions": rc2, "previousVersions": rc1,
        })
        self.assertEqual(self.plan("v1.3.0"), {
            "selected": ["compiler", "gradle-plugin", *RUNTIME],
            "versions": BASELINE | dict.fromkeys(RUNTIME, "0.2.0") | {"compiler": "1.2.3", "gradle-plugin": "1.2.3"},
            "previousVersions": rc2,
        })

    def test_docs_tests_and_reverted_source_do_not_publish(self):
        self.commit("feat: experimental runtime", {RUNTIME_SOURCE: "experiment"})
        self.commit("revert: experimental runtime", {RUNTIME_SOURCE: "base"})
        self.commit("test: expand coverage", {"compiler/README.md": "notes", "compiler/src/test/kotlin/Test.kt": "test"})
        self.assertEqual(self.plan("v1.2.3"), {
            "selected": [], "versions": BASELINE, "previousVersions": BASELINE,
        })

    def test_discarded_merge_break_does_not_force_major(self):
        self.git("branch", "side")
        self.commit("fix: keep compiler patch", {COMPILER_SOURCE: "patched"})
        self.git("checkout", "-q", "side")
        self.commit("feat!: discard incompatible API", {COMPILER_SOURCE: "discarded"})
        self.git("checkout", "-q", "-")
        self.git("merge", "-q", "-s", "ours", "side")
        self.assertEqual(self.plan("v1.2.3"), {
            "selected": ["compiler", "gradle-plugin"], "versions": BASELINE | {"compiler": "1.2.3", "gradle-plugin": "1.2.3"},
            "previousVersions": BASELINE,
        })

    def test_breaking_example_in_body_is_not_a_footer(self):
        self.commit("fix: improve diagnostics\n\n```\nBREAKING CHANGE: example\n```\n\nRefs: #123",
                    {COMPILER_SOURCE: "patched"})
        self.assertEqual(self.plan("v1.2.3"), {
            "selected": ["compiler", "gradle-plugin"], "versions": BASELINE | {"compiler": "1.2.3", "gradle-plugin": "1.2.3"},
            "previousVersions": BASELINE,
        })

    def test_prerelease_retarget_cannot_reuse_coordinate(self):
        self.commit("feat: first runtime draft", {RUNTIME_SOURCE: "first"})
        first = self.plan("v1.3.0-rc.1")
        self.commit("fix: revise runtime draft", {RUNTIME_SOURCE: "second"})
        self.plan("v1.4.0-rc.1", "release plan: runtime version 0.2.0-rc.1 is already planned; choose another prerelease suffix")
        self.assertEqual(self.plan("v1.4.0-rc.2"), {
            "selected": list(RUNTIME), "versions": BASELINE | dict.fromkeys(RUNTIME, "0.2.0-rc.2"),
            "previousVersions": first["versions"],
        })

    def test_malformed_tag_is_rejected(self):
        self.plan("v1.02.3", "release plan: expected a canonical vMAJOR.MINOR.PATCH[-PRERELEASE] tag")


if __name__ == "__main__":
    unittest.main()
