package com.jetpackduba.gitnuro.data.git.remote_operations

import com.jetpackduba.gitnuro.data.git.JGit
import com.jetpackduba.gitnuro.domain.errors.Either
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.eclipse.jgit.api.Git
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class FetchBranchGitActionTest {
    @TempDir
    lateinit var dir: File

    private val jgit = JGit { error("not Windows") }
    private val action = FetchBranchGitAction(HandleTransportGitAction(mockk(), mockk(), jgit), jgit)

    private fun Git.commitFile(name: String) = run {
        File(repository.workTree, name).writeText(name)
        add().addFilepattern(name).call()
        commit().setMessage(name).call()
    }

    /** origin has "feature"; clone sits on main with a local "feature" at the same commit. */
    private fun setup(): Pair<Git, Git> {
        val origin = Git.init().setDirectory(File(dir, "origin")).setInitialBranch("main").call()
        origin.commitFile("a")
        origin.branchCreate().setName("feature").call()
        val clone = Git.cloneRepository().setURI(origin.repository.directory.toURI().toString())
            .setDirectory(File(dir, "clone")).call()
        clone.branchCreate().setName("feature").setStartPoint("origin/feature").call()
        origin.checkout().setName("feature").call()
        origin.commitFile("b")
        return origin to clone
    }

    @Test
    fun `fast-forwards a local branch that isn't checked out`() = runBlocking {
        val (origin, clone) = setup()
        val path = clone.repository.workTree.path

        assertTrue(action(path, "origin", "feature", "feature") is Either.Ok)

        val tip = origin.repository.resolve("feature")
        assertEquals(tip, clone.repository.resolve("refs/remotes/origin/feature"))
        assertEquals(tip, clone.repository.resolve("refs/heads/feature"))
    }

    @Test
    fun `fetch only leaves the local branch alone`() = runBlocking {
        val (origin, clone) = setup()
        val before = clone.repository.resolve("refs/heads/feature")

        assertTrue(action(clone.repository.workTree.path, "origin", "feature", null) is Either.Ok)

        assertEquals(origin.repository.resolve("feature"), clone.repository.resolve("refs/remotes/origin/feature"))
        assertEquals(before, clone.repository.resolve("refs/heads/feature"))
    }

    @Test
    fun `refuses to update a diverged local branch`() = runBlocking {
        val (_, clone) = setup()
        clone.checkout().setName("feature").call()
        val local = clone.commitFile("c")
        clone.checkout().setName("main").call()

        assertTrue(action(clone.repository.workTree.path, "origin", "feature", "feature") is Either.Err)
        assertEquals(local, clone.repository.resolve("refs/heads/feature"))
    }
}
