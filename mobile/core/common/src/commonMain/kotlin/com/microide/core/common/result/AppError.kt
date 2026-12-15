package com.microide.core.common.result

/**
 * Shared, platform-independent error model (MI-011).
 *
 * Every error carries a stable [code] that UI, logs and analytics can rely on. Messages shown to users are
 * produced by the presentation layer from [code]/fields — never from raw exception text.
 */
sealed interface AppError {
    val code: String

    /** Input rejected by a business rule, e.g. PROJ-BR-001 (empty project name). */
    data class Validation(val field: String, val rule: String, val detail: String? = null) : AppError {
        override val code: String get() = "validation.$rule"
    }

    data class NotFound(val resource: String, val id: String? = null) : AppError {
        override val code: String get() = "not_found.$resource"
    }

    /** Collision that must not be resolved silently, e.g. PROJ-FR-012 rename collision. */
    data class Conflict(val resource: String, val detail: String? = null) : AppError {
        override val code: String get() = "conflict.$resource"
    }

    data class Storage(val kind: StorageKind, val cause: Throwable? = null) : AppError {
        override val code: String get() = "storage.${kind.name.lowercase()}"
    }

    data class Network(
        val kind: NetworkKind,
        val httpStatus: Int? = null,
        val cause: Throwable? = null,
        val detail: String? = null,
    ) : AppError {
        override val code: String get() = "network.${kind.name.lowercase()}"
    }

    data class Device(val kind: DeviceKind, val detail: String? = null) : AppError {
        override val code: String get() = "device.${kind.name.lowercase()}"
    }

    /** Feature, board or protocol not supported on this platform/configuration. */
    data class Unsupported(val feature: String) : AppError {
        override val code: String get() = "unsupported.$feature"
    }

    data class Unexpected(val cause: Throwable? = null) : AppError {
        override val code: String get() = "unexpected"
    }
}

enum class StorageKind { NOT_FOUND, ACCESS_DENIED, NO_SPACE, PATH_OUTSIDE_ROOT, CORRUPTED, IO }

enum class NetworkKind { OFFLINE, TIMEOUT, UNAUTHORIZED, FORBIDDEN, SERVER, CLIENT, PROTOCOL }

enum class DeviceKind { NOT_FOUND, PERMISSION_DENIED, DISCONNECTED, BUSY, IO }
