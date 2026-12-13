package com.microide.core.common.result

/**
 * Converts platform/library exceptions to [AppError]. Data-layer modules provide specialised mappers
 * (e.g. IO, HTTP, USB) and chain them with [then]; domain code never sees raw exceptions.
 */
fun interface ErrorMapper {
    /** Returns an [AppError] for [throwable]. */
    fun map(throwable: Throwable): AppError

    /** Tries this mapper first; if it yields [AppError.Unexpected], falls back to [next]. */
    infix fun then(next: ErrorMapper): ErrorMapper = ErrorMapper { t ->
        val first = map(t)
        if (first is AppError.Unexpected) next.map(t) else first
    }

    companion object {
        /** Maps only exceptions that carry an [AppError]; everything else is [AppError.Unexpected]. */
        val Default: ErrorMapper = ErrorMapper { t ->
            when (t) {
                is AppErrorException -> t.error
                else -> AppError.Unexpected(t)
            }
        }
    }
}

/** Bridges [AppError] into exception-based APIs (e.g. Flow operators) without losing the typed error. */
class AppErrorException(val error: AppError) : RuntimeException(error.code)
