#set( $caps = ",${capabilities}," )
#set( $caps = $caps.replace(",rabbitmq,", ",jms,") )
package ${package};

#if( $caps.contains(",web-ui,") )
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

#end
import com.nacionservicios.emv.testing.architecture.HexagonalRules;
import com.nacionservicios.emv.testing.architecture.PlatformTaikai;
#if( $caps.contains(",web-ui,") )
import com.tngtech.archunit.lang.ArchRule;
#end
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.junit.ArchTests;
import org.junit.jupiter.api.Test;

@AnalyzeClasses(packages = "${package}", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchTests hexagonal = ArchTests.in(HexagonalRules.class);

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
    @Test
    void nullMarked_whenInspectingDomainAndApplication_thenEveryPackageIsMarked() {
        HexagonalRules.assertNullMarked("${package}");
    }

    @Test
    void taikai_whenCheckingConventions_thenAllPass() {
        // HttpSecurity.build() declara throws Exception: las configs de seguridad quedan fuera de la regla.
        PlatformTaikai.check("${package}", ".+(Config|Guard)"
#if( $caps.contains(",web-ui,") )
                , "${package}.infrastructure.config.WebSecurityConfig"
#end
#if( $caps.contains(",jwt-auth,") )
                , "${package}.infrastructure.config.JwtSecurityConfig"
#end
#if( $caps.contains(",oidc-auth,") )
                , "${package}.infrastructure.config.OidcSecurityConfig"
#end
#if( $caps.contains(",web-ui,") || $caps.contains(",jwt-auth,") || $caps.contains(",oidc-auth,") )
                , "${package}.infrastructure.config.OpenSecurityConfig"
#end
        );
    }
}
