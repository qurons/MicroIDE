package com.microide.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * MicroIDE backend — Spring Boot modular monolith (ADR-0003).
 *
 * <p>Each business module lives in its own package ({@code identity, project, catalog, library, build,
 * artifact, quota, audit}) with {@code api / application / domain / infrastructure} layers. Modules talk to
 * each other only through application services or internal events — never through another module's
 * repositories or entities. User code is never compiled inside this process (ADR-0004).
 */
@SpringBootApplication
public class MicroIdeApplication {

    public static void main(String[] args) {
        SpringApplication.run(MicroIdeApplication.class, args);
    }
}
