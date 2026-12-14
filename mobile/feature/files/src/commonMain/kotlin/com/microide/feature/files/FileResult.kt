package com.microide.feature.files

/** Result of a file operation; errors surface to the UI (MI-022 acceptance). */
sealed interface FileResult<out T> {
    data class Ok<T>(val value: T) : FileResult<T>
    data class Err(val error: FileError) : FileResult<Nothing>
}

inline fun <T> fileResultOf(block: () -> T): FileResult<T> =
    try {
        FileResult.Ok(block())
    } catch (e: FileOperationException) {
        FileResult.Err(e.error)
    }
