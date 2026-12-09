package ${package};

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/**
 * Un modulo solo se usa desde afuera por su modelo de dominio y sus puertos de entrada (domain.model y domain.port.in,
 * que se exponen con @NamedInterface). Entidades JPA, adaptadores, controllers y excepciones quedan adentro.
 */
class ModuleBoundariesTest {

    private static final String BASE = "${package}";

    @Test
    void modules_whenUsingEachOther_thenOnlyThroughDomainModelAndInboundPorts() {
        var classes = new ClassFileImporter()
                .withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages(BASE);
        var modules = classes.stream()
                .map(JavaClass::getPackageName)
                .filter(name -> name.startsWith(BASE + "."))
                .map(name -> name.substring(BASE.length() + 1).split("\\.")[0])
                .filter(name -> !name.equals("shared"))
                .distinct()
                .toList();
        assertThat(modules).isNotEmpty();
        for (String module : modules) {
            var prefix = BASE + "." + module;
            noClasses()
                    .that()
                    .resideOutsideOfPackage(prefix + "..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(
                            prefix + ".infrastructure..",
                            prefix + ".api..",
                            prefix + ".application..",
                            prefix + ".domain.port.out..",
                            prefix + ".domain.exception..")
                    .because("el modulo '" + module + "' solo expone domain.model y domain.port.in")
                    .check(classes);
        }
    }
}
