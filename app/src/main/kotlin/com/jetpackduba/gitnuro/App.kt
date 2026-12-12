@file:OptIn(ExperimentalComposeUiApi::class)

package com.jetpackduba.gitnuro

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.LocalTextContextMenu
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.navigation3.runtime.NavKey
import com.jetpackduba.gitnuro.app.generated.resources.Res
import com.jetpackduba.gitnuro.app.generated.resources.logo
import com.jetpackduba.gitnuro.avatarproviders.GravatarAvatarProvider
import com.jetpackduba.gitnuro.avatarproviders.NoneAvatarProvider
import com.jetpackduba.gitnuro.common.AppConstants
import com.jetpackduba.gitnuro.common.systemSeparator
import com.jetpackduba.gitnuro.data.DataStoreFilesProvider
import com.jetpackduba.gitnuro.data.git.signers.AppGpgSigner
import com.jetpackduba.gitnuro.data.git.signers.SshSigner
import com.jetpackduba.gitnuro.data.migrations.MigrationsManager
import com.jetpackduba.gitnuro.domain.TempFilesManager
import com.jetpackduba.gitnuro.domain.credentials.CredentialsRequest
import com.jetpackduba.gitnuro.domain.models.*
import com.jetpackduba.gitnuro.domain.repositories.CompletedTask
import com.jetpackduba.gitnuro.domain.repositories.UiStateRepository
import com.jetpackduba.gitnuro.domain.services.GlobalSettingsService
import com.jetpackduba.gitnuro.domain.usecases.ObserveAndApplyProxySettingsUseCase
import com.jetpackduba.gitnuro.domain.usecases.uistate.GetWindowPlacementUseCase
import com.jetpackduba.gitnuro.extensions.toAppWindowPlacement
import com.jetpackduba.gitnuro.extensions.toComposeWindowPlacement
import com.jetpackduba.gitnuro.extensions.toLocaleValue
import com.jetpackduba.gitnuro.keybindings.KeybindingOption
import com.jetpackduba.gitnuro.keybindings.matchesBinding
import com.jetpackduba.gitnuro.lfs.AppLfsFactory
import com.jetpackduba.gitnuro.theme.AppTheme
import com.jetpackduba.gitnuro.theme.ColorsScheme
import com.jetpackduba.gitnuro.theme.dialogOverlay
import com.jetpackduba.gitnuro.theme.onBackgroundSecondary
import com.jetpackduba.gitnuro.ui.AppTab
import com.jetpackduba.gitnuro.ui.AppViewModel
import com.jetpackduba.gitnuro.ui.components.TabGroupSelector
import com.jetpackduba.gitnuro.ui.components.TabInformation
import com.jetpackduba.gitnuro.ui.components.TabsRow
import com.jetpackduba.gitnuro.ui.context_menu.AppPopupMenu
import com.jetpackduba.gitnuro.ui.context_menu.tabContextMenu
import com.jetpackduba.gitnuro.ui.dialogs.RepositoryCustomNameDialog
import com.jetpackduba.gitnuro.ui.dialogs.WhatsNew
import com.jetpackduba.gitnuro.ui.dialogs.WhatsNewDialog
import com.jetpackduba.gitnuro.viewmodels.RepositoryTabViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.serialization.json.Json
import org.eclipse.jgit.lib.GpgConfig
import org.eclipse.jgit.lib.Signers
import org.eclipse.jgit.util.LfsFactory
import org.jetbrains.compose.resources.painterResource
import java.io.File
import java.nio.file.Paths
import java.util.*
import javax.inject.Inject

private const val TAG = "App"
private const val MAX_CHARS_CURRENT_TAB_NAME = 250
private const val NEW_TAB_DEFAULT_NAME = "New tab"

sealed interface Screen : NavKey {
    data object Welcome : Screen
    data object RepositoryLoading : Screen
    data object RepositoryOpen : Screen
    data class GlobalSettings(val openAccounts: Boolean = false) : Screen
    data object AppInfo : Screen
    data object CloneRepository : Screen
    data class BranchRename(val ref: Branch) : Screen
    data class BranchChangeUpstream(val ref: Branch) : Screen
    data class BranchCreate(val targetCommit: Commit?) : Screen
    data class TagCreate(val targetCommit: Commit) : Screen
    data class BranchReset(val targetCommit: Commit) : Screen
    data class AddEditRemote(val remote: Remote?) : Screen
    data class Error(val error: CompletedTask.Failure) : Screen
    data object SubmoduleAdd : Screen
    data object HttpCredentials : Screen
    data class SshCredentials(val credentialsRequest: CredentialsRequest.SshCredentialsRequest) : Screen
    data class GpgCredentials(val credentialsRequest: CredentialsRequest.GpgCredentialsRequest) : Screen
    data object LfsCredentials : Screen
    data object QuickActions : Screen
    data object SignOffData : Screen
    data object Author : Screen
    data object StashWithMessage : Screen
    data class CommitAuthor(val authorInfo: AuthorInfo) : Screen
    data class DeleteBranchConfirmation(val branch: Branch) : Screen
}


