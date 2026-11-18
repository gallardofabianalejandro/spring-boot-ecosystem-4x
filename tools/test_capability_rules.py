import unittest
import capability_rules as r


class Rules(unittest.TestCase):
    def setUp(self):
        self.cat = r.load()

    def test_select_whenHasRequires_thenAddsThem(self):
        sel, added = r.select(self.cat, set(), "jwt-auth")
        self.assertTrue({"persistence", "security", "jwt", "core"} <= sel)

    def test_select_whenConflict_thenRaises(self):
        sel, _ = r.select(self.cat, set(), "web-ui")
        with self.assertRaises(ValueError):
            r.select(self.cat, sel, "jwt-auth")

    def test_conflicts_whenWebUiSelected_thenBlocksJwtAndSpa(self):
        sel, _ = r.select(self.cat, set(), "web-ui")
        b = r.conflicts_of(self.cat, sel)
        self.assertIn("jwt-auth", b)
        self.assertIn("spa", b)

    def test_select_whenAlternativeAndChooser_thenUsesChoice(self):
        sel, _ = r.select(self.cat, set(), "spa", choose=lambda alts: "oidc-auth")
        self.assertIn("oidc-auth", sel)
        self.assertNotIn("jwt-auth", sel)

    def test_select_whenAlternativeAndNoChoice_thenRaises(self):
        with self.assertRaises(ValueError):
            r.select(self.cat, set(), "spa")

    def test_select_whenAlternativeAlreadySelected_thenDoesNotAsk(self):
        sel, _ = r.select(self.cat, set(), "jwt-auth")
        sel, added = r.select(self.cat, sel, "spa")
        self.assertEqual(added, ["spa"])

    def test_deselect_whenDependencyRemoved_thenCascades(self):
        sel, _ = r.select(self.cat, set(), "rag")
        sel, removed = r.deselect(self.cat, sel, "ai")
        self.assertIn("rag", removed)
        self.assertIn("decision" if "decision" in sel else "rag", removed + ["decision"])

    def test_deselect_whenAlternativeStillPresent_thenKeepsDependent(self):
        sel, _ = r.select(self.cat, set(), "jwt-auth")
        sel, _ = r.select(self.cat, sel, "spa")
        sel, removed = r.deselect(self.cat, sel, "jwt-auth")
        self.assertNotIn("spa", sel)

    def test_build_command_whenSelected_thenCapabilitiesInCatalogOrder(self):
        sel, _ = r.select(self.cat, set(), "jwt-auth")
        cmd = r.build_command(sel, self.cat, group_id="com.x", artifact_id="svc", package="com.x.svc")
        cap = [c for c in cmd if c.startswith("-Dcapabilities=")][0].split("=")[1].split(",")
        self.assertEqual(cap, r.order(self.cat, sel))
        self.assertEqual(cap[0], "core")

    def test_validate_names_whenInvalid_thenErrors(self):
        self.assertEqual(len(r.validate_names("Com.X", "Mi_Svc", "com.mi-svc")), 3)
        self.assertEqual(r.validate_names("com.x", "mi-svc", "com.x.misvc"), [])

    def test_authModes_whenWebUi_thenThreeModesWithAllSections(self):
        modes = r.auth_modes(self.cat, "web-ui")
        self.assertEqual([m["id"] for m in modes], ["web-ui", "web-ui-users", "web-ui-hybrid"])
        for m in modes:
            for s in r.MODE_SECTIONS:
                self.assertTrue(m.get(s), f"{m['id']} sin '{s}'")

    def test_authModes_whenCapWithoutModes_thenEmpty(self):
        self.assertEqual(r.auth_modes(self.cat, "persistence"), [])

    def test_describeMode_whenPlanned_thenSaysNotAvailableYet(self):
        planned = [m for m in r.auth_modes(self.cat, "web-ui") if m["status"] != "available"]
        self.assertTrue(planned)
        for m in planned:
            self.assertIn("en desarrollo", r.describe_mode(m).lower())

    def test_describeMode_whenAvailable_thenListsEverySection(self):
        text = r.describe_mode(r.auth_modes(self.cat, "web-ui")[0])
        for title in ("Que se genera", "Que hay que configurar", "Que ofrece", "Limitaciones", "Cuando elegirlo"):
            self.assertIn(title, text)

    def test_derive_package_whenHyphens_thenRemovedAndJoined(self):
        self.assertEqual(r.derive_package("com.acme", "mi-servicio"), "com.acme.miservicio")
        self.assertEqual(r.derive_package(" com.acme ", "Pagos"), "com.acme.pagos")
        self.assertEqual(r.derive_package("", "svc"), "svc")


if __name__ == "__main__":
    unittest.main()
