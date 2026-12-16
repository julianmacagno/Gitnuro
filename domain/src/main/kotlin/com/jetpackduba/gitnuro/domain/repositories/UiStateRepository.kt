package com.jetpackduba.gitnuro.domain.repositories

import com.jetpackduba.gitnuro.domain.models.ui.WindowPlacement
import kotlinx.coroutines.flow.Flow

interface UiStateRepository {
    val windowPlacement: Flow<WindowPlacement?>

    val firstPaneWidth: Flow<Float?>
    val thirdPaneWidth: Flow<Float?>
    val whatsNewSeenVersionCode: Flow<Int?>
    val minimizedSidePanelSelectors: Flow<Set<String>?>

    suspend fun windowPlacement(value: WindowPlacement)
    suspend fun firstPaneWidth(value: Float)
    suspend fun thirdPaneWidth(value: Float)
    suspend fun whatsNewSeenVersionCode(value: Int)
    suspend fun minimizedSidePanelSelectors(value: Set<String>)
}