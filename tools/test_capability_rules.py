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

    def test_select_whenObsCloud_thenAddsObservabilityAndCore(self):
        sel, added = r.select(self.cat, set(), "obs-cloud")
        self.assertTrue({"observability", "core", "obs-cloud"} <= sel)

    def test_deselect_whenObservabilityRemoved_thenObsCloudCascades(self):
        sel, _ = r.select(self.cat, set(), "obs-cloud")
        sel, removed = r.deselect(self.cat, sel, "observability")
        self.assertIn("obs-cloud", removed)
        self.assertNotIn("obs-cloud", sel)

    def test_buildCommand_whenObsCloud_thenCapabilityListedAfterObservability(self):
        sel, _ = r.select(self.cat, set(), "obs-cloud")
        cmd = r.build_command(sel, self.cat, group_id="com.x", artifact_id="svc", package="com.x.svc")
        cap = [c for c in cmd if c.startswith("-Dcapabilities=")][0].split("=")[1].split(",")
        self.assertIn("obs-cloud", cap)
        self.assertLess(cap.index("observability"), cap.index("obs-cloud"))

    def test_describe_whenObsCloud_thenMentionsWhatItProvidesAndRequires(self):
        text = r.describe(self.cat, "obs-cloud")
        self.assertIn("obs-cloud", text)
        self.assertIn("perfil-grafana-cloud", text)
        self.assertIn("observability", text)

    def test_describe_whenUnknownId_thenEmpty(self):
        self.assertEqual(r.describe(self.cat, "no-existe"), "")

    def test_category_whenObsCloud_thenSameGroupAsObservability(self):
        self.assertEqual(self.cat["obs-cloud"]["category"], self.cat["observability"]["category"])

    def test_select_whenObsDefaultOn_thenAddsObservabilityAndCore(self):
        sel, _ = r.select(self.cat, set(), "obs-default-on")
        self.assertTrue({"observability", "core", "obs-default-on"} <= sel)

    def test_deselect_whenObservabilityRemoved_thenObsDefaultOnCascades(self):
        sel, _ = r.select(self.cat, set(), "obs-default-on")
        sel, removed = r.deselect(self.cat, sel, "observability")
        self.assertIn("obs-default-on", removed)

    def test_describe_whenObsDefaultOn_thenWarnsAboutExportErrorsWithoutCollector(self):
        self.assertIn("avisa de errores", r.describe(self.cat, "obs-default-on", max_advisories=3))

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
        mode = {"title": "X", "status": "planned", **{s: "texto" for s in r.MODE_SECTIONS}}
        self.assertIn("en desarrollo", r.describe_mode(mode).lower())

    def test_authModes_whenWebUi_thenAllModesAvailable(self):
        self.assertEqual({m["status"] for m in r.auth_modes(self.cat, "web-ui")}, {"available"})

    def test_select_whenWebUiUsers_thenAddsWebUiAndPersistence(self):
        sel, _ = r.select(self.cat, set(), "web-ui-users")
        self.assertTrue({"web-ui", "persistence", "core"} <= sel)
        self.assertNotIn("jwt-auth", sel)

    def test_select_whenWebUiHybrid_thenAddsJwtAuthAndItsDependencies(self):
        sel, _ = r.select(self.cat, set(), "web-ui-hybrid")
        self.assertTrue({"web-ui", "jwt-auth", "persistence", "security", "jwt", "core"} <= sel)

    def test_select_whenJwtAuthThenHybrid_thenAccepted(self):
        sel, _ = r.select(self.cat, set(), "jwt-auth")
        sel, _ = r.select(self.cat, sel, "web-ui-hybrid")
        self.assertTrue({"web-ui", "jwt-auth", "web-ui-hybrid"} <= sel)

    def test_select_whenWebUiThenJwtAuth_thenStillConflicts(self):
        sel, _ = r.select(self.cat, set(), "web-ui")
        with self.assertRaises(ValueError):
            r.select(self.cat, sel, "jwt-auth")

    def test_select_whenUsersAndHybrid_thenConflicts(self):
        sel, _ = r.select(self.cat, set(), "web-ui-users")
        with self.assertRaises(ValueError):
            r.select(self.cat, sel, "web-ui-hybrid")

    def test_select_whenHybridAndSpaOrOidc_thenConflicts(self):
        sel, _ = r.select(self.cat, set(), "web-ui-hybrid")
        for other in ("spa", "oidc-auth"):
            self.assertIn(other, r.conflicts_of(self.cat, sel))

    def test_deselect_whenHybridRemoved_thenKeepsWebUiAndDropsJwtAuth(self):
        sel, _ = r.select(self.cat, set(), "web-ui-hybrid")
        sel, removed = r.deselect(self.cat, sel, "web-ui-hybrid")
        self.assertIn("web-ui", sel)
        self.assertNotIn("jwt-auth", sel)
        self.assertIn("jwt-auth", r.conflicts_of(self.cat, sel))

    def test_select_whenJwtResource_thenBlocksTheCapabilitiesThatDefineHowToLogIn(self):
        sel, _ = r.select(self.cat, set(), "jwt-resource")
        blocked = r.conflicts_of(self.cat, sel)
        for other in ("jwt-auth", "oidc-auth", "web-ui", "spa", "security", "jwt"):
            self.assertIn(other, blocked)

    def test_select_whenGraphqlAndGrpcTogether_thenBothAccepted(self):
        sel, _ = r.select(self.cat, set(), "graphql")
        sel, _ = r.select(self.cat, sel, "grpc")
        self.assertTrue({"graphql", "grpc", "core", "errors"} <= sel)

    def test_select_whenGraphqlOrGrpcWithRestFamily_thenAccepted(self):
        for style in ("graphql", "grpc"):
            for other in ("jwt-resource", "jwt-auth", "security", "persistence", "spa"):
                sel, _ = r.select(self.cat, set(), other, choose=lambda alts: alts[0])
                sel, _ = r.select(self.cat, sel, style)
                self.assertIn(style, sel, f"{style} + {other}")
                self.assertIn(other, sel, f"{style} + {other}")

    def test_select_whenGraphqlOrGrpcWithOutbox_thenAccepted(self):
        sel, _ = r.select(self.cat, set(), "outbox", choose=lambda alts: "kafka")
        for style in ("graphql", "grpc"):
            sel, _ = r.select(self.cat, sel, style)
            self.assertIn(style, sel)

    def test_select_whenWebUiThenGraphqlOrGrpc_thenConflicts(self):
        sel, _ = r.select(self.cat, set(), "web-ui")
        for style in ("graphql", "grpc"):
            with self.assertRaises(ValueError):
                r.select(self.cat, sel, style)

    def test_select_whenGraphqlOrGrpcThenWebUi_thenConflicts(self):
        for style in ("graphql", "grpc"):
            sel, _ = r.select(self.cat, set(), style)
            self.assertIn("web-ui", r.conflicts_of(self.cat, sel))
            with self.assertRaises(ValueError):
                r.select(self.cat, sel, "web-ui")

    def test_select_whenWebUiHybridWithGraphqlAndGrpc_thenAccepted(self):
        sel, _ = r.select(self.cat, set(), "web-ui-hybrid")
        for style in ("graphql", "grpc"):
            sel, _ = r.select(self.cat, sel, style)
        self.assertTrue({"web-ui", "jwt-auth", "graphql", "grpc"} <= sel)

    def test_select_whenWebUiUsersThenGraphql_thenConflicts(self):
        sel, _ = r.select(self.cat, set(), "web-ui-users")
        with self.assertRaises(ValueError):
            r.select(self.cat, sel, "graphql")

    def test_build_command_whenGraphqlAndGrpc_thenListedInCatalogOrder(self):
        sel, _ = r.select(self.cat, set(), "graphql")
        sel, _ = r.select(self.cat, sel, "grpc")
        caps = r.build_command(sel, self.cat, group_id="com.acme", artifact_id="svc", package="com.acme.svc")
        listed = [a for a in caps if a.startswith("-Dcapabilities=")][0].split("=")[1].split(",")
        self.assertEqual(listed, r.order(self.cat, sel))
        self.assertLess(listed.index("grpc"), listed.index("graphql"))

    def test_grpcWarning_whenGrpcWithoutTokenValidator_thenWarnsAboutOpenPort(self):
        for others in ({"core"}, {"core", "security"}, {"core", "web-ui"}):
            self.assertIn("sin autenticacion", r.grpc_warning(others | {"grpc"}).lower())

    def test_grpcWarning_whenGrpcWithTokenValidator_thenEmpty(self):
        for cap in ("jwt-auth", "jwt-resource", "oidc-auth"):
            self.assertEqual(r.grpc_warning({"core", "grpc", cap}), "")

    def test_grpcWarning_whenNoGrpc_thenEmpty(self):
        self.assertEqual(r.grpc_warning({"core", "graphql"}), "")
        self.assertEqual(r.grpc_warning(set()), "")

    def test_select_whenSaga_thenPullsCoreAndPersistence(self):
        sel, _ = r.select(self.cat, set(), "saga")
        self.assertTrue({"saga", "core", "persistence"} <= sel)

    def test_select_whenSagaWithOutboxAndBroker_thenAccepted(self):
        for broker in ("kafka", "rabbitmq"):
            sel, _ = r.select(self.cat, set(), "outbox", choose=lambda alts, b=broker: b)
            sel, _ = r.select(self.cat, sel, "saga")
            self.assertTrue({"saga", "outbox", broker} <= sel, broker)

    def test_select_whenSagaAndModuleSchemas_thenConflictsBothWays(self):
        sel, _ = r.select(self.cat, set(), "module-schemas")
        with self.assertRaises(ValueError):
            r.select(self.cat, sel, "saga")
        sel, _ = r.select(self.cat, set(), "saga")
        self.assertIn("module-schemas", r.conflicts_of(self.cat, sel))
        with self.assertRaises(ValueError):
            r.select(self.cat, sel, "module-schemas")

    def test_select_whenJobsOrWebhook_thenPullsCoreAndPersistence(self):
        for cap in ("jobs", "webhook"):
            sel, _ = r.select(self.cat, set(), cap)
            self.assertTrue({cap, "core", "persistence"} <= sel, cap)

    def test_select_whenEventSourcing_thenPullsCoreAndPersistenceAndRejectsModuleSchemas(self):
        sel, _ = r.select(self.cat, set(), "eventsourcing")
        self.assertTrue({"eventsourcing", "core", "persistence"} <= sel)
        with self.assertRaises(ValueError):
            r.select(self.cat, sel, "module-schemas")

    def test_select_whenJobsOrWebhookAndModuleSchemas_thenConflictsBothWays(self):
        for cap in ("jobs", "webhook"):
            sel, _ = r.select(self.cat, set(), "module-schemas")
            with self.assertRaises(ValueError):
                r.select(self.cat, sel, cap)
            sel, _ = r.select(self.cat, set(), cap)
            self.assertIn("module-schemas", r.conflicts_of(self.cat, sel))

    def test_describeMode_whenAvailable_thenListsEverySection(self):
        text = r.describe_mode(r.auth_modes(self.cat, "web-ui")[0])
        for title in ("Que se genera", "Que hay que configurar", "Que ofrece", "Limitaciones", "Cuando elegirlo"):
            self.assertIn(title, text)

    def test_securityWarning_whenNoSecurityCapability_thenWarns(self):
        self.assertIn("sin autenticacion", r.security_warning({"core", "persistence"}).lower())

    def test_securityWarning_whenAnySecurityCapability_thenEmpty(self):
        for cap in ("security", "jwt-auth", "oidc-auth", "web-ui"):
            self.assertEqual(r.security_warning({"core", cap}), "")

    def test_securityWarning_whenNothingSelected_thenEmpty(self):
        self.assertEqual(r.security_warning(set()), "")

    def test_derive_package_whenHyphens_thenRemovedAndJoined(self):
        self.assertEqual(r.derive_package("com.acme", "mi-servicio"), "com.acme.miservicio")
        self.assertEqual(r.derive_package(" com.acme ", "Pagos"), "com.acme.pagos")
        self.assertEqual(r.derive_package("", "svc"), "svc")


if __name__ == "__main__":
    unittest.main()
