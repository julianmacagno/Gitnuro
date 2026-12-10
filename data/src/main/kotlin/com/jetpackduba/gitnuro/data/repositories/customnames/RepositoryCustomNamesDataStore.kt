package com.jetpackduba.gitnuro.data.repositories.customnames

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow

val repositoryCustomNamesPreference = stringPreferencesKey("repository_custom_names")

class RepositoryCustomNamesDataStore(
    private val dataStore: DataStore<Preferences>
) : DataStore<Preferences> by dataStore, Flow<Preferences> by dataStore.data
