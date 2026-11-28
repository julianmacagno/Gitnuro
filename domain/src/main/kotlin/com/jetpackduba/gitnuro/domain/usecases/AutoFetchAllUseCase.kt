package com.jetpackduba.gitnuro.domain.usecases

import com.jetpackduba.gitnuro.common.TabScope
import com.jetpackduba.gitnuro.common.printLog
import com.jetpackduba.gitnuro.domain.UseCaseExecutor
import com.jetpackduba.gitnuro.domain.interfaces.IFetchAllRemotesGitAction
import com.jetpackduba.gitnuro.domain.models.RepositorySelectionState
import com.jetpackduba.gitnuro.domain.models.TaskType
import com.jetpackduba.gitnuro.domain.repositories.RepositoryDataRepository
import com.jetpackduba.gitnuro.domain.repositories.RepositoryStateRepository
import com.jetpackduba.gitnuro.domain.services.GlobalSettingsService
import kotlinx.coroutines.flow.first
import javax.inject.Inject

private const val TAG = "AutoFetchAllUseCase"

@TabScope
class AutoFetchAllUseCase @Inject constructor(
    private val globalSettingsService: GlobalSettingsService,
    private val repositoryDataRepository: RepositoryDataRepository,
    private val repositoryStateRepository: RepositoryStateRepository,
    private val fetchAllGitAction: IFetchAllRemotesGitAction,
    private val useCaseExecutor: UseCaseExecutor,
) {
    suspend operator fun invoke() {
        val selectionState = repositoryDataRepository.repositorySelectionState.value
        val currentTask = repositoryStateRepository.currentTask.value

        when {
            selectionState !is RepositorySelectionState.Open -> return skip("repository is not open ($selectionState)")
            currentTask != null -> return skip("foreground task running ($currentTask)")
            repositoryStateRepository.isBackgroundTaskRunning.value -> return skip("another background task is running")
            !globalSettingsService.autoFetchAll.first() -> return skip("setting is disabled")
        }

        printLog(TAG, "Starting auto fetch")

        useCaseExecutor.executeLaunch(
            taskType = TaskType.Fetch,
            refreshEvenIfFailed = true,
            isForegroundTask = false,
            dataToRefresh = arrayOf(DataToRefresh.LOG),
        ) { repositoryPath ->
            fetchAllGitAction(repositoryPath, null)
        }
    }

    private fun skip(reason: String) = printLog(TAG, "Auto fetch skipped: $reason")
}
