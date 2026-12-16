package com.jetpackduba.gitnuro.domain.interfaces

import com.jetpackduba.gitnuro.domain.errors.Either
import com.jetpackduba.gitnuro.domain.errors.GitError

interface IFetchBranchGitAction {
    /**
     * Fetches [remoteBranch] from [remote]. When [localBranch] is set, it's also fast-forwarded to it (fails if it
     * can't be fast-forwarded). Never use [localBranch] for the checked out branch: pull it instead.
     */
    suspend operator fun invoke(
        repositoryPath: String,
        remote: String,
        remoteBranch: String,
        localBranch: String?,
    ): Either<Unit, GitError>
}
