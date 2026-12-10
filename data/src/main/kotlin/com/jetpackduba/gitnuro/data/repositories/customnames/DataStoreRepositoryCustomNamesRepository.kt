package com.jetpackduba.gitnuro.data.repositories.customnames

import com.jetpackduba.gitnuro.data.extensions.get
import com.jetpackduba.gitnuro.domain.repositories.RepositoryCustomNamesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import javax.inject.Inject

class DataStoreRepositoryCustomNamesRepository @Inject constructor(
    private val dataStore: RepositoryCustomNamesDataStore,
) : RepositoryCustomNamesRepository {
    override val customNames: Flow<Map<String, String>> = dataStore[repositoryCustomNamesPreference]
        .map { decode(it) }

    override suspend fun setCustomName(repositoryPath: String, name: String) {
        updateNames { it + (repositoryPath to name) }
    }

    override suspend fun removeCustomName(repositoryPath: String) {
        updateNames { it - repositoryPath }
    }

    // Read and write inside the same updateData call so concurrent changes are not lost
    private suspend fun updateNames(transform: (Map<String, String>) -> Map<String, String>) {
        dataStore.updateData { preferences ->
            val updated = transform(decode(preferences[repositoryCustomNamesPreference]))

            preferences.toMutablePreferences().apply {
                if (updated.isEmpty()) {
                    remove(repositoryCustomNamesPreference)
                } else {
                    this[repositoryCustomNamesPreference] = json.encodeToString(updated)
                }
            }
        }
    }

    private fun decode(value: String?): Map<String, String> {
        if (value.isNullOrBlank()) return emptyMap()

        // A corrupted file must not break the app: names are cosmetic, start over instead
        return runCatching { json.decodeFromString<Map<String, String>>(value) }.getOrDefault(emptyMap())
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
