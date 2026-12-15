package com.microide.backend.build;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Wires the {@link BuildRepository} port (MI-114 / MI-110): automatically uses the Flyway-backed PostgreSQL
 * {@link JdbcBuildRepository} whenever a {@link JdbcTemplate} datasource is active, and falls back to
 * {@link InMemoryBuildRepository} in DB-less test slices.
 */
@Configuration
class BuildConfiguration {

    @Bean
    BuildRepository buildRepository(ObjectProvider<JdbcTemplate> jdbcProvider) {
        JdbcTemplate jdbcTemplate = jdbcProvider.getIfAvailable();
        return jdbcTemplate != null ? new JdbcBuildRepository(jdbcTemplate) : new InMemoryBuildRepository();
    }
}
