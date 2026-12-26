#!/usr/bin/env python3
"""Checks every package the Android build downloads, and writes DEPENDENCIES.md (AND-003).

Known vulnerabilities come from osv.dev and licences from each package's own POM. The packages are
the ones in gradle/verification-metadata.xml: what the app ships, and the build's own tools.
Run it after changing a version. It fails when a package that ships has a known vulnerability or
a licence that is not in ALLOWED.
"""

import datetime
import json
import pathlib
import re
import sys
import tomllib
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET
from concurrent.futures import ThreadPoolExecutor

ROOT = pathlib.Path(__file__).resolve().parent.parent
REPOSITORIES = [
    "https://dl.google.com/dl/android/maven2",
    "https://repo.maven.apache.org/maven2",
    "https://plugins.gradle.org/m2",
]
NO_CODE = "none needed: a list of versions, no code"
ALLOWED = ("Apache-2.0", "MIT", "BSD", NO_CODE)
NAMES = [
    (r"apache.*2|apache software license", "Apache-2.0"),
    (r"\bmit\b", "MIT"),
    (r"bsd|go license", "BSD"),
    (r"lgpl|lesser general", "LGPL"),
    (r"classpath", "GPL-2.0 with Classpath exception"),
    (r"eclipse public|epl", "EPL"),
    (r"cddl|common development", "CDDL"),
    (r"mozilla|mpl", "MPL-2.0"),
    (r"public domain|cc0", "Public domain"),
]


def fetch(url, body=None):
    request = urllib.request.Request(url, data=body, headers={"User-Agent": "dependency-check"})
    with urllib.request.urlopen(request, timeout=30) as answer:
        return answer.read()


def pom(package):
    group, name, version = package
    for repository in REPOSITORIES:
        try:
            text = fetch(f"{repository}/{group.replace('.', '/')}/{name}/{version}/{name}-{version}.pom")
            return ET.fromstring(re.sub(rb'\sxmlns(:\w+)?="[^"]*"|\sxsi:\w+="[^"]*"', b"", text))
        except urllib.error.HTTPError as error:
            if error.code not in (403, 404):
                raise
    return None


def licence(package, depth=0):
    """The POM's licence, or its parent's, by a short name."""
    if package[1].endswith("-bom"):
        return NO_CODE
    found = pom(package)
    if found is None:
        return "no POM"
    names = [(item.findtext("name") or item.findtext("url") or "").strip() for item in found.iter("license")]
    if names:
        return " or ".join(dict.fromkeys(next((s for p, s in NAMES if re.search(p, n, re.I)), n) for n in names))
    parent = found.find("parent")
    if parent is None or depth > 4:
        return "not stated"
    return licence(tuple(parent.findtext(tag).strip() for tag in ("groupId", "artifactId", "version")), depth + 1)


def vulnerabilities(packages):
    found = {}
    for start in range(0, len(packages), 500):
        part = packages[start : start + 500]
        queries = [{"package": {"ecosystem": "Maven", "name": f"{g}:{n}"}, "version": v} for g, n, v in part]
        answer = json.loads(fetch("https://api.osv.dev/v1/querybatch", json.dumps({"queries": queries}).encode()))
        for package, result in zip(part, answer["results"], strict=True):
            if result.get("vulns"):
                found[package] = sorted(item["id"] for item in result["vulns"])
    return found


def main():
    metadata = ET.parse(ROOT / "gradle/verification-metadata.xml").getroot()
    space = {"v": metadata.tag[1:].split("}")[0]}
    every = sorted({(c.get("group"), c.get("name"), c.get("version")) for c in metadata.iterfind(".//v:component", space)})
    locked = (ROOT / "app/gradle.lockfile").read_text().splitlines()
    ships = sorted(
        tuple(line.split("=")[0].split(":"))
        for line in locked
        if "=" in line and "prodReleaseRuntimeClasspath" in line.split("=")[1].split(",")
    )
    catalog = tomllib.loads((ROOT / "gradle/libs.versions.toml").read_text())
    versions = {}
    for group, name, version in every:
        versions.setdefault(f"{group}:{name}", []).append(version)

    unsafe = vulnerabilities(every)
    entries = []
    for entry in catalog["libraries"].values():
        version = entry.get("version") or versions.get(entry["module"], ["not used"])[-1]
        if isinstance(version, dict):
            version = catalog["versions"][version["ref"]]
        entries.append((*entry["module"].split(":"), version))
    wanted = sorted(set(entries) | set(ships))
    with ThreadPoolExecutor(8) as pool:
        licences = dict(zip(wanted, pool.map(licence, wanted), strict=True))

    def notes(package):
        return ", ".join(unsafe.get(package, [])) or "none"

    lines = [
        "# Android dependencies",
        "",
        "Written by `scripts/check-dependencies.py`; do not edit. Vulnerabilities are from osv.dev and",
        "licences from each package's POM.",
        "",
        f"Checked {datetime.date.today()}: {len(every)} packages in the build, {len(ships)} of them in the app.",
        "",
        "## Version catalog",
        "",
        "| Package | Version | Licence | Known vulnerabilities |",
        "| --- | --- | --- | --- |",
        *(f"| `{g}:{n}` | {v} | {licences[(g, n, v)]} | {notes((g, n, v))} |" for g, n, v in sorted(set(entries))),
        "",
        "## Brought in by those, and in the app",
        "",
        "| Package | Version | Licence | Known vulnerabilities |",
        "| --- | --- | --- | --- |",
        *(f"| `{g}:{n}` | {v} | {licences[(g, n, v)]} | {notes((g, n, v))} |" for g, n, v in ships if (g, n, v) not in entries),
        "",
        "## Known vulnerabilities in the build's own tools",
        "",
        "They run on a developer's machine and in CI, and are not in the app.",
        "",
        *([f"- `{g}:{n}` {v}: {notes((g, n, v))}" for g, n, v in sorted(set(unsafe) - set(ships))] or ["None."]),
    ]
    (ROOT / "DEPENDENCIES.md").write_text("\n".join(lines) + "\n")

    problems = [f"{':'.join(p)}: {notes(p)}" for p in ships if p in unsafe]
    problems += [f"{':'.join(p)}: licence {licences[p]}" for p in ships if not licences[p].startswith(ALLOWED)]
    print(f"{len(every)} packages, {len(ships)} ship, {len(unsafe)} with a known vulnerability")
    print("\n".join(problems) or "nothing wrong in what ships")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
