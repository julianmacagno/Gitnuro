package com.jetpackduba.gitnuro.data.git.log

import com.jetpackduba.gitnuro.data.git.JGit
import com.jetpackduba.gitnuro.domain.errors.Either
import kotlinx.coroutines.runBlocking
import org.eclipse.jgit.api.Git
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class UndoLastOperationGitActionTest {
    @TempDir
    lateinit var dir: File

    private val action = UndoLastOperationGitAction(JGit { error("not Windows") })

    private fun Git.commitFile(name: String, content: String) = run {
        File(repository.workTree, name).writeText(content)
        add().addFilepattern(name).call()
        commit().setMessage(name).call()
    }

    @Test
    fun `undoing a commit keeps its changes staged`() = runBlocking {
        val git = Git.init().setDirectory(dir).call()
        val first = git.commitFile("a.txt", "a")
        git.commitFile("b.txt", "b")

        assertTrue(action(dir.path) is Either.Ok)

        assertEquals(first, git.repository.resolve("HEAD"))
        assertEquals(setOf("b.txt"), git.status().call().added)
    }

    @Test
    fun `undoing a merge goes back to the tree before it`() = runBlocking {
        val git = Git.init().setDirectory(dir).call()
        val main = git.repository.branch
        val first = git.commitFile("a.txt", "a")
        git.checkout().setCreateBranch(true).setName("feature").call()
        git.commitFile("b.txt", "b")
        git.checkout().setName(main).call()
        git.merge().include(git.repository.resolve("feature")).call()

        assertTrue(action(dir.path) is Either.Ok)

        assertEquals(first, git.repository.resolve("HEAD"))
        assertTrue(git.status().call().isClean)
        assertTrue(!File(dir, "b.txt").exists())
    }

    @Test
    fun `refuses to undo a merge over uncommitted changes`() = runBlocking {
        val git = Git.init().setDirectory(dir).call()
        val main = git.repository.branch
        git.commitFile("a.txt", "a")
        git.checkout().setCreateBranch(true).setName("feature").call()
        git.commitFile("b.txt", "b")
        git.checkout().setName(main).call()
        val merged = git.merge().include(git.repository.resolve("feature")).call().newHead
        File(dir, "a.txt").writeText("changed")

        assertTrue(action(dir.path) is Either.Err)
        assertEquals(merged, git.repository.resolve("HEAD"))
        assertEquals("changed", File(dir, "a.txt").readText())
    }
}
