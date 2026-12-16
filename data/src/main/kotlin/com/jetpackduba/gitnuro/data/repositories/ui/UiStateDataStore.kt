package com.jetpackduba.gitnuro.data.repositories.ui

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow

val windowPlacementPreference get() = intPreferencesKey("window_placement")
val firstPaneWidthPreference get() = floatPreferencesKey("first_pane_width")
val thirdPaneWidthPreference get() = floatPreferencesKey("third_pane_width")
val whatsNewSeenVersionCodePreference get() = intPreferencesKey("whats_new_seen_version_code")
val minimizedSidePanelSelectorsPreference get() = stringSetPreferencesKey("minimized_side_panel_selectors")

class UiStateDataStore(
    private val dataStore: DataStore<Preferences>
) : DataStore<Preferences> by dataStore, Flow<Preferences> by dataStore.data
