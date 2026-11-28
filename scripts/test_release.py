import hashlib
import json
from pathlib import Path
import tempfile
import unittest

import release


class ReleaseTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.root = Path(self.directory.name)
        self.version = "1.2.3-rc.1"
        self.write_version()
        (self.root / "CHANGELOG.md").write_text(
            "# Changelog\n\n## [Unreleased]\n\nFuture changes\n\n"
            "## [1.2.3-rc.1] - 2026-11-27\n\n### Fixed\n\n- Release fix\n\n"
            "## [1.2.2] - 2026-11-26\n\nOlder changes\n"
        )

    def write_version(self, version="1.2.3-rc.1", code="2"):
        (self.root / "gradle.properties").write_text(
            f"nyaterm.versionName={version}\nnyaterm.versionCode={code}\n"
        )

    def create_apks(self):
        for module, (application_id, _) in release.MODULES.items():
            folder = self.root / module / "build/outputs/apk/release"
            folder.mkdir(parents=True)
            (folder / f"{module}-release.apk").write_bytes(b"test fixture")
            (folder / "output-metadata.json").write_text(json.dumps({
                "applicationId": application_id,
                "elements": [{"versionName": self.version, "versionCode": 2,
                              "outputFile": f"{module}-release.apk"}],
            }))

    def test_tag_must_match_version(self):
        self.assertEqual(release.check(self.root, "v1.2.3-rc.1"), (self.version, 2))
        for tag in ("v1.2.3", "1.2.3-rc.1", "v1.2.4"):
            with self.subTest(tag=tag), self.assertRaises(ValueError):
                release.check(self.root, tag)

    def test_invalid_versions_and_codes(self):
        for version in ("01.2.3", "1.2", "1.2.3-01", "1.2.3-", "../1.2.3"):
            self.write_version(version=version)
            with self.subTest(version=version), self.assertRaises(ValueError):
                release.check(self.root)
        for code in ("0", "-1", "2.5", "2100000001", "02"):
            self.write_version(code=code)
            with self.subTest(code=code), self.assertRaises(ValueError):
                release.check(self.root)
        for version in ("1.2.3", "1.2.3-alpha.1", "1.2.3-rc.2"):
            self.write_version(version=version)
            self.assertEqual(release.check(self.root)[0], version)

    def test_release_requires_its_own_changelog(self):
        notes = release.release_notes(self.root, self.version)
        self.assertEqual(notes, "### Fixed\n\n- Release fix\n")
        self.write_version(version="1.2.4")
        release.check(self.root)  # Development commits need not have release notes yet.
        with self.assertRaises(ValueError):
            release.check(self.root, "v1.2.4")
        (self.root / "CHANGELOG.md").write_text("## [1.2.4] - 2026-11-27\n\n")
        with self.assertRaises(ValueError):
            release.check(self.root, "v1.2.4")

    def test_package_app_apk_and_checksums(self):
        self.create_apks()
        destination = self.root / "dist"
        release.package(self.root, f"v{self.version}", destination)
        sums = (destination / "SHA256SUMS").read_text().splitlines()
        self.assertEqual(len(sums), 1)
        self.assertEqual(
            {file.name for file in destination.iterdir()},
            {f"nyaterm-{self.version}.apk", "SHA256SUMS", "release-notes.md"},
        )
        for line in sums:
            digest, name = line.split("  ")
            self.assertEqual(digest, hashlib.sha256((destination / name).read_bytes()).hexdigest())
        self.assertTrue((destination / f"nyaterm-{self.version}.apk").is_file())
        self.assertFalse((destination / f"nyaterm-hyperos-bridge-{self.version}.apk").exists())
        with self.assertRaises(ValueError):
            release.package(self.root, f"v{self.version}", destination)

    def test_reject_mismatched_unsigned_or_unsafe_apks(self):
        self.create_apks()
        metadata_path = self.root / "app/build/outputs/apk/release/output-metadata.json"
        original = json.loads(metadata_path.read_text())
        for field, value in (("versionCode", 1), ("versionName", "1.2.2"),
                             ("outputFile", "app-release-unsigned.apk"),
                             ("outputFile", "../../another.apk"),
                             ("outputFile", "missing.apk")):
            metadata = json.loads(json.dumps(original))
            metadata["elements"][0][field] = value
            metadata_path.write_text(json.dumps(metadata))
            with self.subTest(field=field, value=value), self.assertRaises(ValueError):
                release.package(self.root, f"v{self.version}", self.root / "dist")
            self.assertFalse((self.root / "dist").exists())


if __name__ == "__main__":
    unittest.main()
