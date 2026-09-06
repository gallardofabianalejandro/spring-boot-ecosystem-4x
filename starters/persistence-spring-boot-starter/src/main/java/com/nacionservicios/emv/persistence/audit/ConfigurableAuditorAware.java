package com.nacionservicios.emv.persistence.audit;

import org.springframework.data.domain.AuditorAware;

import java.util.Optional;

/**
 * Reemplaza el {@code AuditAwareImpl} triplicado en accounts/cards/loans de
 * easybytesAccounts (idéntico salvo el string del actor, ej. "ACCOUNTS_MS").
 * El nombre del actor se resuelve una sola vez, vía
 * {@code spring.application.name}, en el {@code @Bean} factory method de
 * {@code PersistenceAutoConfiguration}.
 */
public class ConfigurableAuditorAware implements AuditorAware<String> {

    private final String applicationName;

    public ConfigurableAuditorAware(String applicationName) {
        this.applicationName = applicationName;
    }

    @Override
    public Optional<String> getCurrentAuditor() {
        return Optional.of(applicationName);
    }
}
