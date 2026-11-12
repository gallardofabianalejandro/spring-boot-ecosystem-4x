package com.nacionservicios.emv.vectorstore.autoconfigure;

import com.nacionservicios.emv.vectorstore.port.SemanticStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

@AutoConfiguration(afterName = "org.springframework.ai.vectorstore.pgvector.autoconfigure.PgVectorStoreAutoConfiguration")
@EnableConfigurationProperties(VectorStorePlatformProperties.class)
@ConditionalOnClass(VectorStore.class)
@ConditionalOnProperty(prefix = "app.infra.vectorstore", name = "enabled", matchIfMissing = true)
public class VectorStoreAutoConfiguration {

    @Bean
    @ConditionalOnBean(VectorStore.class)
    @ConditionalOnMissingBean(SemanticStore.class)
    SemanticStore semanticStore(VectorStore vectorStore, ObjectProvider<PlatformTransactionManager> txManager) {
        TransactionOperations tx = txManager.getIfAvailable() != null
                ? new TransactionTemplate(txManager.getObject())
                : TransactionOperations.withoutTransaction();
        return new SpringAiSemanticStore(vectorStore, tx);
    }
}
