package com.jetpackduba.gitnuro.viewmodels

import androidx.compose.foundation.lazy.LazyListState
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.jetpackduba.gitnuro.Screen
import com.jetpackduba.gitnuro.TabViewModel
import com.jetpackduba.gitnuro.common.printLog
import com.jetpackduba.gitnuro.compose.detachedCopy
import com.jetpackduba.gitnuro.di.TabComponent
import com.jetpackduba.gitnuro.domain.MAX_COMPLETED_TASKS_KEPT
import com.jetpackduba.gitnuro.domain.TabCoroutineScope
import com.jetpackduba.gitnuro.domain.credentials.CredentialsState
import com.jetpackduba.gitnuro.domain.credentials.CredentialsStateManager
import com.jetpackduba.gitnuro.domain.errors.Either
import com.jetpackduba.gitnuro.domain.errors.okOrNull
import com.jetpackduba.gitnuro.domain.extensions.removeGitSuffix
import com.jetpackduba.gitnuro.domain.interfaces.IFileChangesWatcher
import com.jetpackduba.gitnuro.domain.interfaces.IInitLocalRepositoryGitAction
import com.jetpackduba.gitnuro.domain.models.RepositorySelectionState
import com.jetpackduba.gitnuro.domain.repositories.CompletedTask
import com.jetpackduba.gitnuro.domain.repositories.FailureSeverity
import com.jetpackduba.gitnuro.domain.repositories.RecentRepositoriesRepository
import com.jetpackduba.gitnuro.domain.repositories.RepositoryCustomNamesRepository
import com.jetpackduba.gitnuro.domain.repositories.RepositoryDataRepository
import com.jetpackduba.gitnuro.domain.repositories.RepositoryStateRepository
import com.jetpackduba.gitnuro.domain.usecases.AutoFetchAllUseCase
import com.jetpackduba.gitnuro.domain.usecases.GetWorktreeUseCase
import com.jetpackduba.gitnuro.domain.usecases.FilterValidRepositoriesUseCase
import com.jetpackduba.gitnuro.domain.usecases.OpenRepositoryUseCase
import com.jetpackduba.gitnuro.domain.usecases.SetRepositorySelectionStateToNoneUseCase
import com.jetpackduba.gitnuro.domain.usecases.repositories.customnames.RemoveRepositoryCustomNameUseCase
import com.jetpackduba.gitnuro.domain.usecases.repositories.customnames.SetRepositoryCustomNameUseCase
import com.jetpackduba.gitnuro.domain.usecases.repositories.customnames.displayNameFor
import com.jetpackduba.gitnuro.domain.usecases.repositories.recent.RemoveRecentRepositoryUseCase
import com.jetpackduba.gitnuro.extensions.stateIn
import com.jetpackduba.gitnuro.system.OpenFilePickerUseCase
import com.jetpackduba.gitnuro.system.OpenUrlInBrowserUseCase
import com.jetpackduba.gitnuro.system.PickerType
import com.jetpackduba.gitnuro.ui.AppViewModel
import com.jetpackduba.gitnuro.ui.CommitAuthorRequestHolder
import com.jetpackduba.gitnuro.ui.IVerticalSplitPaneConfig
import com.jetpackduba.gitnuro.ui.VerticalSplitPaneConfig
import com.jetpackduba.gitnuro.ui.components.TabInformationProvider
import com.jetpackduba.gitnuro.updates.Update
import com.jetpackduba.gitnuro.updates.UpdatesRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

private const val MIN_TIME_AFTER_GIT_OPERATION = 2000L

private const val TAG = "RepositoryTabViewModel"

/**
 * Contains all the information related to a tab and its subcomponents (smaller composables like the log, branches,
 * commit changes, etc.). It holds a reference to every view model because this class lives as long as the tab is open (survives
 * across full app recompositions), therefore, tab's content can be recreated with these view models.
 */
