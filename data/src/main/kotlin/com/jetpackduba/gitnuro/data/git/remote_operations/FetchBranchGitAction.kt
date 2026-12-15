package com.jetpackduba.gitnuro.data.git.remote_operations

import com.jetpackduba.gitnuro.data.git.JGit
import com.jetpackduba.gitnuro.domain.errors.bind
import com.jetpackduba.gitnuro.domain.exceptions.FetchException
import com.jetpackduba.gitnuro.domain.interfaces.IFetchBranchGitAction
import org.eclipse.jgit.lib.RefUpdate
import org.eclipse.jgit.transport.CredentialsProvider
import org.eclipse.jgit.transport.RefSpec
import javax.inject.Inject

class FetchBranchGitAction @Inject constructor(
    private val handleTransportGitAction: HandleTransportGitAction,
    private val jgit: JGit,
) : IFetchBranchGitAction {
    override suspend operator fun invoke(
        repositoryPath: String,
        remote: String,
        remoteBranch: String,
        localBranch: String?,
    ) = jgit.provide(repositoryPath) { git ->
        val trackingRef = "refs/remotes/$remote/$remoteBranch"

        handleTransportGitAction(repositoryPath) {
            git.fetch()
                .setRemote(remote)
                .setRefSpecs(RefSpec("+refs/heads/$remoteBranch:$trackingRef"))
                .setTransportConfigCallback { handleTransport(it) }
                .setCredentialsProvider(CredentialsProvider.getDefault())
                .call()
        }.bind()

        if (localBranch != null) {
            val repository = git.repository
            val update = repository.updateRef("refs/heads/$localBranch").apply {
                setNewObjectId(repository.resolve(trackingRef))
                setRefLogMessage("fast-forward from $remote/$remoteBranch", false)
            }

            // Not forced: JGit rejects it unless it's a fast-forward
            val result = update.update()
            if (result !in setOf(RefUpdate.Result.NO_CHANGE, RefUpdate.Result.FAST_FORWARD)) {
                throw FetchException("Can't fast-forward $localBranch to $remote/$remoteBranch ($result): check it out and pull instead")
            }
        }

        Unit
    }
}
