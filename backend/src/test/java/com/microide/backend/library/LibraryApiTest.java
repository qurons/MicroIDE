package com.microide.backend.library;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** MI-130 / MI-131 REST API tests: library search/detail/versions (source + untrusted flag) and lockfile resolve. */
@SpringBootTest
class LibraryApiTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void listAndSearchExposeVersionLicenseSourceAndUntrustedFlag() throws Exception {
        mvc.perform(get("/api/v1/libraries?q=json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value("arduinojson"))
                .andExpect(jsonPath("$.items[0].latestVersion").value("7.2.0"))
                .andExpect(jsonPath("$.items[0].license").value("MIT"))
                .andExpect(jsonPath("$.items[0].source.name").value("Arduino Library Registry"))
                .andExpect(jsonPath("$.items[0].untrusted").value(false));
    }

    @Test
    void detailAndVersionsReturn404ForUnknown() throws Exception {
        mvc.perform(get("/api/v1/libraries/adafruit-bme280/versions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].version").value("2.2.4"));
        mvc.perform(get("/api/v1/libraries/unknown-lib"))
                .andExpect(status().isNotFound());
    }

    @Test
    void resolveReturnsLockfileOnSuccessAnd409OnConflict() throws Exception {
        mvc.perform(post("/api/v1/libraries/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dependencies\":[{\"libraryId\":\"adafruit-bme280\",\"constraint\":\"^2.2.0\"}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schemaVersion").value(1))
                .andExpect(jsonPath("$.contentSha256").isNotEmpty())
                .andExpect(jsonPath("$.packages.length()").value(3));

        // Direct conflicting constraints on arduinojson (^6.0.0 and ^7.0.0) -> 409 Conflict with explanation
        mvc.perform(post("/api/v1/libraries/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dependencies\":["
                                + "{\"libraryId\":\"arduinojson\",\"constraint\":\"^6.0.0\"},"
                                + "{\"libraryId\":\"arduinojson\",\"constraint\":\"^7.0.0\"}]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("urn:microide:problem:library.conflict"))
                .andExpect(jsonPath("$.detail").isNotEmpty());

        // Malformed constraint -> 400 Bad Request
        mvc.perform(post("/api/v1/libraries/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dependencies\":[{\"libraryId\":\"arduinojson\",\"constraint\":\"not-a-semver\"}]}"))
                .andExpect(status().isBadRequest());
    }
}
