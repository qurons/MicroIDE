package com.microide.backend.catalog;

/**
 * An Arduino platform package (vendor:arch) with a pinned core version (MI-040). Pinning the version keeps
 * builds reproducible (TAD §9, MI-117 core/toolchain metadata).
 */
public record PlatformPackage(String id, String name, String maintainer, String version, String homepage) {
}
