package com.jetpackduba.gitnuro.data.git.log

import com.jetpackduba.gitnuro.data.git.JGit
import com.jetpackduba.gitnuro.domain.errors.GenericError
import com.jetpackduba.gitnuro.domain.errors.raiseError
import com.jetpackduba.gitnuro.domain.interfaces.IUndoLastOperationGitAction
import org.eclipse.jgit.api.ResetCommand
import org.eclipse.jgit.lib.Constants
import org.eclipse.jgit.lib.ObjectId
import org.eclipse.jgit.lib.RepositoryState
import javax.inject.Inject

/**
 * Moves the current branch back to where it was before its last change, using the branch reflog.
 * A commit is undone with a soft reset so its changes stay staged; anything else (merge, pull, rebase,
 * reset...) with a hard reset, only when there are no uncommitted changes to lose.
 */
class UndoLastOperationGitAction @Inject constructor(
    private val jgit: JGit,
) : IUndoLastOperationGitAction {
    override suspend operator fun invoke(repositoryPath: String) = jgit.provide(repositoryPath) { git ->
        val repository = git.repository
        val branch = repository.fullBranch

        if (!branch.startsWith(Constants.R_HEADS)) {
            raiseError(GenericError("Undo only works on a branch, not on a detached HEAD"))
        }

        if (repository.repositoryState != RepositoryState.SAFE) {
            raiseError(GenericError("Finish or abort the operation in progress first"))
        }

        val last = git.reflog().setRef(branch).call().firstOrNull()

        if (last == null || last.oldId == ObjectId.zeroId()) {
            raiseError(GenericError("Nothing to undo in ${repository.branch}"))
        }

        val isCommit = last.comment.startsWith("commit") && !last.comment.startsWith("commit (merge)")

        if (!isCommit && git.status().call().hasUncommittedChanges()) {
            raiseError(GenericError("Commit or stash your changes before undoing \"${last.comment}\""))
        }

        git.reset()
            .setMode(if (isCommit) ResetCommand.ResetType.SOFT else ResetCommand.ResetType.HARD)
            .setRef(last.oldId.name)
            .call()

        Unit
    }
}
