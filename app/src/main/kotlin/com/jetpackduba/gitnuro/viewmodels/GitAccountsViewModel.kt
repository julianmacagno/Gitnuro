package com.jetpackduba.gitnuro.viewmodels

import com.jetpackduba.gitnuro.TabViewModel
import com.jetpackduba.gitnuro.accounts.*
import com.jetpackduba.gitnuro.system.OpenUrlInBrowserUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface AddAccountState {
    data object Idle : AddAccountState
    data object Working : AddAccountState
    data class WaitingForBrowser(val code: DeviceCode) : AddAccountState
    data class Error(val message: String) : AddAccountState
    data class Done(val persisted: Boolean) : AddAccountState
}

sealed interface ReposState {
    data object Idle : ReposState
    data object Loading : ReposState
    data class Loaded(val repos: List<RemoteRepo>) : ReposState
    data class Error(val message: String, val unauthorized: Boolean = false) : ReposState
}

class GitAccountsViewModel @Inject constructor(
    private val repository: GitAccountsRepository,
    private val openUrlInBrowserUseCase: OpenUrlInBrowserUseCase,
) : TabViewModel() {
    val accounts: StateFlow<List<GitAccount>> = repository.accounts
    val selected = MutableStateFlow<GitAccount?>(null)
    val repos = MutableStateFlow<ReposState>(ReposState.Idle)
    val addState = MutableStateFlow<AddAccountState>(AddAccountState.Idle)
    val detecting = MutableStateFlow(false)
    val detected = MutableStateFlow<Int?>(null)

    private var addJob: Job? = null
    private var reposJob: Job? = null

    init {
        viewModelScope.launch { repository.detectOnFirstRun() }
    }

    fun detect() = viewModelScope.launch {
        detecting.value = true
        detected.value = try {
            repository.detectFromCredentials()
        } finally {
            detecting.value = false
        }
    }

    fun select(account: GitAccount?) {
        selected.value = account
        reposJob?.cancel()

        if (account == null) {
            repos.value = ReposState.Idle
            return
        }

        repos.value = ReposState.Loading
        reposJob = viewModelScope.launch {
            repos.value = try {
                ReposState.Loaded(repository.repos(account).sortedBy { it.fullName.lowercase() })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ReposState.Error(e.message ?: e.toString(), unauthorized = e is UnauthorizedException)
            }
        }
    }

    fun addWithToken(provider: GitProvider, host: String, token: String) = runAdd {
        AddAccountState.Done(repository.addWithToken(provider, GitHostingApi.normalizeHost(provider, host), token.trim()))
    }

    fun addWithBrowser(provider: GitProvider, host: String) = runAdd {
        val safeHost = GitHostingApi.normalizeHost(provider, host)
        val code = withContext(Dispatchers.IO) { GitHostingApi.startDeviceFlow(provider, safeHost) }

        addState.value = AddAccountState.WaitingForBrowser(code)
        openUrlInBrowserUseCase(code.verificationUri)
        AddAccountState.Done(repository.finishDeviceLogin(provider, safeHost, code))
    }

    fun openVerificationPage(code: DeviceCode) = openUrlInBrowserUseCase(code.verificationUri)

    fun cancelAdd() {
        addJob?.cancel()
        addState.value = AddAccountState.Idle
    }

    fun onAccountAdded() {
        addState.value = AddAccountState.Idle
    }

    fun remove(account: GitAccount) = viewModelScope.launch {
        repository.remove(account)
    }

    private fun runAdd(block: suspend () -> AddAccountState) {
        addJob?.cancel()
        addState.value = AddAccountState.Working
        addJob = viewModelScope.launch {
            addState.value = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AddAccountState.Error(e.message ?: e.toString())
            }
        }
    }
}
