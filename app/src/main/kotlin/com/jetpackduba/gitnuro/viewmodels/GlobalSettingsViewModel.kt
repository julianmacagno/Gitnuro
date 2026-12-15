package com.jetpackduba.gitnuro.viewmodels

import androidx.compose.runtime.Immutable
import com.jetpackduba.gitnuro.LogsRepository
import com.jetpackduba.gitnuro.TabViewModel
import com.jetpackduba.gitnuro.common.flows.combine
import kotlinx.coroutines.flow.combine
import com.jetpackduba.gitnuro.common.printError
import com.jetpackduba.gitnuro.domain.models.AppLanguage
import com.jetpackduba.gitnuro.domain.models.AvatarProviderType
import com.jetpackduba.gitnuro.domain.models.GlobalConfig
import com.jetpackduba.gitnuro.domain.models.LogStyle
import com.jetpackduba.gitnuro.domain.models.ProxyType
import com.jetpackduba.gitnuro.domain.models.RequestDeleteBranch
import com.jetpackduba.gitnuro.domain.models.ui.LinesHeightType
import com.jetpackduba.gitnuro.domain.models.ui.Theme
import com.jetpackduba.gitnuro.domain.services.GlobalSettingsService
import com.jetpackduba.gitnuro.extensions.stateIn
import com.jetpackduba.gitnuro.system.OpenUrlInBrowserUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "SettingsViewModel"

class GlobalSettingsViewModel @Inject constructor(
    private val globalSettingsService: GlobalSettingsService,
    private val logsRepository: LogsRepository,
    private val openUrlInBrowserUseCase: OpenUrlInBrowserUseCase,
    val accounts: GitAccountsViewModel,
) : TabViewModel() {
    override fun onClear() {
        accounts.onClear()
        super.onClear()
    }

    val settingsViewState = settingsState()
        .stateIn(emptySettingsState())

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.SetConfig -> setAppConfiguration(action.configuration)
            SettingsAction.OpenLogsFolder -> openLogsFolderInFileExplorer()
        }
    }

    private fun setAppConfiguration(globalConfig: GlobalConfig) = viewModelScope.launch {
        globalSettingsService.setConfiguration(globalConfig)
    }

    fun openLogsFolderInFileExplorer() {
        try {
            openUrlInBrowserUseCase(logsRepository.logsDirectory.absolutePath)
        } catch (e: Exception) {
            printError(TAG, "Failed to open logs dir: ${e.message.orEmpty()}", e)
        }
    }

    private fun settingsState(): Flow<SettingsViewState> {
        return combine(
            globalSettingsService.appLanguage,
            globalSettingsService.scaleUi,
            globalSettingsService.theme,
            globalSettingsService.customTheme,
            globalSettingsService.linesHeightType,
            globalSettingsService.dateFormatUseDefault,
            globalSettingsService.dateFormatCustomFormat,
            globalSettingsService.dateFormatIs24h,
            globalSettingsService.dateFormatUseRelative,
            globalSettingsService.showAuthorInLog,
            globalSettingsService.showAuthorWithEmailInLog,
            globalSettingsService.avatarProvider,
            globalSettingsService.groupBranchesWithRemotes,
            globalSettingsService.requestDeleteBranch,
            globalSettingsService.swapStatusPanes,
            globalSettingsService.showDiffWithLog,
            globalSettingsService.pullWithRebase,
            globalSettingsService.pushWithLease,
            globalSettingsService.fastForwardMerge,
            globalSettingsService.autoStashOnMerge,
            globalSettingsService.cloneDefaultDirectory,
            globalSettingsService.useProxy,
            globalSettingsService.proxyUseAuth,
            globalSettingsService.proxyType,
            globalSettingsService.proxyHostName,
            globalSettingsService.proxyPortNumber,
            globalSettingsService.proxyHostUser,
            globalSettingsService.proxyHostPassword,
            globalSettingsService.verifySsl,
            globalSettingsService.cacheCredentialsInMemory,
            globalSettingsService.terminalPath,
        ) { appLanguage,
            scaleUi,
            theme,
            customTheme,
            linesHeightType,
            dateFormatUseDefault,
            dateFormatCustomFormat,
            dateFormatIs24h,
            dateFormatUseRelative,
            showAuthorInLog,
            showAuthorWithEmailInLog,
            avatarProvider,
            groupBranchesWithRemotes,
            requestDeleteBranch,
            swapStatusPanes,
            showDiffWithLog,
            pullWithRebase,
            pushWithLease,
            fastForwardMerge,
            autoStashOnMerge,
            cloneDefaultDirectory,
            useProxy,
            proxyUseAuth,
            proxyType,
            proxyHostName,
            proxyPortNumber,
            proxyHostUser,
            proxyHostPassword,
            verifySsl,
            cacheCredentialsInMemory,
            terminalPath ->

            SettingsViewState(
                appLanguage,
                scaleUi,
                theme,
                customTheme,
                linesHeightType,
                dateFormatUseDefault,
                dateFormatCustomFormat,
                dateFormatIs24h,
                dateFormatUseRelative,
                showAuthorInLog,
                showAuthorWithEmailInLog,
                avatarProvider,
                groupBranchesWithRemotes,
                requestDeleteBranch,
                swapStatusPanes,
                showDiffWithLog,
                pullWithRebase,
                pushWithLease,
                fastForwardMerge,
                autoStashOnMerge,
                cloneDefaultDirectory,
                useProxy,
                proxyUseAuth,
                proxyType,
                proxyHostName,
                proxyPortNumber,
                proxyHostUser,
                proxyHostPassword,
                verifySsl,
                cacheCredentialsInMemory,
                terminalPath,
            )
        }.combine(globalSettingsService.autoFetchAll) { state, autoFetchAll ->
            state.copy(autoFetchAll = autoFetchAll)
        }.combine(globalSettingsService.diffContextLines) { state, diffContextLines ->
            state.copy(diffContextLines = diffContextLines)
        }.combine(globalSettingsService.hideSidePanel) { state, hideSidePanel ->
            state.copy(hideSidePanel = hideSidePanel)
        }.combine(globalSettingsService.refsInGraphColumn) { state, value ->
            state.copy(refsInGraphColumn = value)
        }.combine(globalSettingsService.tintLogRows) { state, value ->
            state.copy(tintLogRows = value)
        }.combine(globalSettingsService.logStyle) { state, value ->
            state.copy(logStyle = value)
        }
    }

    private fun emptySettingsState(): SettingsViewState {
        return SettingsViewState(
            appLanguage = AppLanguage.SYSTEM_DEFAULT,
            scaleUi = null,
            theme = Theme.LIGHT,
            customTheme = "",
            linesHeightType = LinesHeightType.SPACED,
            dateFormatUseDefault = false,
            dateFormatCustomFormat = "",
            dateFormatIs24h = false,
            dateFormatUseRelative = false,
            showAuthorInLog = false,
            showAuthorWithEmailInLog = false,
            avatarProvider = AvatarProviderType.Gravatar,
            groupBranchesWithRemotes = true,
            swapStatusPanes = true,
            showDiffWithLog = false,
            pullWithRebase = false,
            pushWithLease = false,
            autoFetchAll = GlobalSettingsService.DEFAULT_AUTO_FETCH_ALL,
            fastForwardMerge = GlobalSettingsService.DEFAULT_FAST_FORWARD_MERGE,
            autoStashOnMerge = false,
            requestDeleteBranch = RequestDeleteBranch.ALWAYS,
            cloneDefaultDirectory = "",
            useProxy = false,
            proxyUseAuth = false,
            proxyType = ProxyType.HTTP,
            proxyHostName = "",
            proxyPortNumber = null,
            proxyHostUser = "",
            proxyHostPassword = "",
            verifySsl = false,
            cacheCredentialsInMemory = false,
            terminalPath = "",
        )
    }
}

