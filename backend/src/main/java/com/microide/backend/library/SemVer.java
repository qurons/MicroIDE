package com.microide.backend.library;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Strict Semantic Version (MAJOR.MINOR.PATCH) used by MI-130/MI-131 dependency resolution. */
public record SemVer(int major, int minor, int patch) implements Comparable<SemVer> {

    private static final Pattern PATTERN = Pattern.compile("^(\\d+)\\.(\\d+)\\.(\\d+)$");

    public SemVer {
        if (major < 0 || minor < 0 || patch < 0) {
            throw new IllegalArgumentException("version components must be non-negative");
        }
    }

    public static SemVer parse(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("version cannot be null");
        }
        Matcher m = PATTERN.matcher(raw.trim());
        if (!m.matches()) {
            throw new IllegalArgumentException("invalid semantic version: " + raw);
        }
        return new SemVer(
                Integer.parseInt(m.group(1)),
                Integer.parseInt(m.group(2)),
                Integer.parseInt(m.group(3)));
    }

    @Override
    public int compareTo(SemVer other) {
        int c = Integer.compare(this.major, other.major);
        if (c != 0) {
            return c;
        }
        c = Integer.compare(this.minor, other.minor);
        if (c != 0) {
            return c;
        }
        return Integer.compare(this.patch, other.patch);
    }

    @Override
    public String toString() {
        return major + "." + minor + "." + patch;
    }
}
