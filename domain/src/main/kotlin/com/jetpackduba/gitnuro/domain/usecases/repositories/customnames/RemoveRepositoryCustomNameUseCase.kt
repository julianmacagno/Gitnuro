package com.jetpackduba.gitnuro.domain.usecases.repositories.customnames

import com.jetpackduba.gitnuro.domain.repositories.RepositoryCustomNamesRepository
import javax.inject.Inject

class RemoveRepositoryCustomNameUseCase @Inject constructor(
    private val repositoryCustomNamesRepository: RepositoryCustomNamesRepository,
) {
    suspend operator fun invoke(repositoryPath: String) {
        repositoryCustomNamesRepository.removeCustomName(repositoryPath.toCustomNameKey())
    }
}