class RepositoryTabViewModel @AssistedInject constructor(
    private val initLocalRepositoryGitAction: IInitLocalRepositoryGitAction,
    private val recentRepositoriesStateHolder: RecentRepositoriesRepository,
    private val fileChangesWatcher: IFileChangesWatcher,
    private val credentialsStateManager: CredentialsStateManager,
    private val commitAuthorRequestHolder: CommitAuthorRequestHolder,
    private val openFilePickerUseCase: OpenFilePickerUseCase,
    private val openUrlInBrowserUseCase: OpenUrlInBrowserUseCase,
    private val tabScope: TabCoroutineScope,
    private val verticalSplitPaneConfig: VerticalSplitPaneConfig,
    private val openRepositoryUseCase: OpenRepositoryUseCase,
    private val filterValidRepositoriesUseCase: FilterValidRepositoriesUseCase,
    private val repositoryDataRepository: RepositoryDataRepository,
    private val repositoryStateRepository: RepositoryStateRepository,
    private val setRepositorySelectionStateToNoneUseCase: SetRepositorySelectionStateToNoneUseCase,
    private val tabComponent: TabComponent,
    private val removeRecentRepositoryUseCase: RemoveRecentRepositoryUseCase,
    private val getWorktreeUseCase: GetWorktreeUseCase,
    private val appViewModel: AppViewModel,
    private val autoFetchAllUseCase: AutoFetchAllUseCase,
    private val repositoryCustomNamesRepository: RepositoryCustomNamesRepository,
    private val setRepositoryCustomNameUseCase: SetRepositoryCustomNameUseCase,
    private val removeRepositoryCustomNameUseCase: RemoveRepositoryCustomNameUseCase,
    @Assisted private val initialPath: String?,
    updatesRepository: UpdatesRepository,
) : IVerticalSplitPaneConfig by verticalSplitPaneConfig,
    TabViewModel(),
    TabInformationProvider {
    @AssistedFactory
    interface Factory {
        fun create(initialPath: String?): RepositoryTabViewModel
    }

    val recentRepositories = recentRepositoriesStateHolder
        .recentRepositoriesPaths
        .map { it.toList() }
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            emptyList()
        )

    val repositoryCustomNames: StateFlow<Map<String, String>> = repositoryCustomNamesRepository
        .customNames
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            emptyMap()
        )

    var isLoaded = false
        private set

    val savedStates = mutableMapOf<String, Pair<Any?, Any?>>()

    val viewModelsMap = mutableMapOf<NavKey, TabViewModel>()

    fun <T : TabViewModel> getViewModel(key: NavKey, provideVM: (TabComponent) -> T): T {
        if (!viewModelsMap.contains(key)) {
            viewModelsMap[key] = provideVM(tabComponent)
        }

        return viewModelsMap.getValue(key) as T
    }

    fun removeViewModel(key: NavKey) {
        if (!backStack.contains(key)) {
            printLog(TAG, "TAB ${tabName.value} - Removing view model for key $key")
            viewModelsMap[key]?.onClear()
            viewModelsMap.remove(key)
        } else {
            printLog(TAG, "TAB ${tabName.value} - Keeping view model for key $key")
        }
    }


    private val allErrors = repositoryStateRepository
        .completedTasks
        .map { it.filterIsInstance<CompletedTask.Failure>() }
        .distinctUntilChanged()

    private val alreadyDisplayedCompletedTasks = MutableStateFlow<List<CompletedTask>>(emptyList())

    val severeErrors = combine(
        allErrors,
        alreadyDisplayedCompletedTasks.filterIsInstance<List<CompletedTask.Failure>>()
    ) { allErrors, alreadyDisplayedErrors ->
        allErrors - alreadyDisplayedErrors
    }
        .map { it.filter { it.severity == FailureSeverity.HIGH } }
        .distinctUntilChanged()
        .stateIn(emptyList())

    val notifications = combine(
        repositoryStateRepository.completedTasks,
        alreadyDisplayedCompletedTasks,
    ) { tasks, alreadyDisplayedTasks ->
        tasks - alreadyDisplayedTasks
    }
        .map { tasks ->
            tasks.filter { task ->
                when (task) {
                    is CompletedTask.Failure if task.severity == FailureSeverity.HIGH -> false
                    else -> true
                }
            }
        }
        .stateIn(emptyList())

    val repositorySelectionState: StateFlow<RepositorySelectionState> =
        repositoryDataRepository.repositorySelectionState


    val repositoryPath = repositoryDataRepository
        .repositorySelectionState
        .map { state ->
            ((state as? RepositorySelectionState.Open)?.path ?: initialPath)?.removeGitSuffix()
        }
        .stateIn(null)

    /**
     * Path that identifies this repository for its custom name: the worktree, as in the recent repositories list.
     * The selection state holds the ".git" directory, which for a submodule lives inside the parent repository.
     */
    val customNamePath: StateFlow<String?> = repositoryDataRepository
        .repositorySelectionState
        .mapLatest { state ->
            if (state is RepositorySelectionState.Open) {
                getWorktreeUseCase().okOrNull() ?: state.path
            } else {
                initialPath
            }
        }
        .stateIn(initialPath)

    override val tabName: StateFlow<String?> = combine(
        customNamePath,
        repositoryCustomNamesRepository.customNames,
    ) { path, customNames ->
        path?.let { customNames.displayNameFor(it) }
    }
        .stateIn(null)

    override val extraInfo: StateFlow<String?> = repositoryPath

    override val isBackgroundTaskRunning: StateFlow<Boolean> = repositoryStateRepository.isBackgroundTaskRunning

    fun autoFetchAll() {
        viewModelScope.launch { autoFetchAllUseCase() }
    }

    val persistedPath: String?
        get() = when (val state = repositorySelectionState.value) {
            is RepositorySelectionState.Open -> state.path
            is RepositorySelectionState.Opening -> state.path
            RepositorySelectionState.Unknown -> initialPath
            RepositorySelectionState.None -> null
        }

    val backStack = NavBackStack<Screen>(
        if (initialPath == null) {
            Screen.Welcome
        } else {
            Screen.RepositoryLoading
        }
    )

    val processingTask = repositoryStateRepository.currentTask
        .debounce(300L.milliseconds)
        .stateIn(initialValue = null)

    val credentialsState = credentialsStateManager.credentialsState
    val commitAuthorRequestState = commitAuthorRequestHolder.requestState


    fun openRepository(directory: String) {
        viewModelScope.launch {
            printLog(TAG, "Trying to open repository ${directory}")

            openRepositoryUseCase(directory)
        }
    }

    /**
     * Opens the repository in this tab, unless another tab of the active group already has it open: that one is selected.
     */
    fun openRepositoryOrSelectExisting(directory: String) {
        val openTab = appViewModel.findOpenTab(directory)

        if (openTab != null) {
            appViewModel.selectTab(openTab)
        } else {
            openRepository(directory)
        }
    }

    fun completedTaskAlreadyShown(task: CompletedTask) {
        alreadyDisplayedCompletedTasks.update {
            it
                .toMutableList()
                .apply { add(task) }
                .takeLast(MAX_COMPLETED_TASKS_KEPT)
        }
    }

    fun credentialsDenied() {
        credentialsStateManager.credentialsDenied()
    }

    fun httpCredentialsAccepted(user: String, password: String) {
        credentialsStateManager.httpCredentialsAccepted(user, password)
    }

    fun sshCredentialsAccepted(password: String) {
        credentialsStateManager.sshCredentialsAccepted(password)
    }

    fun gpgCredentialsAccepted(password: String) {
        credentialsStateManager.gpgCredentialsAccepted(password)
    }

    fun lfsCredentialsAccepted(user: String, password: String) {
        credentialsStateManager.lfsCredentialsAccepted(user, password)
    }

    override fun onUiDetached() {
        savedStates.replaceAll { _, (inputs, value) -> Pair(inputs, (value as? LazyListState)?.detachedCopy() ?: value) }
        viewModelsMap.values.forEach { it.onUiDetached() }
    }

    override fun dispose() {
        viewModelsMap.values.toList().forEach { it.onClear() }
        viewModelsMap.clear()
        savedStates.clear()
        onClear()
        fileChangesWatcher.close()
        tabScope.cancel()
        repositoryDataRepository.clearAll()
    }

    fun openDirectoryPicker(): String? {
        val latestDirectoryOpened = recentRepositories.value.firstOrNull()

        return openFilePickerUseCase(PickerType.DIRECTORIES, latestDirectoryOpened)
    }

    /**
     * Opens the first picked repository in this tab and the rest in new tabs.
     */
    fun openRepositoriesFromPicker() {
        val latestDirectoryOpened = recentRepositories.value.firstOrNull()
        val picked = openFilePickerUseCase.pickMultiple(PickerType.DIRECTORIES, latestDirectoryOpened)

        viewModelScope.launch {
            val directories = filterValidRepositoriesUseCase(picked)

            directories.firstOrNull()?.let { openRepositoryOrSelectExisting(it) }
            directories.drop(1).forEach { appViewModel.addNewTabFromPath(it, selectTab = false) }
        }
    }

    fun initLocalRepository(dir: String) = viewModelScope.launch {
        val repoDir = File(dir)
        initLocalRepositoryGitAction(repoDir)
        openRepository(dir)
    }

    val update: StateFlow<Update?> = updatesRepository.hasUpdatesFlow.stateIn(null)

    fun cancelOngoingTask() {
        // TODO Do something at some point?
    }

    fun openUrlInBrowser(url: String) {
        openUrlInBrowserUseCase(url)
    }

    fun setRepositoryCustomName(repositoryPath: String, name: String) = viewModelScope.launch {
        setRepositoryCustomNameUseCase(repositoryPath, name)
    }

    fun removeRepositoryFromRecent(repository: String) = viewModelScope.launch {
        removeRecentRepositoryUseCase(repository)
        removeRepositoryCustomNameUseCase(repository)
    }

    fun loadTab() {
        if (!isLoaded) {
            isLoaded = true
            if (initialPath != null) {
                openRepository(initialPath)
            } else {
                setRepositorySelectionStateToNoneUseCase()
            }
        }
    }

    /**
     * To make sure the tab opens the new repository with a clean state,
     * instead of opening the repo in the same ViewModel we simply create a new tab with a new TabViewModel
     * replacing the current tab
     */
    fun openAnotherRepository(directory: String) {
        viewModelScope.launch {
            val worktree = getWorktreeUseCase()

            if (worktree is Either.Ok) {
                appViewModel.addNewTabFromPath(directory, true, this@RepositoryTabViewModel)
            }
        }
    }
}
