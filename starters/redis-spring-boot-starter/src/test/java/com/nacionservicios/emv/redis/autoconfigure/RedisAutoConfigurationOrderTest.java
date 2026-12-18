package com.nacionservicios.emv.redis.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.core.annotation.MergedAnnotations;

class RedisAutoConfigurationOrderTest {

    @Test
    void autoConfiguration_whenSpringBootProvidesTheConnectionFactory_thenRunsAfterItsAutoConfiguration() {
        var annotation = MergedAnnotations.from(RedisAutoConfiguration.class).get(AutoConfiguration.class);

        assertThat(annotation.getStringArray("afterName"))
                .contains("org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration");
    }
}
