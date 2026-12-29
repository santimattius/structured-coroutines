import io
import json
import unittest
from unittest.mock import patch
from urllib.error import HTTPError

from maven_release_preflight import MODULES, pending_publications, validate_plan


class PlanValidationTests(unittest.TestCase):
    def test_rejects_unknown_selected_module(self):
        with self.assertRaises(ValueError):
            validate_plan({'selected': ['unknown'], 'versions': {}, 'previousVersions': {}})

    def test_rejects_missing_previous_versions(self):
        with self.assertRaises(ValueError):
            validate_plan({'selected': ['runtime'], 'versions': {}, 'previousVersions': {}})

    def test_retries_skip_only_complete_publications(self):
        plan = self.plan()
        found = {("gradle-plugin", "1.2.3"): [True, True], ("runtime", "1.2.3"): [False]}
        probe = lambda module, version: found.get((module, version), [True])
        self.assertEqual(pending_publications(plan, probe=probe, retry=True), ["runtime"])
        with self.assertRaisesRegex(ValueError, "already exists"):
            pending_publications(plan, probe=probe)
        found["gradle-plugin", "1.2.3"] = [True, False]
        with self.assertRaisesRegex(ValueError, "partially visible"):
            pending_publications(plan, probe=probe, retry=True)

    def test_missing_previous_publication_blocks_the_plan(self):
        with self.assertRaisesRegex(ValueError, "previous publication runtime:1.2.2 is not visible"):
            pending_publications(self.plan(), probe=lambda module, version: [module != "runtime"])

    def test_retry_rejects_kmp_root_without_the_referenced_target(self):
        plan = self.plan()
        plan["selected"] = ["runtime"]
        target = {"group": "io.github.santimattius", "module": "structured-coroutines-runtime-jvm", "version": "1.2.3"}

        class Metadata(io.BytesIO):
            status = 200

        def request_response(request, **_):
            url = request.full_url
            if "/structured-coroutines-runtime-jvm/1.2.3/" in url:
                raise HTTPError(url, 404, "Not Found", {}, None)
            if url.endswith(".module"):
                module, version, _ = url.rsplit("/", 3)[1:]
                available_at = target | {"module": module + "-jvm", "version": version}
                return Metadata(json.dumps({"variants": [{"available-at": available_at}]}).encode())
            return Metadata()

        with patch("maven_release_preflight.urlopen", side_effect=request_response):
            with self.assertRaisesRegex(ValueError, "runtime:1.2.3 is partially visible"):
                pending_publications(plan, retry=True)

    @staticmethod
    def plan():
        previous = dict.fromkeys(MODULES, "1.2.2")
        return {"selected": ["gradle-plugin", "runtime"], "previousVersions": previous,
                "versions": previous | {"gradle-plugin": "1.2.3", "runtime": "1.2.3"}}


if __name__ == '__main__':
    unittest.main()
