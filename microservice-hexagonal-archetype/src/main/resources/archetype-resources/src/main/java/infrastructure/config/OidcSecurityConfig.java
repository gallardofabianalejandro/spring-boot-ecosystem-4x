#set( $caps = ",${capabilities}," )
#set( $caps = $caps.replace(",rabbitmq,", ",jms,") )
package ${package}.infrastructure.config;

import com.nacionservicios.emv.oidc.converter.OidcJwtAuthenticationConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/** Servicio como resource server: valida el Bearer contra el proveedor OIDC (issuer-uri) y lee los roles del token. */
@Configuration
@ConditionalOnProperty(prefix = "app.auth", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(OidcClientProperties.class)
public class OidcSecurityConfig {

    @Bean
    SecurityFilterChain oidcFilterChain(HttpSecurity http, OidcJwtAuthenticationConverter converter) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.requestMatchers(
                                "/error", "/actuator/health/**", "/actuator/info", "/api/auth/config",
                                "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**")
                        .permitAll()
#if( $caps.contains(",spa,") )
                        // El shell del SPA y sus assets son publicos; la API sigue protegida.
#if( $caps.contains(",graphql,") )
                        .requestMatchers("/api/**", "/graphql/**")
#else
                        .requestMatchers("/api/**")
#end
                        .authenticated()
                        .anyRequest()
                        .permitAll())
#else
                        .anyRequest()
                        .authenticated())
#end
                .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)));
        return http.build();
    }
}
