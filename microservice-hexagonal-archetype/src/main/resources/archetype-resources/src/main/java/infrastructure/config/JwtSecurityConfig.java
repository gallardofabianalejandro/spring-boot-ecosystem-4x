#set( $caps = ",${capabilities}," )
#set( $caps = $caps.replace(",rabbitmq,", ",jms,") )
#set( $hybrid = $caps.contains(",web-ui-hybrid,") )
package ${package}.infrastructure.config;

import com.nacionservicios.emv.jwt.autoconfigure.JwtProperties;
import com.nacionservicios.emv.jwt.filter.JwtAuthFilter;
#if( $caps.contains(",spa,") )
import com.nacionservicios.emv.jwt.token.JwtTokenService;
import jakarta.servlet.http.HttpServletRequest;
#end
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
#if( $hybrid )
import org.springframework.core.annotation.Order;
#end
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
#if( !$hybrid )
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
#end
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/** Cadena stateless: access token en Authorization: Bearer; el refresh viaja en cookie HttpOnly. */
@Configuration
@ConditionalOnProperty(prefix = "app.auth", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(AuthProperties.class)
public class JwtSecurityConfig {

    @Bean
#if( $hybrid )
    @Order(1)
#end
    SecurityFilterChain jwtFilterChain(HttpSecurity http, JwtAuthFilter jwtAuthFilter, JwtProperties jwt)
            throws Exception {
#if( $hybrid )
#if( $caps.contains(",graphql,") )
        http.securityMatcher("/api/**", "/graphql/**");
#else
        http.securityMatcher("/api/**");
#end
#end
        http.csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.requestMatchers(jwt.excludedPaths().toArray(String[]::new))
                        .permitAll()
                        .requestMatchers("/error", "/actuator/health/**", "/actuator/info")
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
                .exceptionHandling(ex -> ex.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

#if( $caps.contains(",spa,") )
    /** Con SPA el filtro solo actua sobre /api/ (y /graphql): el HTML y los assets se sirven sin token. */
    @Bean
    JwtAuthFilter jwtAuthFilter(JwtTokenService tokens, JwtProperties jwt) {
        return new JwtAuthFilter(tokens, jwt.excludedPaths()) {
            @Override
            protected boolean shouldNotFilter(HttpServletRequest request) {
#if( $caps.contains(",graphql,") )
                var uri = request.getRequestURI();
                return !(uri.startsWith("/api/") || uri.startsWith("/graphql")) || super.shouldNotFilter(request);
#else
                return !request.getRequestURI().startsWith("/api/") || super.shouldNotFilter(request);
#end
            }
        };
    }

#end
#if( !$hybrid )
    /**
     * Las credenciales las valida AuthUseCaseImpl, no Spring Security. Declarar este bean evita que Boot cree su
     * usuario por defecto con contraseña aleatoria (que ni se usa ni debería existir).
     */
    @Bean
    UserDetailsService noUserDetailsService() {
        return username -> {
            throw new UsernameNotFoundException("Autenticación por usuario/contraseña no disponible aquí");
        };
    }

#end
    /**
     * El filtro vive solo dentro de la cadena de seguridad. Si Boot además lo registrara como filtro de servlet,
     * correría fuera de la cadena y el contexto de seguridad que arma se perdería.
     */
    @Bean
    FilterRegistrationBean<JwtAuthFilter> jwtAuthFilterRegistration(JwtAuthFilter filter) {
        var registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}
