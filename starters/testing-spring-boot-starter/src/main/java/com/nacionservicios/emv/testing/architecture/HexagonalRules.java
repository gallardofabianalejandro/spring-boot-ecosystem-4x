package com.nacionservicios.emv.testing.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaPackage;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.library.GeneralCodingRules;
import java.util.List;
import java.util.Optional;

/**
 * Reglas hexagonales del ecosistema. Uso en el servicio:
 * <pre>{@code
 * @AnalyzeClasses(packages = "com.acme.x", importOptions = ImportOption.DoNotIncludeTests.class)
 * class ArchitectureTest {
 *     @ArchTest static final ArchTests hexagonal = ArchTests.in(HexagonalRules.class);
 * }
 * }</pre>
 */
public final class HexagonalRules {

    private static final String MODULITH = "org.springframework.modulith..";

    private static final String CACHEABLE = "org.springframework.cache.annotation.Cacheable";

    private HexagonalRules() {
    }

    private static ArchCondition<JavaMethod> declareKey() {
        return new ArchCondition<>("declare 'key' o 'keyGenerator' en @Cacheable") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                var cacheable = method.getAnnotationOfType(CACHEABLE);
                boolean declared = hasText(cacheable.tryGetExplicitlyDeclaredProperty("key"))
                        || hasText(cacheable.tryGetExplicitlyDeclaredProperty("keyGenerator"));
                events.add(new SimpleConditionEvent(method, declared,
                        method.getFullName() + " usa @Cacheable sin key ni keyGenerator explicitos"));
            }
        };
    }

    private static boolean hasText(Optional<Object> value) {
        return value.filter(String.class::isInstance).map(String.class::cast).filter(s -> !s.isBlank()).isPresent();
    }

    @ArchTest
    static final ArchRule domainIsIsolated = noClasses()
            .that()
            .resideInAPackage("..domain..")
            .should()
            .dependOnClassesThat(JavaClass.Predicates.resideInAnyPackage(
                            "..application..",
                            "..infrastructure..",
                            "..api..",
                            "org.springframework..",
                            "jakarta.persistence..",
                            "lombok..")
                    .and(DescribedPredicate.not(JavaClass.Predicates.resideInAPackage(MODULITH))))
            .because("el dominio solo conoce las anotaciones de limites de Modulith");

    @ArchTest
    static final ArchRule applicationOnlyDependsOnDomain = noClasses()
            .that()
            .resideInAPackage("..application..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("..infrastructure..", "..api..");

    @ArchTest
    static final ArchRule entitiesLiveInInfrastructure = noClasses()
            .that()
            .areAnnotatedWith("jakarta.persistence.Entity")
            .should()
            .resideOutsideOfPackage("..infrastructure.persistence..");

    @ArchTest
    static final ArchRule restControllersLiveInApi = classes()
            .that()
            .areAnnotatedWith("org.springframework.web.bind.annotation.RestController")
            .should()
            .resideInAPackage("..api..");

    @ArchTest
    static final ArchRule noRestTemplate = noClasses()
            .should()
            .dependOnClassesThat()
            .haveNameMatching("org\\.springframework\\..*RestTemplate(Builder|Customizer)?")
            .because("RestTemplate esta deprecado: usar @HttpExchange sobre RestClient");

    @ArchTest
    static final ArchRule cacheableDeclaresExplicitKey = methods()
            .that()
            .areAnnotatedWith(CACHEABLE)
            .should(declareKey())
            .allowEmptyShould(true)
            .because("la key por defecto usa todos los parametros: sin key explicita, la entrada puede no tener dueno");

    @ArchTest
    static final ArchRule noFieldInjection = GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION;

    @ArchTest
    static final ArchRule noStandardStreams = GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;

    @ArchTest
    static final ArchRule noGenericExceptions = GeneralCodingRules.NO_CLASSES_SHOULD_THROW_GENERIC_EXCEPTIONS;

    /** Paquetes de domain y application sin {@code @NullMarked} en su package-info. */
    public static List<String> unmarkedPackages(String basePackage) {
        return unmarkedPackages(basePackage, new ImportOption.DoNotIncludeTests());
    }

    /** Variante con opciones de importacion propias (p. ej. incluir tests para probar la regla). */
    public static List<String> unmarkedPackages(String basePackage, ImportOption option) {
        return new ClassFileImporter()
                .withImportOption(option)
                .importPackages(basePackage)
                .stream()
                .filter(type -> type.getPackageName().matches(".*\\.(domain|application)(\\..*)?"))
                .map(JavaClass::getPackage)
                .distinct()
                .filter(pkg -> pkg.tryGetPackageInfo()
                        .map(info -> !info.isAnnotatedWith("org.jspecify.annotations.NullMarked"))
                        .orElse(true))
                .map(JavaPackage::getName)
                .sorted()
                .toList();
    }

    /** Falla si algun paquete de domain o application no esta marcado {@code @NullMarked}. */
    public static void assertNullMarked(String basePackage) {
        assertNullMarked(basePackage, new ImportOption.DoNotIncludeTests());
    }

    public static void assertNullMarked(String basePackage, ImportOption option) {
        List<String> unmarked = unmarkedPackages(basePackage, option);
        if (!unmarked.isEmpty()) {
            throw new AssertionError("paquetes sin @NullMarked en package-info.java: " + unmarked);
        }
    }
}
