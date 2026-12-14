"""catalog.json y el pom raiz deben declarar la misma version. Correr: python -m unittest tools/test_catalog_version.py"""
import json
import re
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import set_version  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent


class CatalogVersionTest(unittest.TestCase):
    def setUp(self):
        self.pom_version = set_version.current_version(ROOT)
        self.catalog = json.loads((ROOT / "catalog.json").read_text(encoding="utf-8"))

    def test_bomVersion_whenPomChanges_thenCatalogFollows(self):
        self.assertEqual(self.pom_version, self.catalog["bomVersion"])

    def test_archetypeArtifact_whenPomChanges_thenCatalogFollows(self):
        group_artifact_version = self.catalog["archetype"]["artifact"].split(":")
        self.assertEqual(3, len(group_artifact_version))
        self.assertEqual(self.pom_version, group_artifact_version[2])

    def test_platformJson_whenPomChanges_thenArchetypeTemplateFollows(self):
        path = ROOT / "microservice-hexagonal-archetype/src/main/resources/archetype-resources/.platform.json"
        match = re.search(r'"bomVersion":\s*"([^"]+)"', path.read_text(encoding="utf-8"))
        self.assertIsNotNone(match)
        self.assertEqual(self.pom_version, match.group(1))


if __name__ == "__main__":
    unittest.main()
