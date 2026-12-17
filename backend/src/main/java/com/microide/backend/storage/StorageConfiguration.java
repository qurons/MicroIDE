package com.microide.backend.storage;

import jakarta.annotation.PreDestroy;
import java.net.URI;
import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Wires the {@link ObjectStorage} port (MI-104 / MI-104-full). Default: the in-memory reference (used by the
 * datasource-less test profile). When {@code microide.storage.s3.enabled=true} an S3-compatible backend
 * (AWS S3 / RustFS / MinIO / R2) is wired via AWS SDK v2 behind the same interface.
 *
 * <p>Config keys (all under {@code microide.storage}): {@code s3.enabled}, {@code s3.endpoint} (omit for real
 * AWS; set for self-hosted S3), {@code s3.region}, {@code s3.bucket}, {@code s3.access-key}, {@code s3.secret-key},
 * {@code s3.path-style} (true for RustFS/MinIO), {@code s3.create-bucket-if-missing} (default true).
 */
@Configuration
public class StorageConfiguration {

    private static final Logger log = LoggerFactory.getLogger(StorageConfiguration.class);

    @Bean
    @ConditionalOnProperty(name = "microide.storage.s3.enabled", havingValue = "false", matchIfMissing = true)
    ObjectStorage inMemoryObjectStorage() {
        return new InMemoryObjectStorage();
    }

    @Bean
    @ConditionalOnProperty(name = "microide.storage.s3.enabled", havingValue = "true")
    S3Client s3Client(@Value("${microide.storage.s3.endpoint:}") String endpoint,
            @Value("${microide.storage.s3.region:us-east-1}") String region,
            @Value("${microide.storage.s3.access-key}") String accessKey,
            @Value("${microide.storage.s3.secret-key}") String secretKey,
            @Value("${microide.storage.s3.path-style:true}") boolean pathStyle) {
        StaticCredentialsProvider creds =
                StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey));
        S3ClientBuilder builder = S3Client.builder()
                .region(Region.of(region))
                .credentialsProvider(creds)
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(pathStyle).build());
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }

    @Bean
    @ConditionalOnProperty(name = "microide.storage.s3.enabled", havingValue = "true")
    S3Presigner s3Presigner(@Value("${microide.storage.s3.endpoint:}") String endpoint,
            @Value("${microide.storage.s3.region:us-east-1}") String region,
            @Value("${microide.storage.s3.access-key}") String accessKey,
            @Value("${microide.storage.s3.secret-key}") String secretKey,
            @Value("${microide.storage.s3.path-style:true}") boolean pathStyle) {
        StaticCredentialsProvider creds =
                StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey));
        S3Presigner.Builder builder = S3Presigner.builder()
                .region(Region.of(region))
                .credentialsProvider(creds)
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(pathStyle).build());
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }

    @Bean
    @ConditionalOnProperty(name = "microide.storage.s3.enabled", havingValue = "true")
    ObjectStorage s3ObjectStorage(S3Client s3Client, S3Presigner s3Presigner,
            @Value("${microide.storage.s3.bucket:microide}") String bucket,
            @Value("${microide.storage.s3.create-bucket-if-missing:true}") boolean createBucketIfMissing) {
        if (createBucketIfMissing) {
            ensureBucketExists(s3Client, bucket);
        }
        return new S3ObjectStorageAdapter(s3Client, s3Presigner, bucket);
    }

    @Bean
    StorageRetentionSweeper storageRetentionSweeper(
            ObjectStorage storage,
            @Value("${microide.storage.purge-interval-seconds:3600}") long purgeIntervalSeconds) {
        return new StorageRetentionSweeper(storage, purgeIntervalSeconds);
    }

    static final class StorageRetentionSweeper {
        private final ScheduledExecutorService scheduler;

        StorageRetentionSweeper(ObjectStorage storage, long intervalSeconds) {
            if (intervalSeconds <= 0) {
                this.scheduler = null;
                return;
            }
            this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "microide-storage-retention-sweeper");
                t.setDaemon(true);
                return t;
            });
            this.scheduler.scheduleWithFixedDelay(() -> {
                try {
                    int purged = storage.purgeExpired(Instant.now());
                    if (purged > 0) {
                        log.info("Purged {} expired objects from object storage", purged);
                    }
                } catch (Exception e) {
                    log.warn("Storage retention purge failed: {}", e.getMessage());
                }
            }, intervalSeconds, intervalSeconds, TimeUnit.SECONDS);
        }

        @PreDestroy
        void stop() {
            if (scheduler != null) {
                scheduler.shutdownNow();
            }
        }
    }

    private static void ensureBucketExists(S3Client s3Client, String bucket) {
        try {
            s3Client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
        } catch (S3Exception e) {
            if (e.statusCode() != 404) {
                throw e;
            }
            try {
                s3Client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
                log.info("Created missing S3 bucket '{}'", bucket);
            } catch (S3Exception createErr) {
                if (createErr.statusCode() != 409) {
                    throw createErr;
                }
            }
        }
    }
}
