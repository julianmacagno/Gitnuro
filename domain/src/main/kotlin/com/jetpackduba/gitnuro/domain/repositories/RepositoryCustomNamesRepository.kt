package com.jetpackduba.gitnuro.domain.repositories

import kotlinx.coroutines.flow.Flow

/**
 * User defined names shown instead of a repository's directory name. Keyed by repository path.
 */
interface RepositoryCustomNamesRepository {
    val customNames: Flow<Map<String, String>>
    suspend fun setCustomName(repositoryPath: String, name: String)
    suspend fun removeCustomName(repositoryPath: String)
}
