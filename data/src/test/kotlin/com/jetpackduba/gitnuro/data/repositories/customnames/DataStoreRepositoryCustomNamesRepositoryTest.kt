package com.jetpackduba.gitnuro.data.repositories.customnames

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class DataStoreRepositoryCustomNamesRepositoryTest {
    @TempDir
    lateinit var tempDir: File

    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: RepositoryCustomNamesDataStore
    private lateinit var repository: DataStoreRepositoryCustomNamesRepository

    @BeforeEach
    fun setUp() {
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val preferences = PreferenceDataStoreFactory.createWithPath(scope = scope) {
            File(tempDir, "names.preferences_pb").absolutePath.toPath()
        }
        dataStore = RepositoryCustomNamesDataStore(preferences)
        repository = DataStoreRepositoryCustomNamesRepository(dataStore)
    }

    @AfterEach
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `is empty when nothing was saved`() = runBlocking {
        assertEquals(emptyMap<String, String>(), repository.customNames.first())
    }

    @Test
    fun `saves, overwrites and removes names`() = runBlocking {
        repository.setCustomName("/repos/a", "Backend")
        repository.setCustomName("/repos/b", "Frontend")
        repository.setCustomName("/repos/a", "API")

        assertEquals(mapOf("/repos/a" to "API", "/repos/b" to "Frontend"), repository.customNames.first())

        repository.removeCustomName("/repos/a")

        assertEquals(mapOf("/repos/b" to "Frontend"), repository.customNames.first())
    }

    @Test
    fun `removing an unknown path changes nothing`() = runBlocking {
        repository.setCustomName("/repos/a", "API")
        repository.removeCustomName("/repos/unknown")

        assertEquals(mapOf("/repos/a" to "API"), repository.customNames.first())
    }

    @Test
    fun `corrupted data is treated as empty and can be overwritten`() = runBlocking {
        dataStore.edit { it[repositoryCustomNamesPreference] = "{not json" }

        assertEquals(emptyMap<String, String>(), repository.customNames.first())

        repository.setCustomName("/repos/a", "API")

        assertEquals(mapOf("/repos/a" to "API"), repository.customNames.first())
    }
}