class App @Inject constructor(
    private val appSettings: GlobalSettingsService,
    private val appViewModel: AppViewModel,
    private val tempFilesManager: TempFilesManager,
    private val logsRepository: LogsRepository,
    private val gpgSigner: AppGpgSigner,
    private val sshSigner: SshSigner,
    private val lfsFactory: AppLfsFactory,
    private val dataStoreFilesProvider: DataStoreFilesProvider,
    private val uiStateRepository: UiStateRepository,
    private val getWindowPlacementUseCase: GetWindowPlacementUseCase,
    private val observeAndApplyProxySettingsUseCase: ObserveAndApplyProxySettingsUseCase,
    private val migrationsManager: MigrationsManager,
) {
    private val json = Json { ignoreUnknownKeys = true }

    @OptIn(ExperimentalFoundationApi::class)
    suspend fun start(args: Array<String>) {
        logsRepository.initLogging()

        migrationsManager.applyMigrations()

        observeAndApplyProxySettingsUseCase()
        dataStoreFilesProvider.initDataStoreDirPath()

        Signers.set(GpgConfig.GpgFormat.OPENPGP, gpgSigner)
        Signers.set(GpgConfig.GpgFormat.SSH, sshSigner)


        val dirToOpen = getDirToOpen(args)

        appViewModel.loadPersistedTabs()
        LfsFactory.setInstance(lfsFactory)

        if (dirToOpen != null)
            addDirTab(dirToOpen)

        if (uiStateRepository.whatsNewSeenVersionCode.first() != AppConstants.APP_VERSION_CODE && !BenchScenario.enabled) {
            WhatsNew.show()
            uiStateRepository.whatsNewSeenVersionCode(AppConstants.APP_VERSION_CODE)
        }

        if (BenchScenario.enabled) CoroutineScope(Dispatchers.Default).launch { BenchScenario.run(appViewModel) }

        val systemDefaultLocale = Locale.getDefault()

        val appLanguageInitial = appSettings.appLanguage.first()
        val themeInitial = appSettings.theme.first()
        val customThemeInitial = appSettings.customTheme.firstOrNull()
        val scaleInitial = appSettings.scaleUi.firstOrNull()
        val linesHeightTypeInitial = appSettings.linesHeightType.first()
        val avatarProviderTypeInitial = appSettings.avatarProvider.first()
        val dateFormatUseDefaultInitial = appSettings.dateFormatUseDefault.first()
        val dateFormatCustomFormatInitial = appSettings.dateFormatCustomFormat.first()
        val dateFormatIs24hInitial = appSettings.dateFormatIs24h.first()
        val dateFormatUseRelativeInitial = appSettings.dateFormatUseRelative.first()
        val windowPlacement = getWindowPlacementUseCase().toComposeWindowPlacement

        application {
            val theme by appSettings.theme.collectAsState(themeInitial)
            val customThemeRaw by appSettings.customTheme.collectAsState(customThemeInitial)
            val customTheme = remember(customThemeRaw) {
                val customThemeRaw = customThemeRaw
                if (customThemeRaw != null) {
                    // TODO move to use case, this is only a temporary solution
                    // TODO 2: Perhaps serialize in a UI module class as it's related to UI logic and not domain
                    try {
                        json.decodeFromString<ColorsScheme>(customThemeRaw)
                    } catch (e: Exception) {
                        e.printStackTrace()
                        null
                    }
                } else {
                    null
                }
            }

            val appLanguage = appSettings.appLanguage.collectAsState(appLanguageInitial).value
            updateAppLanguageChanges(appLanguage, systemDefaultLocale)

            val scale = appSettings.scaleUi.collectAsState(scaleInitial).value
            val linesHeightType by appSettings.linesHeightType.collectAsState(linesHeightTypeInitial)
            val avatarProviderType by appSettings.avatarProvider.collectAsState(avatarProviderTypeInitial)
            val dateFormatUseDefault by appSettings.dateFormatUseDefault.collectAsState(dateFormatUseDefaultInitial)
            val dateFormatCustomFormat by appSettings.dateFormatCustomFormat.collectAsState(
                dateFormatCustomFormatInitial
            )
            val dateFormatIs24h by appSettings.dateFormatIs24h.collectAsState(dateFormatIs24hInitial)
            val dateFormatUseRelative by appSettings.dateFormatUseRelative.collectAsState(dateFormatUseRelativeInitial)

            val dateFormat by derivedStateOf {
                DateTimeFormat(
                    useSystemDefault = dateFormatUseDefault,
                    customFormat = dateFormatCustomFormat,
                    is24hours = dateFormatIs24h,
                    useRelativeDate = dateFormatUseRelative,
                )
            }

            val windowState = rememberWindowState(
                placement = windowPlacement,
                size = DpSize(1280.dp, 720.dp)
            )

            // Save window state for next time the Window is started
            LaunchedEffect(windowState.placement) {
                uiStateRepository.windowPlacement(windowState.placement.toAppWindowPlacement)
            }

            val currentTab = appViewModel.currentTab.collectAsState().value
            val tabName = currentTab?.name?.collectAsState()?.value
            val currentTabName = (tabName ?: NEW_TAB_DEFAULT_NAME).take(MAX_CHARS_CURRENT_TAB_NAME)

            LaunchedEffect(currentTab, tabName) {
                appViewModel.updatePersistedTabs()
            }

            Window(
                title = "${System.getenv("title") ?: AppConstants.APP_NAME} - $currentTabName",
                onCloseRequest = {
                    tempFilesManager.clearAll()
                    this@application.exitApplication()
                },
                state = windowState,
                icon = painterResource(Res.drawable.logo),
            ) {
                val windowInfo = LocalWindowInfo.current
                if (BenchScenario.enabled) BenchScenario.uiScope = rememberCoroutineScope()

                LaunchedEffect(currentTab) {
                    snapshotFlow { windowInfo.isWindowFocused }.collect { isFocused ->
                        if (isFocused && !BenchScenario.enabled) currentTab?.data?.autoFetchAll()
                    }
                }

                val compositionValues: MutableList<ProvidedValue<*>> =
                    mutableListOf(LocalTextContextMenu provides AppPopupMenu())

                if (scale != null) {
                    compositionValues.add(LocalDensity provides Density(scale, 1f))
                }

                val avatarProvider = when (avatarProviderType) {
                    AvatarProviderType.Gravatar -> GravatarAvatarProvider()
                    AvatarProviderType.None -> NoneAvatarProvider()
                }

                compositionValues.add(LocalAvatarProvider provides avatarProvider)
                compositionValues.add(LocalDateTimeFormat provides dateFormat)

                CompositionLocalProvider(
                    values = compositionValues.toTypedArray()
                ) {
                    AppTheme(
                        selectedTheme = theme,
                        customTheme = customTheme,
                        linesHeightType = linesHeightType,
                    ) {
                        Box {
                            AppTabs()
                        }

                        val isWhatsNewVisible by WhatsNew.isVisible.collectAsState()

                        if (isWhatsNewVisible) {
                            Dialog(
                                onDismissRequest = { WhatsNew.hide() },
                                properties = DialogProperties(
                                    scrimColor = MaterialTheme.colors.dialogOverlay,
                                    dismissOnClickOutside = false,
                                    usePlatformDefaultWidth = false,
                                ),
                            ) {
                                WhatsNewDialog(onDismiss = { WhatsNew.hide() })
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun updateAppLanguageChanges(appLanguage: AppLanguage, systemDefault: Locale) {
        LaunchedEffect(appLanguage) {
            if (appLanguage == AppLanguage.SYSTEM_DEFAULT) {
                Locale.setDefault(systemDefault)
            } else {
                val locale = appLanguage.toLocaleValue()
                if (locale != null) {
                    Locale.setDefault(Locale.forLanguageTag(locale))
                }
            }
        }
    }

    private fun initProxySettings() {
        // TODO Reenable this in domain layer

    }

    private suspend fun addDirTab(dirToOpen: File) {
        val absolutePath = dirToOpen.normalize().absolutePath
            .removeSuffix(systemSeparator)
            .removeSuffix("$systemSeparator.git")

        appViewModel.addNewTabFromPath(absolutePath, true)
    }


    @Composable
    fun AppTabs() {
        val tabs by appViewModel.tabs.collectAsState()
        val currentTab = appViewModel.currentTab.collectAsState().value

        if (currentTab != null) {
            Column(
                modifier = Modifier
                    .onPreviewKeyEvent {
                        when {
                            it.matchesBinding(KeybindingOption.OPEN_NEW_TAB) -> {
                                appViewModel.addNewEmptyTab()
                                true
                            }

                            it.matchesBinding(KeybindingOption.CLOSE_CURRENT_TAB) -> {
                                appViewModel.closeTab(currentTab)
                                true
                            }

                            it.matchesBinding(KeybindingOption.CHANGE_CURRENT_TAB_LEFT) -> {
                                val tabToSelect = tabs.getOrNull(tabs.indexOf(currentTab) - 1)
                                if (tabToSelect != null) {
                                    appViewModel.selectTab(tabToSelect)
                                }
                                true
                            }

                            it.matchesBinding(KeybindingOption.CHANGE_CURRENT_TAB_RIGHT) -> {
                                val tabToSelect = tabs.getOrNull(tabs.indexOf(currentTab) + 1)
                                if (tabToSelect != null) {
                                    appViewModel.selectTab(tabToSelect)
                                }
                                true
                            }

                            it.matchesBinding(KeybindingOption.CHANGE_GROUP_LEFT) -> {
                                appViewModel.switchToAdjacentGroup(-1)
                                true
                            }

                            it.matchesBinding(KeybindingOption.CHANGE_GROUP_RIGHT) -> {
                                appViewModel.switchToAdjacentGroup(1)
                                true
                            }

                            else -> false
                        }
                    }
            ) {
                Tabs(
                    tabsInformationList = tabs,
                    currentTab = currentTab,
                    onAddedTab = {
                        appViewModel.addNewEmptyTab()
                    },
                    onCloseTab = { tab ->
                        appViewModel.closeTab(tab)
                    }
                )

                CompositionLocalProvider(LocalTab provides currentTab.data) {
                    TabContent(currentTab.data)
                }
            }
        }
    }

    @Composable
    fun Tabs(
        tabsInformationList: List<TabInformation<RepositoryTabViewModel>>,
        currentTab: TabInformation<RepositoryTabViewModel>?,
        onAddedTab: () -> Unit,
        onCloseTab: (TabInformation<RepositoryTabViewModel>) -> Unit,
    ) {
        val groups by appViewModel.groups.collectAsState()
        val activeGroup by appViewModel.activeGroup.collectAsState()
        var tabToRename by remember { mutableStateOf<RepositoryTabViewModel?>(null) }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colors.background),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TabGroupSelector(
                groups = groups.keys.toList(),
                activeGroup = activeGroup,
                onSwitchGroup = { appViewModel.switchGroup(it) },
                onCreateGroup = { appViewModel.createGroup(it) },
                onRenameGroup = { old, new -> appViewModel.renameGroup(old, new) },
                onDeleteGroup = { appViewModel.deleteGroup(it) },
            )

            TabsRow(
                tabs = tabsInformationList,
                defaultTabName = NEW_TAB_DEFAULT_NAME,
                currentTab = currentTab,
                onTabSelected = { selectedTab ->
                    appViewModel.selectTab(selectedTab)
                },
                onTabClosed = onCloseTab,
                onAddNewTab = onAddedTab,
                onMoveTab = { fromIndex, toIndex ->
                    appViewModel.onMoveTab(fromIndex, toIndex)
                },
                tabContextMenu = { tab ->
                    tabContextMenu(onEditName = { tabToRename = tab })
                },
            )
        }

        tabToRename?.let { tab ->
            val repositoryPath by tab.customNamePath.collectAsState()
            val customNames by tab.repositoryCustomNames.collectAsState()
            val path = repositoryPath

            if (path != null) {
                RepositoryCustomNameDialog(
                    repositoryPath = path,
                    customNames = customNames,
                    onSave = { tab.setRepositoryCustomName(path, it) },
                    onDismiss = { tabToRename = null },
                )
            }
        }
    }

    private fun getDirToOpen(args: Array<String>): File? {
        if (args.isNotEmpty()) {
            val repoToOpen = args.first()
            val path = Paths.get(repoToOpen)

            val repoDir = if (!path.isAbsolute)
                File(System.getProperty("user.dir"), repoToOpen)
            else
                path.toFile()

            return if (repoDir.isDirectory)
                repoDir
            else
                null
        }

        return null
    }
}

@Composable
private fun TabContent(viewModel: RepositoryTabViewModel) {
    // Hidden tabs must not keep their UI tree alive through the scroll states they keep
    DisposableEffect(viewModel) { onDispose { viewModel.onUiDetached() } }

    // No background: AppTab fills the whole tab with its own
    Box(modifier = Modifier.fillMaxSize()) {
        AppTab(viewModel)
    }
}

@Composable
fun LoadingRepository(repoPath: String) {
    Box(
        modifier = Modifier
            .fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Opening repository", fontSize = 36.sp, color = MaterialTheme.colors.onBackground)
            Text(repoPath, fontSize = 24.sp, color = MaterialTheme.colors.onBackgroundSecondary)
        }
    }
}
