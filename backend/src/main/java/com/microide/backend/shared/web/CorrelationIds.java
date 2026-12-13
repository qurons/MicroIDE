package com.microide.backend.shared.web;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Correlation ID rules shared with the mobile client ({@code core:common CorrelationId}):
 * 32 lowercase hex characters. Anything else from the client is replaced, so untrusted header values never
 * reach logs verbatim (log injection).
 */
public final class CorrelationIds {

    public static final String HEADER = "X-Correlation-Id";
    public static final String MDC_KEY = "correlationId";

    private static final Pattern FORMAT = Pattern.compile("^[0-9a-f]{32}$");
    private static final SecureRandom RANDOM = new SecureRandom();

    private CorrelationIds() {
    }

    public static String generate() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    public static Optional<String> parse(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        return FORMAT.matcher(normalized).matches() ? Optional.of(normalized) : Optional.empty();
    }
}
