package com.nacionservicios.emv.pubsub.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.core.annotation.MergedAnnotations;

class PubsubAutoConfigurationOrderTest {

    @Test
    void autoConfiguration_whenOutboxIsPresent_thenDeclaresItRunsBeforeOutbox() {
        var annotation = MergedAnnotations.from(PubsubAutoConfiguration.class).get(AutoConfiguration.class);

        assertThat(annotation.getStringArray("beforeName"))
                .contains("com.nacionservicios.emv.outbox.OutboxAutoConfiguration");
    }
}
