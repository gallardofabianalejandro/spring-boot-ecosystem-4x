#set( $caps = ",${capabilities}," )
#set( $caps = $caps.replace(",rabbitmq,", ",jms,") )
package ${package};

import static org.testcontainers.utility.DockerImageName.parse;

import org.springframework.boot.test.context.TestConfiguration;
#if( $caps.contains(",persistence,") || $caps.contains(",redis,") || $caps.contains(",mongo,") || $caps.contains(",kafka,") || $caps.contains(",jms,") )
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
#end
#if( $caps.contains(",persistence,") )
import org.testcontainers.postgresql.PostgreSQLContainer;
#end
#if( $caps.contains(",redis,") )
import org.testcontainers.containers.GenericContainer;
#end
#if( $caps.contains(",mongo,") )
import org.testcontainers.mongodb.MongoDBContainer;
#end
#if( $caps.contains(",kafka,") )
import org.testcontainers.kafka.KafkaContainer;
#end
#if( $caps.contains(",jms,") )
import org.testcontainers.rabbitmq.RabbitMQContainer;
#end

/** Dependencias reales (Testcontainers) segun las capacidades del servicio; las comparten los tests y TestApplication. */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfig {
#if( $caps.contains(",persistence,") )

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
#if( $caps.contains(",vectorstore,") )
        return new PostgreSQLContainer(parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));
#else
        return new PostgreSQLContainer(parse("postgres:16-alpine"));
#end
    }
#end
#if( $caps.contains(",redis,") )

    @Bean
    @ServiceConnection(name = "redis")
    GenericContainer<?> redisContainer() {
        return new GenericContainer<>(parse("redis:7-alpine")).withExposedPorts(6379);
    }
#end
#if( $caps.contains(",mongo,") )

    @Bean
    @ServiceConnection
    MongoDBContainer mongoContainer() {
        return new MongoDBContainer(parse("mongo:7"));
    }
#end
#if( $caps.contains(",kafka,") )

    @Bean
    @ServiceConnection
    KafkaContainer kafkaContainer() {
        return new KafkaContainer(parse("apache/kafka-native:3.8.0"));
    }
#end
#if( $caps.contains(",jms,") )

    @Bean
    @ServiceConnection
    RabbitMQContainer rabbitContainer() {
        return new RabbitMQContainer(parse("rabbitmq:3-management-alpine"));
    }
#end
}
