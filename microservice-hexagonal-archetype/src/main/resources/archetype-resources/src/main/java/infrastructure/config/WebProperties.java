package ${package}.infrastructure.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Usuario de la interfaz web y de /api/** (HTTP Basic). La clave es obligatoria: no hay default fuera de `local`. */
@ConfigurationProperties(prefix = "app.web")
@Validated
public record WebProperties(@NotBlank String username, @NotBlank String password) {}
