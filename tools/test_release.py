import tempfile
import unittest
from pathlib import Path

import release as r


class GroupCommits(unittest.TestCase):
    def test_group_whenConventionalTypes_thenGroupedInFixedOrder(self):
        groups = r.group_commits([
            "fix(spa): ruta /items",
            "feat(e2e): ambientes",
            "docs: guia",
            "feat(spa): items",
        ])

        self.assertEqual(list(groups), ["feat", "fix", "otros"])
        self.assertEqual(groups["feat"], ["e2e: ambientes", "spa: items"])
        self.assertEqual(groups["fix"], ["spa: ruta /items"])
        self.assertEqual(groups["otros"], ["docs: guia"])

    def test_group_whenNotConventional_thenGoesToOthers(self):
        self.assertEqual(r.group_commits(["arreglos varios"])["otros"], ["arreglos varios"])

    def test_group_whenReleaseOrMergeCommit_thenSkipped(self):
        self.assertEqual(r.group_commits(["chore(release): 2.0.13", "Merge branch 'x'"]), {})

    def test_group_whenBreakingMark_thenStillFeat(self):
        self.assertEqual(r.group_commits(["feat(api)!: cambia el contrato"])["feat"], ["api: cambia el contrato"])


class Render(unittest.TestCase):
    def test_render_whenGroups_thenSectionWithVersionDateAndTitles(self):
        section = r.render_section("2.0.13", "2026-11-20", r.group_commits(["feat(a): uno", "fix(b): dos"]))

        self.assertTrue(section.startswith("## [2.0.13] - 2026-11-20"))
        self.assertIn("### Novedades\n- a: uno", section)
        self.assertIn("### Correcciones\n- b: dos", section)

    def test_render_whenNoChanges_thenSaysSo(self):
        self.assertIn("Sin cambios registrados", r.render_section("2.0.13", "2026-11-20", {}))

    def test_prepend_whenExistingChangelog_thenNewestFirstAfterHeader(self):
        existing = "# Changelog\n\nIntro.\n\n## [2.0.12] - 2026-11-19\n- x\n"

        result = r.prepend_section(existing, "## [2.0.13] - 2026-11-20\n- y\n")

        self.assertLess(result.index("2.0.13"), result.index("2.0.12"))
        self.assertTrue(result.startswith("# Changelog"))

    def test_prepend_whenNoChangelog_thenCreatesHeader(self):
        result = r.prepend_section("", "## [1.0.0] - 2026-01-01\n- a\n")

        self.assertTrue(result.startswith("# Changelog"))
        self.assertIn("## [1.0.0]", result)

    def test_prepend_whenVersionAlreadyThere_thenRaises(self):
        with self.assertRaises(ValueError):
            r.prepend_section("# Changelog\n\n## [2.0.13] - 2026-11-20\n- y\n", "## [2.0.13] - 2026-11-21\n- z\n")


class Notes(unittest.TestCase):
    CHANGELOG = (
        "# Changelog\n\n"
        "## [2.0.13] - 2026-11-20\n\n### Novedades\n- a\n\n"
        "## [2.0.12] - 2026-11-19\n- b\n"
    )

    def test_extract_whenVersionExists_thenOnlyItsSection(self):
        section = r.extract_section(self.CHANGELOG, "2.0.13")

        self.assertIn("- a", section)
        self.assertNotIn("2.0.12", section)
        self.assertNotIn("- b", section)

    def test_extract_whenLastVersion_thenToTheEnd(self):
        self.assertIn("- b", r.extract_section(self.CHANGELOG, "2.0.12"))

    def test_extract_whenMissing_thenNone(self):
        self.assertIsNone(r.extract_section(self.CHANGELOG, "9.9.9"))


class Files(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        (self.root / "tools").mkdir()
        (self.root / "docs").mkdir()
        (self.root / "tools" / "new_service_ui.py").write_text('DEFAULT_VERSION = "2.0.12"\n', encoding="utf-8")
        (self.root / "tools" / "capability_rules.py").write_text('archetype_version="2.0.12",\n', encoding="utf-8")
        (self.root / "docs" / "NUEVA_MAQUINA.md").write_text("p. ej. `2.0.12`\n", encoding="utf-8")
        (self.root / "docs" / "PUBLICAR_Y_CONSUMIR.md").write_text("-DarchetypeVersion=2.0.12 y 2.0.12\n", encoding="utf-8")
        (self.root / "catalog.json").write_text('{\n  "bomVersion": "2.0.0-SNAPSHOT",\n  "updatedAt": "2026-10-13"\n}\n', encoding="utf-8")

    def tearDown(self):
        self.tmp.cleanup()

    def test_defaultVersion_whenRead_thenReturnsTheCurrentOne(self):
        self.assertEqual(r.default_version(self.root), "2.0.12")

    def test_bump_whenNewVersion_thenEveryReferenceChanges(self):
        changed = r.bump_references(self.root, "2.0.13")

        self.assertEqual(len(changed), 4)
        self.assertIn('"2.0.13"', (self.root / "tools" / "new_service_ui.py").read_text(encoding="utf-8"))
        self.assertEqual((self.root / "docs" / "PUBLICAR_Y_CONSUMIR.md").read_text(encoding="utf-8").count("2.0.13"), 2)
        self.assertNotIn("2.0.12", (self.root / "docs" / "NUEVA_MAQUINA.md").read_text(encoding="utf-8"))

    def test_catalogDate_whenUpdated_thenOnlyTheDateChanges(self):
        r.update_catalog_date(self.root, "2026-11-20")

        text = (self.root / "catalog.json").read_text(encoding="utf-8")
        self.assertIn('"updatedAt": "2026-11-20"', text)
        self.assertIn('"bomVersion": "2.0.0-SNAPSHOT"', text)


class Versions(unittest.TestCase):
    def test_validate_whenNotGreaterThanLast_thenRaises(self):
        with self.assertRaises(ValueError):
            r.validate_version("2.0.12", "2.0.12")
        with self.assertRaises(ValueError):
            r.validate_version("2.0.9", "2.0.12")

    def test_validate_whenNumericOrderNotTextual_thenAccepts(self):
        r.validate_version("2.0.13", "2.0.9")

    def test_validate_whenMalformed_thenRaises(self):
        with self.assertRaises(ValueError):
            r.validate_version("2.0", "2.0.1")


if __name__ == "__main__":
    unittest.main()
