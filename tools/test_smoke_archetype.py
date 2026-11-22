"""Pruebas de smoke_archetype (armado de comandos). Correr: python tools/test_smoke_archetype.py"""
import pathlib
import sys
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

    def test_verifyCmd_whenLocalRepo_thenIsolated(self):
        self.assertEqual(["mvn", "-B", "-ntp", "-Dmaven.repo.local=/x/m2", "verify"], sa.verify_cmd("mvn", "/x/m2"))


if __name__ == "__main__":
    unittest.main()
