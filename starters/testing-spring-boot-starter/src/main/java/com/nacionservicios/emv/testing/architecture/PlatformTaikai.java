package com.nacionservicios.emv.testing.architecture;

import com.enofex.taikai.Taikai;
import com.enofex.taikai.java.ImportsConfigurer;
import com.tngtech.archunit.core.domain.JavaClass;

/** Convenciones Taikai del ecosistema (Java, tests JUnit y Spring) en una sola llamada. */
public final class PlatformTaikai {

    private PlatformTaikai() {
    }

    /**
     * @param namespace paquete raiz del servicio (tambien el de la clase Application)
     * @param configNameRegex nombres validos de las clases de configuracion, p. ej. {@code ".+(Config|Guard)"}
     */
    public static void check(String namespace, String configNameRegex) {
        Taikai.builder()
                .namespace(namespace)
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
                        .boot(boot -> boot.applicationClassShouldResideInPackage(namespace))
                        .configurations(config -> config.namesShouldMatch(configNameRegex))
                        .controllers(controllers -> controllers.namesShouldEndWithController()
                                .shouldNotDependOnOtherControllers())
                        .repositories(repositories -> repositories.shouldNotDependOnServices()))
                .build()
                .checkAll();
    }
}
