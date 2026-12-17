package com.microide.backend.system.api;

import com.microide.backend.shared.web.ApiPaths;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public, unauthenticated API metadata & mobile client version policy used for compatibility
 * checks and Google Play Force Update enforcement.
 */
@RestController
@RequestMapping(ApiPaths.V1 + "/system")
class SystemInfoController {

    private final String version;
    private final int minAndroidVersionCode;
    private final int latestAndroidVersionCode;
    private final String playStoreUrl;
    private final String minIosVersion;

    SystemInfoController(
            @Value("${microide.version}") String version,
            @Value("${microide.mobile.min-android-version-code:1}") int minAndroidVersionCode,
            @Value("${microide.mobile.latest-android-version-code:1}") int latestAndroidVersionCode,
            @Value("${microide.mobile.play-store-url:https://play.google.com/store/apps/details?id=uz.mosin.microide}") String playStoreUrl,
            @Value("${microide.mobile.min-ios-version:1.0.0}") String minIosVersion) {
        this.version = version;
        this.minAndroidVersionCode = Math.max(1, minAndroidVersionCode);
        this.latestAndroidVersionCode = Math.max(this.minAndroidVersionCode, latestAndroidVersionCode);
        this.playStoreUrl = playStoreUrl;
        this.minIosVersion = minIosVersion;
    }

    @GetMapping("/info")
    SystemInfo info() {
        return new SystemInfo(
                "microide-backend",
                version,
                "v1",
                minAndroidVersionCode,
                latestAndroidVersionCode,
                playStoreUrl,
                minIosVersion);
    }

    record SystemInfo(
            String service,
            String version,
            String apiVersion,
            int minAndroidVersionCode,
            int latestAndroidVersionCode,
            String playStoreUrl,
            String minIosVersion) {
    }
}
