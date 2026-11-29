package com.jetpackduba.gitnuro.data.git.branches

import com.jetpackduba.gitnuro.data.git.JGit
import com.jetpackduba.gitnuro.domain.errors.Either
import com.jetpackduba.gitnuro.domain.models.Branch
import kotlinx.coroutines.runBlocking
import org.eclipse.jgit.api.Git
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class GetTrackingBranchGitActionTest {
    @TempDir
    lateinit var dir: File

    @Test
    fun `counts the remote commits that are pending to pull`() = runBlocking {
        val origin = Git.init().setDirectory(File(dir, "origin")).call()
        origin.commit().setMessage("first").call()
        val branchName = origin.repository.branch

        val clone = Git.cloneRepository().setURI(origin.repository.directory.parent).setDirectory(File(dir, "clone")).call()
        origin.commit().setMessage("second").call()
        origin.commit().setMessage("third").call()
        clone.fetch().call()

        val action = GetTrackingBranchGitAction(JGit { error("not Windows") })
        val branch = Branch("", "refs/heads/$branchName", isLocal = true, trackingBranch = null)
        val tracking = (action(clone.repository.workTree.path, branch) as Either.Ok).value

        assertEquals(2, tracking?.behindCount)
    }
}
