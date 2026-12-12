"""Smoke-check that Detekt loaded the custom rule set.

Uses InlineCoroutineScope as a sentinel rule: exactly one finding in its example file and none in
the structured-scope control. It does not validate the full set of rule findings.
"""

import sys
from pathlib import Path
from xml.etree.ElementTree import parse


def main(reports):
    if not reports:
        raise SystemExit("Pass at least one Detekt XML report")

    for report in reports:
        locations = [
            Path(file.attrib["name"]).name
            for file in parse(report).findall("file")
            for finding in file.findall("error")
            if finding.attrib["source"] == "detekt.InlineCoroutineScope"
        ]
        if locations.count("InlineCoroutineScopeExample.kt") != 1:
            raise SystemExit(f"{report}: expected one InlineCoroutineScope finding in InlineCoroutineScopeExample.kt")
        if "StructuredScopeExample.kt" in locations:
            raise SystemExit(f"{report}: unexpected InlineCoroutineScope finding in StructuredScopeExample.kt")


if __name__ == "__main__":
    main(sys.argv[1:])
