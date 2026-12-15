package com.jetpackduba.gitnuro.domain.usecases

import com.jetpackduba.gitnuro.domain.UseCaseExecutor
import com.jetpackduba.gitnuro.domain.interfaces.IFetchBranchGitAction
import com.jetpackduba.gitnuro.domain.models.Branch
import com.jetpackduba.gitnuro.domain.models.TaskType
import javax.inject.Inject

class FetchBranchUseCase @Inject constructor(
    private val fetchBranchGitAction: IFetchBranchGitAction,
    private val useCaseExecutor: UseCaseExecutor,
) {
    /**
     * Fetches [branch] (a remote branch, or the upstream of a local one). With [fastForwardLocal], a local [branch]
     * is also fast-forwarded to its upstream without checking it out.
     */
    operator fun invoke(branch: Branch, fastForwardLocal: Boolean) {
        val (remote, remoteBranch) = if (branch.isRemote) {
            branch.remoteName to branch.simpleName
        } else {
            val tracking = branch.trackingBranch ?: return
            tracking.remote to tracking.branch
        }
        val localBranch = if (fastForwardLocal && branch.isLocal) branch.simpleName else null

        useCaseExecutor.executeLaunch(
            taskType = if (localBranch != null) TaskType.Pull(branch) else TaskType.Fetch,
            dataToRefresh = arrayOf(DataToRefresh.ALL),
        ) { repositoryPath ->
            fetchBranchGitAction(repositoryPath, remote, remoteBranch, localBranch)
        }
    }
}
