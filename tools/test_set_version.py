"""Tests de set_version.py (unittest, sin dependencias). Correr: python -m unittest tools/test_set_version.py"""
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import set_version  # noqa: E402

OLD = "2.0.0-SNAPSHOT"


def write(root: Path, rel: str, text: str) -> Path:
    p = root / rel
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(text, encoding="utf-8")
    return p


class SetVersionTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        write(self.root, "pom.xml",
              f"<project><artifactId>spring-boot-ecosystem-4x</artifactId><version>{OLD}</version></project>")
        write(self.root, "starters/a/pom.xml", f"<parent><version>{OLD}</version></parent><dep>3.1.0</dep>")
        write(self.root, "catalog.json", f'{{"bomVersion": "{OLD}", "artifact": "g:a:{OLD}"}}')
        write(self.root, "microservice-hexagonal-archetype/src/main/resources/archetype-resources/.platform.json",
              f'{{"bomVersion": "{OLD}"}}')
        write(self.root, "starters/a/target/pom.xml", f"<version>{OLD}</version>")
        write(self.root, "frontend/node_modules/x/pom.xml", f"<version>{OLD}</version>")
        write(self.root, "docs/nota.md", f"menciona {OLD} como historia")

    def tearDown(self):
        self.tmp.cleanup()

    def test_currentVersion_whenRootPomHasIt_thenReturnsIt(self):
        self.assertEqual(set_version.current_version(self.root), OLD)

    def test_apply_whenNewVersion_thenReplacesInPomsAndMetadata(self):
        changed = set_version.apply(self.root, "2.1.0")

        self.assertIn("2.1.0", (self.root / "pom.xml").read_text(encoding="utf-8"))
        self.assertIn("<parent><version>2.1.0</version></parent><dep>3.1.0</dep>",
                      (self.root / "starters/a/pom.xml").read_text(encoding="utf-8"))
        self.assertEqual(
            '{"bomVersion": "2.1.0", "artifact": "g:a:2.1.0"}',
            (self.root / "catalog.json").read_text(encoding="utf-8"))
        self.assertGreaterEqual(len(changed), 4)

    def test_apply_whenBuildOutputOrDocs_thenUntouched(self):
        set_version.apply(self.root, "2.1.0")

        self.assertIn(OLD, (self.root / "starters/a/target/pom.xml").read_text(encoding="utf-8"))
        self.assertIn(OLD, (self.root / "frontend/node_modules/x/pom.xml").read_text(encoding="utf-8"))
        self.assertIn(OLD, (self.root / "docs/nota.md").read_text(encoding="utf-8"))

    def test_apply_whenRunTwice_thenSecondRunChangesNothing(self):
        set_version.apply(self.root, "2.1.0")

        self.assertEqual(set_version.apply(self.root, "2.1.0"), [])

    def test_apply_whenInvalidVersion_thenRejected(self):
        for bad in ["", "2.0", "v2.0.0", "2.0.0.1", "latest", "2.0.0-RC1"]:
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                set_version.apply(self.root, bad)

    def test_apply_whenSnapshotVersion_thenAccepted(self):
        set_version.apply(self.root, "2.2.0-SNAPSHOT")

        self.assertIn("2.2.0-SNAPSHOT", (self.root / "pom.xml").read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()
