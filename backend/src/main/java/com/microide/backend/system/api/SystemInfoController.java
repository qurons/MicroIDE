package com.microide.backend.system.api;

import com.microide.backend.shared.web.ApiPaths;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public, unauthenticated API metadata used by the mobile client for compatibility checks. */
@RestController
@RequestMapping(ApiPaths.V1 + "/system")
class SystemInfoController {

    private final String version;

    SystemInfoController(@Value("${microide.version}") String version) {
        this.version = version;
    }

    @GetMapping("/info")
    SystemInfo info() {
        return new SystemInfo("microide-backend", version, "v1");
    }

    record SystemInfo(String service, String version, String apiVersion) {
    }
}
