package com.microide.backend.catalog.api;

import com.microide.backend.catalog.BoardCatalog;
import com.microide.backend.catalog.BoardDefinition;
import com.microide.backend.catalog.PlatformPackage;
import com.microide.backend.shared.web.ApiPaths;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Board catalog REST API (MI-041) over the MI-040 domain: list (search + pagination), detail, and the
 * platform package for a board. Contract: {@code openapi/boards.yaml}.
 */
@RestController
@RequestMapping(ApiPaths.V1 + "/boards")
class BoardController {

    @GetMapping
    PagedResponse<BoardDefinition> list(
            @RequestParam(name = "q", defaultValue = "") String query,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be >=0 and size in 1..100");
        }
        String needle = query.toLowerCase();
        List<BoardDefinition> filtered = BoardCatalog.all().stream()
                .filter(b -> query.isBlank() || b.fqbn().toLowerCase().contains(needle) || b.name().toLowerCase().contains(needle))
                .toList();
        long total = filtered.size();
        int from = (int) Math.min((long) page * size, total);
        int to = (int) Math.min(from + (long) size, total);
        int totalPages = (int) Math.ceil(total / (double) size);
        return new PagedResponse<>(filtered.subList(from, to), page, size, total, totalPages);
    }

    @GetMapping("/{fqbn}")
    BoardDefinition detail(@PathVariable String fqbn) {
        return BoardCatalog.findByFqbn(fqbn)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "board not found"));
    }

    @GetMapping("/{fqbn}/packages")
    List<PlatformPackage> packages(@PathVariable String fqbn) {
        BoardDefinition board = BoardCatalog.findByFqbn(fqbn)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "board not found"));
        return BoardCatalog.packages().stream()
                .filter(p -> p.id().equals(board.packageId()))
                .toList();
    }
}
