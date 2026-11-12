package com.nacionservicios.emv.rag.autoconfigure;

import com.nacionservicios.emv.ai.autoconfigure.AiAutoConfiguration;
import com.nacionservicios.emv.ai.gateway.AiGateway;
import com.nacionservicios.emv.rag.ingest.IngestionService;
import com.nacionservicios.emv.rag.ingest.IngestionStateStore;
import com.nacionservicios.emv.rag.ingest.JdbcIngestionStateStore;
import com.nacionservicios.emv.rag.ingest.TextChunker;
import com.nacionservicios.emv.rag.query.RagService;
import com.nacionservicios.emv.vectorstore.autoconfigure.VectorStoreAutoConfiguration;
import com.nacionservicios.emv.vectorstore.port.SemanticStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

@AutoConfiguration(
        after = {AiAutoConfiguration.class, VectorStoreAutoConfiguration.class},
        afterName = "org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration")
@EnableConfigurationProperties(RagPlatformProperties.class)
@ConditionalOnProperty(prefix = "app.infra.rag", name = "enabled", matchIfMissing = true)
public class RagAutoConfiguration {

    @Bean
    @ConditionalOnBean(JdbcTemplate.class)
    @ConditionalOnMissingBean(IngestionStateStore.class)
    IngestionStateStore ingestionStateStore(JdbcTemplate jdbc, ObjectProvider<PlatformTransactionManager> txManager) {
        TransactionOperations tx = txManager.getIfAvailable() != null
                ? new TransactionTemplate(txManager.getObject())
                : TransactionOperations.withoutTransaction();
        return new JdbcIngestionStateStore(jdbc, tx);
    }

    @Bean
    @ConditionalOnBean({SemanticStore.class, IngestionStateStore.class})
    @ConditionalOnMissingBean
    IngestionService ingestionService(SemanticStore store, IngestionStateStore state, RagPlatformProperties props) {
        return new IngestionService(store, state, new TextChunker(props.chunkSize(), props.chunkOverlap()));
    }

    @Bean
    @ConditionalOnBean({SemanticStore.class, AiGateway.class})
    @ConditionalOnMissingBean
    RagService ragService(SemanticStore store, AiGateway gateway, RagPlatformProperties props) {
        return new RagService(store, gateway, props);
    }
}
