package com.jetpackduba.gitnuro.domain.usecases.repositories.customnames

import com.jetpackduba.gitnuro.common.systemSeparator
import com.jetpackduba.gitnuro.domain.repositories.RepositoryCustomNamesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RepositoryCustomNamesUseCasesTest {
    private val s = systemSeparator
    private val worktree = "${s}home${s}user${s}projects${s}backend"
    private val gitDir = "$worktree$s.git"

    private val repository = FakeRepositoryCustomNamesRepository()
    private val setName = SetRepositoryCustomNameUseCase(repository)
    private val removeName = RemoveRepositoryCustomNameUseCase(repository)

    @Test
    fun `worktree, git dir and trailing separator share the same key`() {
        assertEquals(worktree, worktree.toCustomNameKey())
        assertEquals(worktree, gitDir.toCustomNameKey())
        assertEquals(worktree, "$gitDir$s".toCustomNameKey())
        assertEquals(worktree, "$worktree$s".toCustomNameKey())
    }

    @Test
    fun `name set from the git dir is found from the worktree`() = runBlocking {
        setName(gitDir, "API")

        assertEquals(mapOf(worktree to "API"), repository.names.value)
        assertEquals("API", repository.names.value.customNameFor(worktree))
        assertEquals("API", repository.names.value.displayNameFor(gitDir))
    }

    @Test
    fun `display name falls back to the directory name`() {
        assertEquals("backend", emptyMap<String, String>().displayNameFor(gitDir))
        assertNull(emptyMap<String, String>().customNameFor(worktree))
    }

    @Test
    fun `name is trimmed and kept on a single line`() = runBlocking {
        setName(worktree, "  Mi\nAPI  ")

        assertEquals("Mi API", repository.names.value[worktree])
    }

    @Test
    fun `blank name removes the custom name`() = runBlocking {
        setName(worktree, "API")
        setName(worktree, "   ")

        assertEquals(emptyMap<String, String>(), repository.names.value)
    }

    @Test
    fun `name equal to the directory name removes the custom name`() = runBlocking {
        setName(worktree, "API")
        setName(worktree, "backend")

        assertEquals(emptyMap<String, String>(), repository.names.value)
    }

    @Test
    fun `remove accepts the git dir path`() = runBlocking {
        setName(worktree, "API")
        removeName(gitDir)

        assertEquals(emptyMap<String, String>(), repository.names.value)
    }

    private class FakeRepositoryCustomNamesRepository : RepositoryCustomNamesRepository {
        val names = MutableStateFlow<Map<String, String>>(emptyMap())
        override val customNames: Flow<Map<String, String>> = names

        override suspend fun setCustomName(repositoryPath: String, name: String) {
            names.value += repositoryPath to name
        }

        override suspend fun removeCustomName(repositoryPath: String) {
            names.value -= repositoryPath
        }
    }
}