@Immutable
data class SettingsViewState(
    val appLanguage: AppLanguage,
    val scaleUi: Float?,
    val theme: Theme,
    val customTheme: String?,
    val linesHeightType: LinesHeightType,
    val dateFormatUseDefault: Boolean,
    val dateFormatCustomFormat: String,
    val dateFormatIs24h: Boolean,
    val dateFormatUseRelative: Boolean,
    val showAuthorInLog: Boolean,
    val showAuthorWithEmailInLog: Boolean,
    val avatarProvider: AvatarProviderType,
    val groupBranchesWithRemotes: Boolean,
    val requestDeleteBranch: RequestDeleteBranch,
    val swapStatusPanes: Boolean,
    val showDiffWithLog: Boolean,
    val pullWithRebase: Boolean,
    val pushWithLease: Boolean,
    val fastForwardMerge: Boolean,
    val autoStashOnMerge: Boolean,
    val cloneDefaultDirectory: String?,
    val useProxy: Boolean,
    val proxyUseAuth: Boolean,
    val proxyType: ProxyType,
    val proxyHostName: String?,
    val proxyPortNumber: Int?,
    val proxyHostUser: String?,
    val proxyHostPassword: String?,
    val verifySsl: Boolean,
    val cacheCredentialsInMemory: Boolean,
    val terminalPath: String?,
    val autoFetchAll: Boolean = GlobalSettingsService.DEFAULT_AUTO_FETCH_ALL,
    val diffContextLines: Int = GlobalSettingsService.DEFAULT_DIFF_CONTEXT_LINES,
    val hideSidePanel: Boolean = GlobalSettingsService.DEFAULT_HIDE_SIDE_PANEL,
    val refsInGraphColumn: Boolean = false,
    val tintLogRows: Boolean = false,
    val logStyle: LogStyle = GlobalSettingsService.DEFAULT_LOG_STYLE,
)

sealed interface SettingsAction {
    data class SetConfig(val configuration: GlobalConfig) : SettingsAction
    data object OpenLogsFolder : SettingsAction
}