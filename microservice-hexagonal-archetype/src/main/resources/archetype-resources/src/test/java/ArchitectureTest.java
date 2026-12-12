#set( $caps = ",${capabilities}," )
#set( $caps = $caps.replace(",rabbitmq,", ",jms,") )
package ${package};

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.enofex.taikai.Taikai;
import com.enofex.taikai.java.ImportsConfigurer;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaPackage;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.GeneralCodingRules;
import java.util.List;
import org.junit.jupiter.api.Test;

@AnalyzeClasses(packages = "${package}", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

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
                    .and(DescribedPredicate.not(JavaClass.Predicates.resideInAPackage("org.springframework.modulith.."))))
            .because("el dominio solo conoce las anotaciones de limites de Modulith (@NamedInterface, @ApplicationModule)");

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

#if( $caps.contains(",web-ui,") )
    // Las pantallas trabajan con DTOs de vista: el modelo de dominio no llega a api.web.
    @ArchTest
    static final ArchRule screensDoNotUseDomainModel = noClasses()
            .that()
            .resideInAPackage("..api.web..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("..domain.model..");

#end
    @ArchTest
    static final ArchRule restControllersLiveInApi = classes()
            .that()
            .areAnnotatedWith("org.springframework.web.bind.annotation.RestController")
            .should()
            .resideInAPackage("..api..");

    // RestTemplate quedo deprecado en Spring Framework 7.1: los clientes HTTP salientes usan interfaces
    // @HttpExchange sobre el RestClient del httpclient-spring-boot-starter. Ver ADR-006.
    @ArchTest
    static final ArchRule noRestTemplate = noClasses()
            .should()
            .dependOnClassesThat()
            .haveNameMatching("org\\.springframework\\..*RestTemplate(Builder|Customizer)?")
            .because("RestTemplate esta deprecado: usar @HttpExchange sobre RestClient (ADR-006)");

    @ArchTest
    static final ArchRule noFieldInjection = GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION;

    @ArchTest
    static final ArchRule noStandardStreams = GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;

    @ArchTest
    static final ArchRule noGenericExceptions = GeneralCodingRules.NO_CLASSES_SHOULD_THROW_GENERIC_EXCEPTIONS;

    @Test
    void nullMarked_whenInspectingDomainAndApplication_thenEveryPackageIsMarked() {
        List<String> unmarked = new ClassFileImporter()
                .withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages("${package}")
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
        org.assertj.core.api.Assertions.assertThat(unmarked)
                .as("paquetes sin @NullMarked en package-info.java")
                .isEmpty();
    }

    @Test
    void taikai_whenCheckingConventions_thenAllPass() {
        Taikai.builder()
                .namespace("${package}")
#if( $caps.contains(",web-ui,") )
                // HttpSecurity.build() declara throws Exception: no se puede evitar en la config de seguridad.
                .excludeClasses("${package}.infrastructure.config.WebSecurityConfig")
#end
#if( $caps.contains(",jwt-auth,") )
                // HttpSecurity.build() declara throws Exception: no se puede evitar en la config de seguridad.
                .excludeClasses("${package}.infrastructure.config.JwtSecurityConfig")
#end
#if( $caps.contains(",jwt-resource,") )
                .excludeClasses("${package}.infrastructure.config.JwtResourceSecurityConfig")
#end
#if( $caps.contains(",oidc-auth,") )
                // HttpSecurity.build() declara throws Exception: no se puede evitar en la config de seguridad.
                .excludeClasses("${package}.infrastructure.config.OidcSecurityConfig")
#end
#if( $caps.contains(",web-ui,") || $caps.contains(",jwt-auth,") || $caps.contains(",oidc-auth,") )
                // HttpSecurity.build() declara throws Exception: no se puede evitar en la config de seguridad.
                .excludeClasses("${package}.infrastructure.config.OpenSecurityConfig")
#end
                .java(java -> java.noUsageOfDeprecatedAPIs()
                        .methodsShouldNotDeclareGenericExceptions()
                        .utilityClassesShouldBeFinalAndHavePrivateConstructor()
                        .imports(ImportsConfigurer::shouldHaveNoCycles)
                        .naming(naming -> naming.constantsShouldFollowConventions()
                                .interfacesShouldNotHavePrefixI()))
                .test(test -> test.junit(junit -> junit.classesShouldBePackagePrivate(
                        JavaClass.Predicates.simpleNameEndingWith("Test")
                                .or(JavaClass.Predicates.simpleNameEndingWith("Tests")))
                        .classesShouldNotBeAnnotatedWithDisabled()
                        .methodsShouldNotBeAnnotatedWithDisabled()))
                .spring(spring -> spring.noAutowiredFields()
                        .boot(boot -> boot.applicationClassShouldResideInPackage("${package}"))
                        .configurations(config -> config.namesShouldMatch(".+(Config|Guard)"))
                        .controllers(controllers -> controllers.namesShouldEndWithController()
                                .shouldNotDependOnOtherControllers())
                        .repositories(repositories -> repositories.shouldNotDependOnServices()))
                .build()
                .checkAll();
    }
}
