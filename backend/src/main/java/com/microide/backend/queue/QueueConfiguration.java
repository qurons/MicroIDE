package com.microide.backend.queue;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Wires the durable PostgreSQL {@link JdbcJobQueue} (MI-113, Flyway V5 {@code job_queue}) whenever a JDBC
 * datasource + transaction manager are present, falling back to {@link InMemoryJobQueue} in DB-less tests.
 */
@Configuration
public class QueueConfiguration {

    @Bean
    JobQueue jobQueue(
            ObjectProvider<JdbcTemplate> jdbcProvider,
            ObjectProvider<PlatformTransactionManager> txProvider) {
        JdbcTemplate jdbcTemplate = jdbcProvider.getIfAvailable();
        PlatformTransactionManager txManager = txProvider.getIfAvailable();
        return (jdbcTemplate != null && txManager != null)
                ? new JdbcJobQueue(jdbcTemplate, txManager)
                : new InMemoryJobQueue();
    }
}
