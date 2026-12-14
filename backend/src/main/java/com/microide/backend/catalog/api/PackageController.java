package com.microide.backend.catalog.api;

import com.microide.backend.catalog.BoardCatalog;
import com.microide.backend.catalog.PlatformPackage;
import com.microide.backend.shared.web.ApiPaths;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Platform package (core) versions endpoint (MI-041). */
@RestController
@RequestMapping(ApiPaths.V1 + "/packages")
class PackageController {

    @GetMapping
    List<PlatformPackage> list() {
        return BoardCatalog.packages();
    }
}
