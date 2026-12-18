package com.nacionservicios.emv.testing.architecture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

class HexagonalRulesTest {

    private static final String GOOD = "com.nacionservicios.emv.testing.fixtures.good";
    private static final ImportOption ALL = location -> true;
    private static final String BAD = "com.nacionservicios.emv.testing.fixtures.bad";
    private static final String GOOD_CACHE = "com.nacionservicios.emv.testing.fixtures.cache.good";
    private static final String BAD_CACHE = "com.nacionservicios.emv.testing.fixtures.cache.bad";

    @Test
    void domainIsIsolated_whenDomainOnlyUsesItself_thenPasses() {
        var classes = new ClassFileImporter().importPackages(GOOD);

        assertThatCode(() -> HexagonalRules.domainIsIsolated.check(classes)).doesNotThrowAnyException();
        assertThatCode(() -> HexagonalRules.applicationOnlyDependsOnDomain.check(classes)).doesNotThrowAnyException();
    }

    @Test
    void domainIsIsolated_whenDomainDependsOnApplication_thenFails() {
        var classes = new ClassFileImporter().importPackages(BAD);

        assertThatThrownBy(() -> HexagonalRules.domainIsIsolated.check(classes)).isInstanceOf(AssertionError.class);
    }

    @Test
    void unmarkedPackages_whenAllMarked_thenEmpty() {
        assertThat(HexagonalRules.unmarkedPackages(GOOD, ALL)).isEmpty();
        assertThatCode(() -> HexagonalRules.assertNullMarked(GOOD, ALL)).doesNotThrowAnyException();
    }

    @Test
    void assertNullMarked_whenPackageHasNoMarker_thenListsIt() {
        assertThatThrownBy(() -> HexagonalRules.assertNullMarked(BAD, ALL))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("fixtures.bad.domain")
                .hasMessageContaining("fixtures.bad.application");
    }

    @Test
    void cacheableDeclaresExplicitKey_whenKeyOrKeyGeneratorDeclared_thenPasses() {
        var classes = new ClassFileImporter().importPackages(GOOD_CACHE);

        assertThatCode(() -> HexagonalRules.cacheableDeclaresExplicitKey.check(classes)).doesNotThrowAnyException();
    }

    @Test
    void cacheableDeclaresExplicitKey_whenKeyIsMissing_thenFailsNamingTheMethod() {
        var classes = new ClassFileImporter().importPackages(BAD_CACHE);

        assertThatThrownBy(() -> HexagonalRules.cacheableDeclaresExplicitKey.check(classes))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("BadCache.byId");
    }

    @Test
    void cacheableDeclaresExplicitKey_whenNoCacheableMethods_thenPasses() {
        var classes = new ClassFileImporter().importPackages(GOOD);

        assertThatCode(() -> HexagonalRules.cacheableDeclaresExplicitKey.check(classes)).doesNotThrowAnyException();
    }
}
