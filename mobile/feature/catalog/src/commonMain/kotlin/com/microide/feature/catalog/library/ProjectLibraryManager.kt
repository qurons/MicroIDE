package com.microide.feature.catalog.library

import com.microide.core.common.result.AppResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Current dependency state of the active project (MI-132). */
data class ProjectDependenciesState(
    val direct: List<LibraryDependencyRequest> = emptyList(),
    val lockfile: DependencyLockfile? = null,
    val lastError: String? = null,
) {
    fun isInstalled(libraryId: String): Boolean = direct.any { it.libraryId == libraryId }
}

/**
 * Manages installing/removing libraries for the active project and maintaining the resolved MI-131
 * [DependencyLockfile] that cloud builds attach to their build request (MI-132).
 *
 * If a newly requested dependency causes a version conflict, the previous valid dependency list and lockfile
 * are preserved and the conflict explanation is surfaced via [ProjectDependenciesState.lastError].
 */
class ProjectLibraryManager(private val repository: LibraryRepository) {

    private val _state = MutableStateFlow(ProjectDependenciesState())
    val state: StateFlow<ProjectDependenciesState> = _state.asStateFlow()

    suspend fun install(libraryId: String, constraint: String): AppResult<DependencyLockfile> {
        val current = _state.value
        val updated = current.direct.filterNot { it.libraryId == libraryId } +
            LibraryDependencyRequest(libraryId, constraint)
        return applyDependencies(updated)
    }

    suspend fun remove(libraryId: String): AppResult<DependencyLockfile> {
        val updated = _state.value.direct.filterNot { it.libraryId == libraryId }
        if (updated.isEmpty()) {
            val emptyLock = DependencyLockfile(1, "", emptyList())
            _state.value = ProjectDependenciesState(direct = emptyList(), lockfile = null, lastError = null)
            return AppResult.success(emptyLock)
        }
        return applyDependencies(updated)
    }

    private suspend fun applyDependencies(candidate: List<LibraryDependencyRequest>): AppResult<DependencyLockfile> {
        return when (val resolved = repository.resolve(candidate)) {
            is AppResult.Success -> {
                _state.value = ProjectDependenciesState(
                    direct = candidate,
                    lockfile = resolved.value,
                    lastError = null,
                )
                resolved
            }
            is AppResult.Failure -> {
                val msg = when (val err = resolved.error) {
                    is com.microide.core.common.result.AppError.Conflict -> err.detail ?: err.code
                    else -> "Unable to resolve dependencies: ${err.code}"
                }
                _state.value = _state.value.copy(lastError = msg)
                resolved
            }
        }
    }
}
