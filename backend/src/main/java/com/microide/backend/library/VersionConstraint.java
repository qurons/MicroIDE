package com.microide.backend.library;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Semantic version constraint evaluator (MI-131). Supports exact (`1.2.3`), caret (`^1.2.0`), tilde
 * (`~1.2.0`), range comparators (`>=`, `<=`, `>`, `<`, `=`), wildcard (`*`), and comma-separated
 * intersections (`>=1.0.0, <2.0.0`).
 */
public final class VersionConstraint {

    private final String raw;
    private final List<Predicate<SemVer>> clauses;

    private VersionConstraint(String raw, List<Predicate<SemVer>> clauses) {
        this.raw = raw;
        this.clauses = clauses;
    }

    public static VersionConstraint parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("version constraint cannot be blank");
        }
        String trimmed = raw.trim();
        if ("*".equals(trimmed)) {
            return new VersionConstraint("*", List.of(v -> true));
        }
        List<Predicate<SemVer>> clauses = new ArrayList<>();
        for (String part : trimmed.split(",")) {
            String token = part.trim();
            if (token.isEmpty()) {
                throw new IllegalArgumentException("empty clause in constraint: " + raw);
            }
            clauses.add(parseClause(token));
        }
        return new VersionConstraint(trimmed, List.copyOf(clauses));
    }

    public boolean matches(SemVer candidate) {
        for (Predicate<SemVer> clause : clauses) {
            if (!clause.test(candidate)) {
                return false;
            }
        }
        return true;
    }

    public String raw() {
        return raw;
    }

    private static Predicate<SemVer> parseClause(String token) {
        if (token.startsWith("^")) {
            SemVer base = SemVer.parse(token.substring(1));
            SemVer upper = base.major() > 0
                    ? new SemVer(base.major() + 1, 0, 0)
                    : base.minor() > 0
                            ? new SemVer(0, base.minor() + 1, 0)
                            : new SemVer(0, 0, base.patch() + 1);
            return v -> v.compareTo(base) >= 0 && v.compareTo(upper) < 0;
        }
        if (token.startsWith("~")) {
            SemVer base = SemVer.parse(token.substring(1));
            SemVer upper = new SemVer(base.major(), base.minor() + 1, 0);
            return v -> v.compareTo(base) >= 0 && v.compareTo(upper) < 0;
        }
        if (token.startsWith(">=")) {
            SemVer base = SemVer.parse(token.substring(2));
            return v -> v.compareTo(base) >= 0;
        }
        if (token.startsWith("<=")) {
            SemVer base = SemVer.parse(token.substring(2));
            return v -> v.compareTo(base) <= 0;
        }
        if (token.startsWith(">")) {
            SemVer base = SemVer.parse(token.substring(1));
            return v -> v.compareTo(base) > 0;
        }
        if (token.startsWith("<")) {
            SemVer base = SemVer.parse(token.substring(1));
            return v -> v.compareTo(base) < 0;
        }
        if (token.startsWith("=")) {
            SemVer base = SemVer.parse(token.substring(1));
            return v -> v.compareTo(base) == 0;
        }
        SemVer exact = SemVer.parse(token);
        return v -> v.compareTo(exact) == 0;
    }
}
