package com.microide.backend.library;

import com.microide.backend.storage.Checksums;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Curated embedded library catalog with metadata normalization and trusted-source classification (MI-130).
 *
 * <p>Sources outside {@link #TRUSTED_ORIGINS} are flagged {@code untrusted = true} during normalization so
 * UI and resolvers never treat unverified repositories identically to the official registry.
 */
public final class LibraryCatalog {

    private static final Set<String> TRUSTED_ORIGINS = Set.of(
            "https://downloads.arduino.cc",
            "https://registry.microide.dev");

    public static final LibrarySource ARDUINO_OFFICIAL = new LibrarySource(
            "Arduino Library Registry", "https://downloads.arduino.cc/libraries", LibrarySource.TrustLevel.TRUSTED);

    private final List<LibraryDefinition> libraries;

    public LibraryCatalog(List<LibraryDefinition> libraries) {
        this.libraries = libraries.stream()
                .sorted(Comparator.comparing(LibraryDefinition::id))
                .toList();
    }

    public static LibraryCatalog defaultCatalog() {
        return new LibraryCatalog(List.of(
                normalize("arduinojson", "ArduinoJson", "Benoit Blanchon",
                        "C++ JSON serialization library for embedded devices", "MIT", ARDUINO_OFFICIAL,
                        List.of("*"),
                        List.of(
                                release("arduinojson", "6.21.5", List.of()),
                                release("arduinojson", "7.1.0", List.of()),
                                release("arduinojson", "7.2.0", List.of()))),
                normalize("adafruit-busio", "Adafruit BusIO", "Adafruit",
                        "I2C, SPI and register helper abstractions", "MIT", ARDUINO_OFFICIAL,
                        List.of("*"),
                        List.of(
                                release("adafruit-busio", "1.14.5", List.of()),
                                release("adafruit-busio", "1.16.1", List.of()))),
                normalize("adafruit-sensor", "Adafruit Unified Sensor", "Adafruit",
                        "Common sensor interface layer", "Apache-2.0", ARDUINO_OFFICIAL,
                        List.of("*"),
                        List.of(
                                release("adafruit-sensor", "1.1.14", List.of()))),
                normalize("adafruit-bme280", "Adafruit BME280 Library", "Adafruit",
                        "Temperature, humidity and pressure sensor driver", "BSD-3-Clause", ARDUINO_OFFICIAL,
                        List.of("*"),
                        List.of(
                                release("adafruit-bme280", "2.2.4", List.of(
                                        new LibraryDependency("adafruit-busio", "^1.14.0"),
                                        new LibraryDependency("adafruit-sensor", "^1.1.0"))))),
                normalize("dht-sensor", "DHT sensor library", "Adafruit",
                        "Driver for DHT11/DHT22 humidity and temperature sensors", "MIT", ARDUINO_OFFICIAL,
                        List.of("*"),
                        List.of(
                                release("dht-sensor", "1.4.6", List.of(
                                        new LibraryDependency("adafruit-sensor", "^1.1.0"))))),
                normalize("pubsubclient", "PubSubClient", "Nick O'Leary",
                        "MQTT messaging client for Arduino and ESP32", "MIT", ARDUINO_OFFICIAL,
                        List.of("avr", "esp32"),
                        List.of(
                                release("pubsubclient", "2.8.0", List.of())))
        ));
    }

    /**
     * Normalizes raw library metadata: canonicalizes id/whitespace/license, sorts releases newest-first by
     * SemVer, and enforces trusted-origin verification (marking any non-allowlisted URL as untrusted).
     */
    public static LibraryDefinition normalize(
            String rawId,
            String name,
            String author,
            String summary,
            String license,
            LibrarySource rawSource,
            List<String> architectures,
            List<LibraryRelease> releases) {
        if (rawId == null || rawId.isBlank()) {
            throw new IllegalArgumentException("library id is required");
        }
        if (releases == null || releases.isEmpty()) {
            throw new IllegalArgumentException("library must declare at least one release");
        }
        String normalizedId = rawId.trim().toLowerCase(Locale.ROOT);
        String normalizedLicense = (license == null || license.isBlank()) ? "UNKNOWN" : license.trim();
        LibrarySource verifiedSource = classifySource(rawSource);
        List<LibraryRelease> sorted = releases.stream()
                .sorted(Comparator.comparing((LibraryRelease r) -> SemVer.parse(r.version())).reversed())
                .toList();
        List<String> archs = (architectures == null || architectures.isEmpty())
                ? List.of("*")
                : architectures.stream().map(a -> a.trim().toLowerCase(Locale.ROOT)).distinct().sorted().toList();
        return new LibraryDefinition(
                normalizedId,
                name == null ? normalizedId : name.trim(),
                author == null || author.isBlank() ? "Unknown" : author.trim(),
                summary == null ? "" : summary.trim(),
                normalizedLicense,
                verifiedSource,
                verifiedSource.untrusted(),
                sorted.getFirst().version(),
                archs,
                sorted);
    }

    public List<LibraryDefinition> all() {
        return libraries;
    }

    public List<LibraryDefinition> search(String query) {
        if (query == null || query.isBlank()) {
            return libraries;
        }
        String needle = query.trim().toLowerCase(Locale.ROOT);
        return libraries.stream()
                .filter(lib -> lib.id().contains(needle)
                        || lib.name().toLowerCase(Locale.ROOT).contains(needle)
                        || lib.summary().toLowerCase(Locale.ROOT).contains(needle))
                .toList();
    }

    public Optional<LibraryDefinition> findById(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        String normalized = id.trim().toLowerCase(Locale.ROOT);
        return libraries.stream().filter(lib -> lib.id().equals(normalized)).findFirst();
    }

    private static LibrarySource classifySource(LibrarySource source) {
        if (source == null || source.url() == null) {
            return new LibrarySource("Unknown", "", LibrarySource.TrustLevel.UNTRUSTED);
        }
        String url = source.url().trim();
        boolean trustedOrigin = TRUSTED_ORIGINS.stream().anyMatch(url::startsWith);
        LibrarySource.TrustLevel level = trustedOrigin
                ? LibrarySource.TrustLevel.TRUSTED
                : LibrarySource.TrustLevel.UNTRUSTED;
        return new LibrarySource(
                source.name() == null || source.name().isBlank() ? "Community" : source.name().trim(),
                url,
                level);
    }

    private static LibraryRelease release(String id, String version, List<LibraryDependency> deps) {
        String sha = Checksums.sha256Hex((id + "@" + version).getBytes(StandardCharsets.UTF_8));
        return new LibraryRelease(version, sha, deps);
    }
}
