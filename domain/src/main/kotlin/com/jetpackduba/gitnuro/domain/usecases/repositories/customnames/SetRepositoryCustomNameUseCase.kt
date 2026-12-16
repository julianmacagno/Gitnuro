package com.jetpackduba.gitnuro.domain.usecases.repositories.customnames

import com.jetpackduba.gitnuro.domain.extensions.dirName
import com.jetpackduba.gitnuro.domain.repositories.RepositoryCustomNamesRepository
import javax.inject.Inject

/**
 * Sets the name shown for a repository. A blank name, or one equal to the directory name, removes the custom name
 * so the repository goes back to showing its directory name.
 */
class SetRepositoryCustomNameUseCase @Inject constructor(
    private val repositoryCustomNamesRepository: RepositoryCustomNamesRepository,
) {
    suspend operator fun invoke(repositoryPath: String, name: String) {
        val key = repositoryPath.toCustomNameKey()
        val cleanName = name.lines().joinToString(" ").trim()

        if (cleanName.isEmpty() || cleanName == key.dirName) {
            repositoryCustomNamesRepository.removeCustomName(key)
        } else {
            repositoryCustomNamesRepository.setCustomName(key, cleanName)
        }
    }
}
