package com.microide.backend.project;

import com.microide.backend.audit.AuditLogger;
import com.microide.backend.auth.AccessControl;
import com.microide.backend.storage.ObjectStorage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Wires the project CRUD module (MI-140) only when enabled via {@code microide.projects.enabled=true} (which
 * the integration test sets alongside a live datasource). Gating this way keeps the beans out of the default
 * {@code test} profile — where the datasource is excluded — so existing unauthenticated web tests still load.
 */
@Configuration
@ConditionalOnProperty(name = "microide.projects.enabled", havingValue = "true")
public class ProjectConfiguration {

    @Bean
    ProjectRepository projectRepository(JdbcTemplate jdbcTemplate) {
        return new ProjectRepository(jdbcTemplate);
    }

    @Bean
    ProjectService projectService(
            ProjectRepository repository,
            ObjectStorage storage,
            AccessControl accessControl,
            AuditLogger auditLogger) {
        return new ProjectService(repository, storage, accessControl, auditLogger);
    }
}
