package com.microide.backend.catalog;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** MI-041: board catalog REST API — list/search/pagination, detail, package versions, validation, OpenAPI. */
@SpringBootTest
class BoardApiTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void listsBoards() throws Exception {
        mvc.perform(get("/api/v1/boards"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(18))
                .andExpect(jsonPath("$.items.length()").value(18));
    }

    @Test
    void searchFilters() throws Exception {
        mvc.perform(get("/api/v1/boards").param("q", "esp32s3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].fqbn").value("esp32:esp32:esp32s3"));
    }

    @Test
    void paginationPagesThrough() throws Exception {
        mvc.perform(get("/api/v1/boards").param("size", "5").param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(5))
                .andExpect(jsonPath("$.totalPages").value(4));
        mvc.perform(get("/api/v1/boards").param("size", "5").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(5));
    }

    @Test
    void detailAndNotFound() throws Exception {
        mvc.perform(get("/api/v1/boards/arduino:avr:uno"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uploadProtocol").value("ARDUINO_STK500"));
        mvc.perform(get("/api/v1/boards/atmel:avr:leonardo")).andExpect(status().isNotFound());
    }

    @Test
    void packageVersions() throws Exception {
        mvc.perform(get("/api/v1/boards/esp32:esp32:esp32s3/packages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].version").value("4.0.0"));
        mvc.perform(get("/api/v1/packages")).andExpect(status().isOk());
    }

    @Test
    void invalidPaginationRejected() throws Exception {
        mvc.perform(get("/api/v1/boards").param("size", "0")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/boards").param("page", "-1")).andExpect(status().isBadRequest());
    }

    @Test
    void openApiContractPresent() {
        assertNotNull(BoardApiTest.class.getResourceAsStream("/openapi/boards.yaml"),
                "OpenAPI contract openapi/boards.yaml must be on the classpath");
    }
}
