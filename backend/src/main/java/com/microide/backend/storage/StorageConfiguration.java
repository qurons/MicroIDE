package com.microide.backend.storage;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the {@link ObjectStorage} port (MI-104). The PoC registers the in-memory reference implementation;
 * production swaps in an S3-compatible adapter (AWS SDK v2) behind the same interface once a MinIO/S3
 * backend is available in CI (docs/notes/MI-104-object-storage.md).
 */
@Configuration
public class StorageConfiguration {

    @Bean
    ObjectStorage objectStorage() {
        return new InMemoryObjectStorage();
    }
}
