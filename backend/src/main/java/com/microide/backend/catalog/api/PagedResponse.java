package com.microide.backend.catalog.api;

import java.util.List;

/** Pagination envelope (MI-041). */
public record PagedResponse<T>(List<T> items, int page, int size, long totalElements, int totalPages) {

    public PagedResponse {
        items = List.copyOf(items);
    }
}
