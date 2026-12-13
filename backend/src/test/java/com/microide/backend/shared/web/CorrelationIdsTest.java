package com.microide.backend.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CorrelationIdsTest {

    @Test
    void generatesUnique32HexIds() {
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < 1_000; i++) {
            String id = CorrelationIds.generate();
            assertThat(id).matches("^[0-9a-f]{32}$");
            ids.add(id);
        }
        assertThat(ids).hasSize(1_000);
    }

    @Test
    void parseAcceptsAndNormalisesWellFormedIds() {
        assertThat(CorrelationIds.parse(" 0123456789ABCDEF0123456789abcdef "))
                .contains("0123456789abcdef0123456789abcdef");
    }

    @Test
    void parseRejectsMalformedIds() {
        assertThat(CorrelationIds.parse(null)).isEmpty();
        assertThat(CorrelationIds.parse("")).isEmpty();
        assertThat(CorrelationIds.parse("123e4567-e89b-12d3-a456-426614174000")).isEmpty();
        assertThat(CorrelationIds.parse("0123456789abcdef0123456789abcdef\nfake")).isEmpty();
        assertThat(CorrelationIds.parse("abc\r\nX-Injected: 1")).isEmpty();
    }
}
