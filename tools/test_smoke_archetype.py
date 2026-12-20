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

    def test_newEntityCmd_whenUi_thenFlagGoesLast(self):
        cmd = sa.new_entity_cmd(["Curso", "titulo:String"], "thymeleaf")
        self.assertEqual(["java", "tools/NewEntity.java", "Curso", "titulo:String", "--ui=thymeleaf"], cmd)

    def test_newEntityCmd_whenNoUi_thenNoFlag(self):
        self.assertFalse(any(arg.startswith("--ui") for arg in sa.new_entity_cmd()))

    def test_uiEntityFields_whenCombined_thenCoverTheEightTypesAndOptionals(self):
        types = {field.split(":")[1].rstrip("?") for field in sa.UI_ENTITY_FIELDS[1:]}
        self.assertEqual({"String", "Integer", "Long", "BigDecimal", "Boolean", "LocalDate", "Instant", "UUID"}, types)
        self.assertTrue(any(field.endswith("?") for field in sa.UI_ENTITY_FIELDS))

    def test_treeSnapshot_whenFileChanges_thenDiffersAndIgnoresTarget(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = pathlib.Path(tmp)
            (root / "target").mkdir()
            (root / "a.txt").write_text("1", encoding="utf-8")
            first = sa.tree_snapshot(root)
            (root / "target" / "x").write_text("ruido", encoding="utf-8")
            self.assertEqual(first, sa.tree_snapshot(root))
            (root / "a.txt").write_text("2", encoding="utf-8")
            self.assertNotEqual(first, sa.tree_snapshot(root))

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


class ScaleImagesTest(unittest.TestCase):
    def test_scale_images_when_compose_then_returns_versions_in_use(self):
        text = "    image: ${SCALE_IMAGE:-x:local}\n    image: nginx:1.29-alpine\n    image: grafana/k6:1.8.3\n"
        self.assertEqual(("nginx:1.29-alpine", "grafana/k6:1.8.3"), sa.scale_images(text))


class ApiStylesMatrixTest(unittest.TestCase):
    def _case(self, name):
        return {row[0]: row for row in sa.MATRIX}[name]

    def test_matrix_whenApiStyles_thenGrpcAndGraphqlCombinationsAreListedWithSample(self):
        for name, capability_sets in (("grpc-persistence", {"persistence", "grpc"}),
                                      ("graphql-grpc-persistence", {"persistence", "graphql", "grpc"})):
            _, caps, flags = self._case(name)
            self.assertTrue(capability_sets <= set(caps.split(",")), name)
            self.assertEqual(("true",), flags, name)

    def test_matrix_whenJwtResourceWithApiStyles_thenWithoutSampleBecauseItNeedsNoTokens(self):
        _, caps, flags = self._case("jwt-resource-api-styles")
        self.assertTrue({"jwt-resource", "graphql", "grpc"} <= set(caps.split(",")))
        self.assertEqual(("false",), flags)

    def test_matrix_whenListedInWorkflow_thenEveryCaseHasItsJob(self):
        workflow = (sa.ROOT / ".github" / "workflows" / "matrix.yml").read_text(encoding="utf-8")
        listed = workflow.split("caso: [")[1].split("]")[0].replace(" ", "").split(",")
        self.assertEqual([row[0] for row in sa.MATRIX], listed)

    def test_negativeCases_whenApiStyleWithWebUi_thenGeneratesWithMessage(self):
        cases = {caps: message for caps, message in sa.API_STYLE_NEGATIVES}
        self.assertIn("graphql no se combina con web-ui", cases["core,errors,security,persistence,web-ui,graphql"])
        self.assertIn("grpc no se combina con web-ui", cases["core,errors,security,persistence,web-ui,grpc"])


class SagaMatrixTest(unittest.TestCase):
    def _case(self, name):
        return {row[0]: row for row in sa.MATRIX}[name]

    def test_matrix_whenSaga_thenSampleCaseAndOutboxKafkaCaseWithoutSample(self):
        _, caps, flags = self._case("saga-persistence")
        self.assertTrue({"persistence", "saga"} <= set(caps.split(",")))
        self.assertEqual(("true",), flags)
        _, caps, flags = self._case("saga-outbox-kafka")
        self.assertTrue({"persistence", "outbox", "kafka", "saga"} <= set(caps.split(",")))
        self.assertEqual(("false",), flags)

    def test_negativeCases_whenSagaWithoutPersistenceOrWithModuleSchemas_thenGeneratesWithMessage(self):
        cases = {caps: message for caps, message in sa.SAGA_NEGATIVES}
        self.assertIn("saga requiere persistence", cases["core,errors,saga"])
        self.assertIn("saga no se combina con module-schemas",
                      cases["core,errors,persistence,modules,module-schemas,saga"])


class JobsWebhookMatrixTest(unittest.TestCase):
    def test_matrix_whenJobsAndWebhook_thenGeneratedTogetherWithPersistence(self):
        rows = {row[0]: row for row in sa.MATRIX}
        _, caps, flags = rows["jobs-webhook-persistence"]
        self.assertTrue({"persistence", "jobs", "webhook"} <= set(caps.split(",")))
        self.assertEqual(("false",), flags)

    def test_negativeCases_whenWithoutPersistenceOrWithModuleSchemas_thenGeneratesWithMessage(self):
        cases = {caps: message for caps, message in sa.JOBS_WEBHOOK_NEGATIVES}
        self.assertIn("jobs requiere persistence", cases["core,errors,jobs"])
        self.assertIn("webhook requiere persistence", cases["core,errors,webhook"])
        self.assertEqual(4, len(cases))


class EventSourcingMatrixTest(unittest.TestCase):
    def test_matrix_whenEventSourcing_thenGeneratedWithOutboxAndKafka(self):
        _, caps, flags = {row[0]: row for row in sa.MATRIX}["eventsourcing-outbox-kafka"]
        self.assertTrue({"persistence", "outbox", "kafka", "eventsourcing"} <= set(caps.split(",")))
        self.assertEqual(("false",), flags)

    def test_negativeCases_whenWithoutPersistenceOrWithModuleSchemas_thenGeneratesWithMessage(self):
        cases = dict(sa.EVENTSOURCING_NEGATIVES)
        self.assertIn("eventsourcing requiere persistence", cases["core,errors,eventsourcing"])
        self.assertIn("eventsourcing no se combina con module-schemas",
                      cases["core,errors,persistence,modules,module-schemas,eventsourcing"])


if __name__ == "__main__":
    unittest.main()
