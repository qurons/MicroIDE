package com.microide.backend.storage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * MI-104-full: exercises {@link S3ObjectStorageAdapter} against a minimal in-process S3-compatible HTTP stub
 * (JDK {@link HttpServer}), so the real AWS SDK v2 request signing / marshalling and the adapter's response
 * mapping are verified deterministically on macOS without Docker. A live MinIO round-trip is covered by
 * {@link S3ObjectStorageMinioIT} (enabled with {@code -Dmicroide.it.s3=true} once the image is available).
 */
class S3ObjectStorageAdapterTest {

    private static HttpServer server;
    private static S3ObjectStorageAdapter storage;
    private static final Map<String, byte[]> BLOBS = new ConcurrentHashMap<>();
    private static final Map<String, Map<String, String>> META = new ConcurrentHashMap<>();

    @BeforeAll
    static void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", S3ObjectStorageAdapterTest::handle);
        server.start();
        String endpoint = "http://127.0.0.1:" + server.getAddress().getPort();
        StaticCredentialsProvider creds =
                StaticCredentialsProvider.create(AwsBasicCredentials.create("minioadmin", "minioadmin"));
        // chunkedEncodingEnabled(false): send the raw payload (no aws-chunked framing) so the stub sees the
        // exact bytes.
        S3Client s3 = S3Client.builder().endpointOverride(URI.create(endpoint))
                .region(Region.US_EAST_1).credentialsProvider(creds)
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true)
                        .chunkedEncodingEnabled(false).build())
                .build();
        S3Presigner presigner = S3Presigner.builder().endpointOverride(URI.create(endpoint))
                .region(Region.US_EAST_1).credentialsProvider(creds).build();
        storage = new S3ObjectStorageAdapter(s3, presigner, "microide");
    }

    @AfterAll
    static void stop() {
        server.stop(0);
    }

    private static void handle(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath(); // /microide/owner/key
        String key = path.substring("/microide/".length());
        String method = ex.getRequestMethod();
        try {
            switch (method) {
                case "PUT" -> {
                    BLOBS.put(key, ex.getRequestBody().readAllBytes());
                    Map<String, String> m = new ConcurrentHashMap<>();
                    ex.getRequestHeaders().forEach((h, v) -> {
                        String lower = h.toLowerCase(Locale.ROOT);
                        if (lower.startsWith("x-amz-meta-")) {
                            m.put(lower.substring("x-amz-meta-".length()), v.get(0));
                        }
                    });
                    META.put(key, m);
                    ex.getResponseHeaders().add("ETag", "\"stub\"");
                    ex.sendResponseHeaders(200, -1);
                }
                case "HEAD" -> respondMeta(ex, key, true);
                case "GET" -> {
                    String q = ex.getRequestURI().getRawQuery();
                    if (q != null && q.contains("list-type=2")) {
                        respondList(ex);
                    } else {
                        respondMeta(ex, key, false);
                    }
                }
                case "DELETE" -> {
                    BLOBS.remove(key);
                    META.remove(key);
                    ex.sendResponseHeaders(204, -1);
                }
                default -> ex.sendResponseHeaders(405, -1);
            }
        } finally {
            ex.close();
        }
    }

    private static void respondMeta(HttpExchange ex, String key, boolean headOnly) throws IOException {
        byte[] body = BLOBS.get(key);
        if (body == null) {
            byte[] err = "<Error><Code>NoSuchKey</Code><Message>missing</Message></Error>".getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/xml");
            ex.sendResponseHeaders(404, headOnly ? -1 : err.length);
            if (!headOnly) {
                try (OutputStream os = ex.getResponseBody()) {
                    os.write(err);
                }
            }
            return;
        }
        ex.getResponseHeaders().add("ETag", "\"stub\"");
        ex.getResponseHeaders().add("Last-Modified", "Mon, 01 Jan 2024 00:00:00 GMT");
        META.getOrDefault(key, Map.of()).forEach((k, v) -> ex.getResponseHeaders().add("x-amz-meta-" + k, v));
        if (headOnly) {
            ex.getResponseHeaders().add("Content-Length", String.valueOf(body.length));
            ex.sendResponseHeaders(200, -1);
        } else {
            ex.sendResponseHeaders(200, body.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(body);
            }
        }
    }

    private static void respondList(HttpExchange ex) throws IOException {
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
                .append("<ListBucketResult><IsTruncated>false</IsTruncated>");
        BLOBS.keySet().forEach(k -> xml.append("<Contents><Key>").append(k).append("</Key><Size>1</Size></Contents>"));
        xml.append("</ListBucketResult>");
        byte[] body = xml.toString().getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/xml");
        ex.sendResponseHeaders(200, body.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(body);
        }
    }

    @Test
    void putThenGetRoundTripsWithIntegrity() {
        byte[] data = "hello-s3".getBytes(StandardCharsets.UTF_8);
        String sha = Checksums.sha256Hex(data);
        StoredObject stored = storage.put("alice", "build/1.bin", data, sha, Duration.ofDays(1));
        assertEquals(sha, stored.sha256());
        assertArrayEquals(data, storage.get("alice", "build/1.bin"));
    }

    @Test
    void expectedChecksumMismatchRejectedBeforeWrite() {
        StorageException e = assertThrows(StorageException.class,
                () -> storage.put("bob", "x.bin", "data".getBytes(StandardCharsets.UTF_8), "deadbeef", Duration.ofDays(1)));
        assertEquals(StorageException.Kind.CHECKSUM_MISMATCH, e.kind());
    }

    @Test
    void foreignOwnerSeesNotFound() {
        byte[] data = "private".getBytes(StandardCharsets.UTF_8);
        storage.put("carol", "secret.txt", data, Checksums.sha256Hex(data), Duration.ofDays(1));
        StorageException e = assertThrows(StorageException.class, () -> storage.get("mallory", "secret.txt"));
        assertEquals(StorageException.Kind.NOT_FOUND, e.kind());
    }

    @Test
    void pathTraversalRejected() {
        assertThrows(StorageException.class, () -> storage.put("dave", "../escape", new byte[0], null, Duration.ofDays(1)));
    }

    @Test
    void statReportsSizeAndChecksum() {
        byte[] data = "metadata".getBytes(StandardCharsets.UTF_8);
        storage.put("erin", "m.bin", data, Checksums.sha256Hex(data), Duration.ofDays(1));
        StoredObject stat = storage.stat("erin", "m.bin");
        assertEquals(data.length, stat.sizeBytes());
        assertEquals(Checksums.sha256Hex(data), stat.sha256());
    }

    @Test
    void presignProducesSigV4UrlAndRedeems() {
        byte[] data = "presigned".getBytes(StandardCharsets.UTF_8);
        storage.put("frank", "p.bin", data, Checksums.sha256Hex(data), Duration.ofDays(1));
        PresignedUrl url = storage.presignGet("frank", "p.bin", Duration.ofMinutes(5), Instant.now());
        assertTrue(url.url().contains("X-Amz-Signature"), "presigned URL must carry a SigV4 signature");
        assertTrue(url.url().contains("X-Amz-Credential"));
        assertArrayEquals(data, storage.getWithToken(url.token(), Instant.now()));
    }

    @Test
    void expiredTokenRejectedWithoutFetch() {
        byte[] data = "ttl".getBytes(StandardCharsets.UTF_8);
        storage.put("gina", "t.bin", data, Checksums.sha256Hex(data), Duration.ofDays(1));
        PresignedUrl url = storage.presignGet("gina", "t.bin", Duration.ofSeconds(30), Instant.now());
        StorageException e = assertThrows(StorageException.class,
                () -> storage.getWithToken(url.token(), Instant.now().plus(Duration.ofHours(1))));
        assertEquals(StorageException.Kind.EXPIRED, e.kind());
    }

    @Test
    void deleteRemoves() {
        byte[] data = "gone".getBytes(StandardCharsets.UTF_8);
        storage.put("hank", "d.bin", data, Checksums.sha256Hex(data), Duration.ofDays(1));
        assertTrue(storage.exists("hank", "d.bin"));
        storage.delete("hank", "d.bin");
        assertFalse(storage.exists("hank", "d.bin"));
    }
}
