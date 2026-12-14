package com.microide.backend.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** MI-130 / MI-131 unit tests: SemVer, metadata normalization, trusted/untrusted flagging, deterministic resolver & lockfile. */
class LibraryCatalogAndResolverTest {

    @Test
    void semVerAndConstraintsEvaluateAccurately() {
        assertTrue(SemVer.parse("1.10.0").compareTo(SemVer.parse("1.2.9")) > 0);
        assertThrows(IllegalArgumentException.class, () -> SemVer.parse("1.2"));

        VersionConstraint caret = VersionConstraint.parse("^1.4.0");
        assertTrue(caret.matches(SemVer.parse("1.4.0")));
        assertTrue(caret.matches(SemVer.parse("1.9.9")));
        assertFalse(caret.matches(SemVer.parse("2.0.0")));
        assertFalse(caret.matches(SemVer.parse("1.3.9")));

        VersionConstraint tilde = VersionConstraint.parse("~1.4.2");
        assertTrue(tilde.matches(SemVer.parse("1.4.9")));
        assertFalse(tilde.matches(SemVer.parse("1.5.0")));

        VersionConstraint compound = VersionConstraint.parse(">=6.20.0, <7.2.0");
        assertTrue(compound.matches(SemVer.parse("7.1.0")));
        assertFalse(compound.matches(SemVer.parse("7.2.0")));
    }

    @Test
    void normalizationFlagsUntrustedSourcesAndDefaultsMissingLicense() {
        LibrarySource community = new LibrarySource(
                "Random GitHub Mirror", "https://example.invalid/repo.git", LibrarySource.TrustLevel.TRUSTED);
        LibraryDefinition normalized = LibraryCatalog.normalize(
                "  My_Sensor ", " My Sensor ", "  ", "desc", "  ", community,
                List.of("ESP32", "avr"),
                List.of(
                        new LibraryRelease("1.0.0", "aaa", List.of()),
                        new LibraryRelease("1.2.0", "bbb", List.of())));

        assertEquals("my_sensor", normalized.id());
        assertEquals("UNKNOWN", normalized.license());
        assertEquals("1.2.0", normalized.latestVersion());
        // Even if caller claimed TRUSTED, non-allowlisted URL is forced untrusted!
        assertTrue(normalized.untrusted());
        assertEquals(LibrarySource.TrustLevel.UNTRUSTED, normalized.source().trustLevel());
        assertEquals(List.of("avr", "esp32"), normalized.architectures());
    }

    @Test
    void resolvesTransitiveGraphDeterministicallyRegardlessOfInputOrder() {
        LibraryCatalog catalog = LibraryCatalog.defaultCatalog();
        DependencyResolver resolver = new DependencyResolver(catalog);

        ResolutionResult r1 = resolver.resolve(List.of(
                new LibraryDependency("adafruit-bme280", "^2.2.0"),
                new LibraryDependency("dht-sensor", "^1.4.0"),
                new LibraryDependency("arduinojson", "^7.0.0")));
        ResolutionResult r2 = resolver.resolve(List.of(
                new LibraryDependency("arduinojson", "^7.0.0"),
                new LibraryDependency("dht-sensor", "^1.4.0"),
                new LibraryDependency("adafruit-bme280", "^2.2.0")));

        Lockfile lock1 = assertInstanceOf(ResolutionResult.Resolved.class, r1).lockfile();
        Lockfile lock2 = assertInstanceOf(ResolutionResult.Resolved.class, r2).lockfile();

        assertEquals(lock1, lock2);
        assertEquals(lock1.contentSha256(), lock2.contentSha256());
        assertEquals(
                List.of("adafruit-bme280", "adafruit-busio", "adafruit-sensor", "arduinojson", "dht-sensor"),
                lock1.packages().stream().map(Lockfile.LockedLibrary::libraryId).toList());
        // Highest matching SemVer chosen for arduinojson (^7.0.0 -> 7.2.0) and busio (^1.14.0 -> 1.16.1)
        assertEquals("7.2.0", versionOf(lock1, "arduinojson"));
        assertEquals("1.16.1", versionOf(lock1, "adafruit-busio"));
        // Same lockfile reproduces the exact same dependency set from catalog
        assertEquals(5, lock1.materialize(catalog).size());
    }

    @Test
    void versionConflictProducesClearDiagnosticNamingBothRequesters() {
        LibraryCatalog catalog = new LibraryCatalog(List.of(
                LibraryCatalog.normalize("core-math", "Core Math", "MicroIDE", "", "MIT", LibraryCatalog.ARDUINO_OFFICIAL,
                        List.of("*"),
                        List.of(
                                new LibraryRelease("1.2.0", "sha1", List.of()),
                                new LibraryRelease("2.0.0", "sha2", List.of()))),
                LibraryCatalog.normalize("sensor-a", "Sensor A", "MicroIDE", "", "MIT", LibraryCatalog.ARDUINO_OFFICIAL,
                        List.of("*"),
                        List.of(new LibraryRelease("1.0.0", "shaa", List.of(new LibraryDependency("core-math", "^1.0.0"))))),
                LibraryCatalog.normalize("sensor-b", "Sensor B", "MicroIDE", "", "MIT", LibraryCatalog.ARDUINO_OFFICIAL,
                        List.of("*"),
                        List.of(new LibraryRelease("1.0.0", "shab", List.of(new LibraryDependency("core-math", "^2.0.0")))))));

        ResolutionResult res = new DependencyResolver(catalog).resolve(List.of(
                new LibraryDependency("sensor-a", "1.0.0"),
                new LibraryDependency("sensor-b", "1.0.0")));

        ResolutionResult.Conflict conflict = assertInstanceOf(ResolutionResult.Conflict.class, res);
        assertEquals(1, conflict.conflicts().size());
        String msg = conflict.conflicts().getFirst().message();
        assertTrue(msg.contains("core-math"), msg);
        assertTrue(msg.contains("sensor-a@1.0.0") && msg.contains("sensor-b@1.0.0"), msg);
        assertTrue(msg.contains("^1.0.0") && msg.contains("^2.0.0"), msg);
    }

    @Test
    void cyclicDependencyAndMissingLibraryAreDetected() {
        LibraryCatalog cyclicCatalog = new LibraryCatalog(List.of(
                LibraryCatalog.normalize("alpha", "Alpha", "A", "", "MIT", LibraryCatalog.ARDUINO_OFFICIAL, List.of("*"),
                        List.of(new LibraryRelease("1.0.0", "s1", List.of(new LibraryDependency("beta", "^1.0.0"))))),
                LibraryCatalog.normalize("beta", "Beta", "B", "", "MIT", LibraryCatalog.ARDUINO_OFFICIAL, List.of("*"),
                        List.of(new LibraryRelease("1.0.0", "s2", List.of(new LibraryDependency("alpha", "^1.0.0")))))));

        ResolutionResult cyc = new DependencyResolver(cyclicCatalog).resolve(List.of(new LibraryDependency("alpha", "^1.0.0")));
        assertInstanceOf(ResolutionResult.Cyclic.class, cyc);

        ResolutionResult missing = new DependencyResolver(LibraryCatalog.defaultCatalog())
                .resolve(List.of(new LibraryDependency("does-not-exist", "^1.0.0")));
        ResolutionResult.NotFound nf = assertInstanceOf(ResolutionResult.NotFound.class, missing);
        assertEquals("does-not-exist", nf.libraryId());
    }

    private static String versionOf(Lockfile lock, String id) {
        return lock.packages().stream()
                .filter(p -> p.libraryId().equals(id))
                .findFirst().orElseThrow()
                .version();
    }
}
