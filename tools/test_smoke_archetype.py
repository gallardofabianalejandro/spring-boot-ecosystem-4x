"""Pruebas de smoke_archetype (armado de comandos). Correr: python tools/test_smoke_archetype.py"""
import pathlib
import sys
import tempfile
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).parent))
import smoke_archetype as sa  # noqa: E402


class Commands(unittest.TestCase):
    def test_installCmd_whenNoLocalRepo_thenSkipsTestsOnly(self):
        cmd = sa.install_cmd("mvn", None)
        self.assertEqual(["mvn", "-B", "-ntp", "-DskipTests", "install"], cmd)

    def test_installCmd_whenLocalRepo_thenIsolated(self):
        self.assertIn("-Dmaven.repo.local=/x/m2", sa.install_cmd("mvn", "/x/m2"))

    def test_generateCmd_whenCapabilities_thenAllPropertiesPassed(self):
        cmd = sa.generate_cmd("mvn", None, "probe", "core,errors")
        self.assertIn("-DarchetypeArtifactId=microservice-hexagonal-archetype", cmd)
        self.assertIn("-DarchetypeVersion=2.0.0-SNAPSHOT", cmd)
        self.assertIn("-Dcapabilities=core,errors", cmd)
        self.assertIn("-DartifactId=probe", cmd)
        self.assertIn("-DinteractiveMode=false", cmd)

    def test_generateCmd_whenNoIncludeSample_thenDefaultsToTrue(self):
        self.assertIn("-DincludeSample=true", sa.generate_cmd("mvn", None, "probe", "core,errors"))

    def test_generateCmd_whenIncludeSampleFalse_thenFlagPassed(self):
        cmd = sa.generate_cmd("mvn", None, "probe", "core,errors", include_sample="false")
        self.assertIn("-DincludeSample=false", cmd)
        self.assertNotIn("-DincludeSample=true", cmd)

    def test_generateCmd_whenArtifactHasHyphens_thenPackageHasNone(self):
        self.assertIn("-Dpackage=dev.smoke.probewebdbfalse", sa.generate_cmd("mvn", None, "probe-webdb-false", "core"))

    def test_newEntityCmd_whenCalled_thenRunsToolWithAField(self):
        cmd = sa.new_entity_cmd()
        self.assertEqual("java", cmd[0])
        self.assertIn("tools/NewEntity.java", cmd)
        self.assertTrue(any(":" in arg for arg in cmd[2:]))

    def test_verifyCmd_whenLocalRepo_thenIsolated(self):
        self.assertEqual(["mvn", "-B", "-ntp", "-Dmaven.repo.local=/x/m2", "verify"], sa.verify_cmd("mvn", "/x/m2"))


class Residues(unittest.TestCase):
    def _tree(self, files):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        root = pathlib.Path(tmp.name)
        for rel, text in files.items():
            path = root / rel
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8")
        return root

    def test_findSampleResidues_whenCleanTree_thenEmpty(self):
        root = self._tree({"src/A.java": "class A {}", "frontend/x.ts": "client.get('/api/items')"})
        self.assertEqual([], sa.find_sample_residues(root))

    def test_findSampleResidues_whenSampleReferences_thenReported(self):
        root = self._tree({
            "src/A.java": "import x.SampleItem;",
            "http/api.http": "POST /api/v1/sample-items",
            "frontend/r.ts": "path: '/items'",
            "frontend/s.ts": "import { ItemService } from './item.service';",
            "db/V2.sql": "create table sample_item ()",
        })
        found = {hit.split(":")[0].replace("\\", "/") for hit in sa.find_sample_residues(root)}
        self.assertEqual({"src/A.java", "http/api.http", "frontend/r.ts", "frontend/s.ts", "db/V2.sql"}, found)

    def test_findSampleResidues_whenInsideTargetOrNodeModules_thenIgnored(self):
        root = self._tree({"target/A.java": "SampleItem", "frontend/node_modules/x.js": "sample-item"})
        self.assertEqual([], sa.find_sample_residues(root))


if __name__ == "__main__":
    unittest.main()
