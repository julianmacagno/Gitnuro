package com.jetpackduba.gitnuro.domain.usecases

import com.jetpackduba.gitnuro.domain.UseCaseExecutor
import com.jetpackduba.gitnuro.domain.interfaces.IUndoLastOperationGitAction
import com.jetpackduba.gitnuro.domain.models.TaskType
import javax.inject.Inject

class UndoLastOperationUseCase @Inject constructor(
    private val undoLastOperationGitAction: IUndoLastOperationGitAction,
    private val useCaseExecutor: UseCaseExecutor,
) {
    operator fun invoke() = useCaseExecutor.executeLaunch(
        taskType = TaskType.Undo,
        dataToRefresh = arrayOf(DataToRefresh.ALL),
    ) { repositoryPath ->
        undoLastOperationGitAction(repositoryPath)
    }
}
