package com.jetpackduba.gitnuro.data.git.branches

import com.jetpackduba.gitnuro.data.git.JGit
import com.jetpackduba.gitnuro.domain.BranchesConstants
import com.jetpackduba.gitnuro.domain.interfaces.IGetTrackingBranchGitAction
import com.jetpackduba.gitnuro.domain.models.Branch
import com.jetpackduba.gitnuro.domain.models.TrackingBranch
import org.eclipse.jgit.lib.BranchTrackingStatus
import org.eclipse.jgit.lib.Config
import org.eclipse.jgit.lib.Repository
import javax.inject.Inject

class GetTrackingBranchGitAction @Inject constructor(
    private val jgit: JGit,
) : IGetTrackingBranchGitAction {
    // The behind count walks the history, so only the Branch overload (used when refreshing) pays for it
    override suspend operator fun invoke(repositoryPath: String, branch: Branch) =
        jgit.provide(repositoryPath) { git -> trackingBranch(git.repository, branch.simpleName, withBehindCount = true) }

    override suspend operator fun invoke(repositoryPath: String, refName: String) =
        jgit.provide(repositoryPath) { git -> trackingBranch(git.repository, refName, withBehindCount = false) }

    private fun trackingBranch(repository: Repository, refName: String, withBehindCount: Boolean): TrackingBranch? {
        val config: Config = repository.config
        val remote: String? = config.getString("branch", refName, "remote")
        val branch: String? = config.getString("branch", refName, "merge")

        if (remote == null || branch == null) return null

        return TrackingBranch(
            remote,
            branch.removePrefix(BranchesConstants.UPSTREAM_BRANCH_CONFIG_PREFIX),
            behindCount = if (withBehindCount) BranchTrackingStatus.of(repository, refName)?.behindCount ?: 0 else 0,
        )
    }
}
