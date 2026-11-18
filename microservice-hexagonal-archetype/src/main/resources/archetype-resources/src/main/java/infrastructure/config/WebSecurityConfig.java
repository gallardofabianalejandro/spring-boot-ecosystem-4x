#set( $caps = ",${capabilities}," )
#set( $caps = $caps.replace(",rabbitmq,", ",jms,") )
#set( $hybrid = $caps.contains(",web-ui-hybrid,") )
#set( $webDb = $hybrid || $caps.contains(",web-ui-users,") )
package ${package}.infrastructure.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
#if( $hybrid )
import org.springframework.core.annotation.Order;
#end
#if( !$hybrid )
import org.springframework.security.config.Customizer;
#end
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
#if( $webDb )
import ${package}.domain.port.out.UserRepository;
import ${package}.infrastructure.security.DatabaseUserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
#else
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
#end
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

#if( $hybrid )
/** Cadena de las pantallas: formulario y sesion. /api/** la atiende la cadena JWT (JwtSecurityConfig, orden 1). */
#end
@Configuration
@ConditionalOnProperty(prefix = "app.auth", name = "enabled", havingValue = "true", matchIfMissing = true)
#if( $webDb && !$hybrid )
@EnableConfigurationProperties(AuthProperties.class)
#elseif( !$webDb )
@EnableConfigurationProperties(WebProperties.class)
#end
public class WebSecurityConfig {

    @Bean
#if( $hybrid )
    @Order(2)
#end
    SecurityFilterChain webFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(auth -> auth.requestMatchers(
#if( $webDb )
                                "/", "/login", "/register", "/error", "/webjars/**", "/actuator/health/**", "/actuator/info")
#else
                                "/", "/login", "/error", "/webjars/**", "/actuator/health/**", "/actuator/info")
#end
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .formLogin(form -> form.loginPage("/login").defaultSuccessUrl("/dashboard", true))
#if( $hybrid )
                .logout(logout -> logout.logoutSuccessUrl("/login?logout"));
#else
                .logout(logout -> logout.logoutSuccessUrl("/login?logout"))
                .httpBasic(Customizer.withDefaults())
                .csrf(csrf -> csrf.ignoringRequestMatchers("/api/**"));
#end
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
#if( $webDb )
        return new BCryptPasswordEncoder();
#else
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
#end
    }

    @Bean
#if( $webDb )
    UserDetailsService userDetailsService(UserRepository users) {
        return new DatabaseUserDetailsService(users);
    }
#else
    UserDetailsService userDetailsService(WebProperties properties, PasswordEncoder encoder) {
        var user = User.withUsername(properties.username())
                .password(encoder.encode(properties.password()))
                .roles("ADMIN")
                .build();
        return new InMemoryUserDetailsManager(user);
    }
#end
}
