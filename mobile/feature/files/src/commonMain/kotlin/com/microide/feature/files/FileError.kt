package com.microide.feature.files

enum class FileError {
    INVALID_PATH,
    TRAVERSAL,
    NOT_FOUND,
    ALREADY_EXISTS,
    IS_DIRECTORY,
    NOT_A_DIRECTORY,
    IO,
}

/** Internal signal carrying a {@link FileError}; the store converts it to a {@link FileResult.Err}. */
class FileOperationException(val error: FileError) : RuntimeException(error.name)
