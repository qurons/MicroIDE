package com.microide.backend.build;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the {@link BuildRepository} port (MI-114). In-memory for the PoC; DB-backed in MI-110/113. */
@Configuration
class BuildConfiguration {

    @Bean
    BuildRepository buildRepository() {
        return new InMemoryBuildRepository();
    }
}
