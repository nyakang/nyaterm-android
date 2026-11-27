#!/usr/bin/env python3
"""Validate release metadata and collect already signature-verified Android APKs."""

import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil

ROOT = Path(__file__).resolve().parents[1]
NUMBER = r"(?:0|[1-9][0-9]*)"
IDENTIFIER = rf"(?:{NUMBER}|[0-9]*[A-Za-z-][0-9A-Za-z-]*)"
VERSION = re.compile(rf"{NUMBER}\.{NUMBER}\.{NUMBER}(?:-{IDENTIFIER}(?:\.{IDENTIFIER})*)?")
MODULES = {
    "app": ("com.nyakang.nyaterm", "nyaterm"),
    "hyperos-bridge": ("com.nyakang.nyaterm.hyperosbridge", "nyaterm-hyperos-bridge"),
}


def read_version(root):
    values = {}
    for line in (root / "gradle.properties").read_text().splitlines():
        key, separator, value = line.partition("=")
        key = key.strip()
        if separator and key in ("nyaterm.versionName", "nyaterm.versionCode"):
            if key in values:
                raise ValueError(f"Duplicate version property: {key}")
            values[key] = value.strip()
    version = values.get("nyaterm.versionName", "")
    code = values.get("nyaterm.versionCode", "")
    if not VERSION.fullmatch(version):
        raise ValueError("nyaterm.versionName must be MAJOR.MINOR.PATCH[-prerelease]")
    if not re.fullmatch(r"[1-9][0-9]*", code) or int(code) > 2_100_000_000:
        raise ValueError("nyaterm.versionCode must be between 1 and 2100000000")
    return version, int(code)


def release_notes(root, version):
    changelog = (root / "CHANGELOG.md").read_text()
    section = re.search(
        rf"^## \[{re.escape(version)}\] - \d{{4}}-\d{{2}}-\d{{2}}\s*\n(.*?)(?=^## |\Z)",
        changelog,
        re.MULTILINE | re.DOTALL,
    )
    if not section or not section.group(1).strip():
        raise ValueError(f"CHANGELOG.md needs a nonempty dated section for [{version}]")
    return section.group(1).strip() + "\n"


def check(root, tag=None):
    version, code = read_version(root)
    if tag is not None:
        if tag != f"v{version}":
            raise ValueError(f"Tag {tag!r} must match v{version}")
        release_notes(root, version)
    return version, code


def package(root, tag, destination):
    version, code = check(root, tag)
    assets = []
    for module, (application_id, asset_name) in MODULES.items():
        apk_dir = root / module / "build/outputs/apk/release"
        metadata = json.loads((apk_dir / "output-metadata.json").read_text())
        elements = metadata.get("elements", [])
        if metadata.get("applicationId") != application_id or len(elements) != 1:
            raise ValueError(f"Unexpected APK metadata for {module}")
        element = elements[0]
        if element.get("versionName") != version or element.get("versionCode") != code:
            raise ValueError(f"APK version mismatch for {module}")
        filename = element.get("outputFile", "")
        if (not filename or Path(filename).name != filename
                or not filename.endswith(".apk") or "unsigned" in filename):
            raise ValueError(f"Expected a signed release APK for {module}")
        source = apk_dir / filename
        if not source.is_file():
            raise ValueError(f"Missing release APK for {module}")
        assets.append((source, f"{asset_name}-{version}.apk"))
    destination.mkdir(parents=True, exist_ok=True)
    if any(destination.iterdir()):
        raise ValueError(f"Release output directory must be empty: {destination}")
    checksums = []
    for source, name in assets:
        target = destination / name
        shutil.copyfile(source, target)
        with target.open("rb") as apk:
            digest = hashlib.file_digest(apk, "sha256").hexdigest()
        checksums.append(f"{digest}  {name}\n")
    (destination / "SHA256SUMS").write_text("".join(checksums))
    (destination / "release-notes.md").write_text(release_notes(root, version))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    subparsers = parser.add_subparsers(dest="command", required=True)
    check_parser = subparsers.add_parser("check")
    check_parser.add_argument("--tag")
    check_parser.add_argument("--github-output", type=Path)
    package_parser = subparsers.add_parser("package")
    package_parser.add_argument("--tag", required=True)
    package_parser.add_argument("--output", type=Path, default=ROOT / "dist")
    args = parser.parse_args()
    try:
        version, code = check(ROOT, args.tag)
        if args.command == "package":
            package(ROOT, args.tag, args.output)
        elif args.github_output:
            with args.github_output.open("a") as output:
                output.write(f"version={version}\nprerelease={str('-' in version).lower()}\n")
        print(f"Validated version {version} (versionCode {code})")
    except (ValueError, OSError) as error:
        parser.exit(1, f"Release validation failed: {error}\n")


if __name__ == "__main__":
    main()
