package com.jetpackduba.gitnuro.accounts

import com.jetpackduba.gitnuro.data.DataStoreFilesProvider
import com.jetpackduba.gitnuro.data.git.credentials.GitCredentials
import com.jetpackduba.gitnuro.domain.repositories.RecentRepositoriesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.transport.URIish
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GitAccountsRepository @Inject constructor(
    filesProvider: DataStoreFilesProvider,
    private val gitCredentials: GitCredentials,
    private val recentRepositoriesRepository: RecentRepositoriesRepository,
) {
    private val file = File(filesProvider.getGitAccountsPath())
    private var isFirstRun = !file.exists()
    private val firstRunLock = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private val sessionTokens = mutableMapOf<GitAccount, String>()
    private val sessionRefreshTokens = mutableMapOf<GitAccount, String>()

    private val _accounts = MutableStateFlow(load())
    val accounts: StateFlow<List<GitAccount>> = _accounts

    suspend fun addWithToken(
        provider: GitProvider,
        host: String,
        token: String,
        refreshToken: String? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        val account = GitAccount(provider, host, GitHostingApi.fetchUsername(provider, host, token))

        sessionTokens[account] = token
        val persisted = gitCredentials.approve(gitCredentials.new(tokenUrl(account), tokenUser(account), token))
        if (refreshToken != null) saveRefreshToken(account, refreshToken)

        _accounts.value = _accounts.value.filter { it.provider != provider || it.host != host || it.username != account.username } + account
        save()
        persisted
    }

    suspend fun detectOnFirstRun() = firstRunLock.withLock {
        if (!isFirstRun) return@withLock
        isFirstRun = false
        detectFromCredentials()
        save()
    }

    suspend fun detectFromCredentials(): Int = withContext(Dispatchers.IO) {
        val known = _accounts.value.map { it.host }.toSet()
        val found = candidateHosts().filter { it !in known }.mapNotNull { detect(it) }

        if (found.isNotEmpty()) {
            _accounts.value += found
            save()
        }

        found.size
    }

    private fun detect(host: String): GitAccount? {
        val credential = gitCredentials.saved("https://$host", interactive = false).firstOrNull() ?: return null
        val provider = if (host == GitProvider.GITHUB.defaultHost) GitProvider.GITHUB else GitProvider.GITLAB
        val username = try {
            GitHostingApi.fetchUsername(provider, host, credential.password)
        } catch (e: Exception) {
            return null
        }

        return GitAccount(provider, host, username).also { sessionTokens[it] = credential.password }
    }

    private suspend fun candidateHosts(): Set<String> {
        val remoteHosts = recentRepositoriesRepository.recentRepositoriesPaths.first().flatMap { path ->
            runCatching {
                Git.open(File(path)).use { git ->
                    val config = git.repository.config
                    config.getSubsections("remote").mapNotNull { URIish(config.getString("remote", it, "url")).host }
                }
            }.getOrDefault(emptyList())
        }

        return linkedSetOf(GitProvider.GITHUB.defaultHost, GitProvider.GITLAB.defaultHost) + remoteHosts
    }

    suspend fun finishDeviceLogin(provider: GitProvider, host: String, code: DeviceCode): Boolean {
        var interval = code.intervalSeconds.coerceAtLeast(1)
        val deadline = System.currentTimeMillis() + code.expiresInSeconds * 1000L

        while (System.currentTimeMillis() < deadline) {
            delay(interval * 1000L)
            val poll = withContext(Dispatchers.IO) { GitHostingApi.pollDeviceToken(provider, host, code.deviceCode) }

            when {
                poll.token != null -> return addWithToken(provider, host, poll.token, poll.refreshToken)
                poll.error == "slow_down" -> interval += 5
                poll.error != "authorization_pending" -> throw IOException(poll.error ?: "Login failed")
            }
        }

        throw IOException("The login code expired")
    }

    suspend fun repos(account: GitAccount): List<RemoteRepo> = withContext(Dispatchers.IO) {
        val token = tokenFor(account) ?: throw IOException("No saved token for ${account.username}, add the account again")
        try {
            GitHostingApi.fetchRepos(account.provider, account.host, token)
        } catch (e: UnauthorizedException) {
            val fresh = refresh(account) ?: throw e
            GitHostingApi.fetchRepos(account.provider, account.host, fresh)
        }
    }

    private fun refresh(account: GitAccount): String? {
        val refreshToken = refreshTokenFor(account) ?: return null
        val renewed = GitHostingApi.refreshToken(account.provider, account.host, refreshToken) ?: return null

        sessionTokens[account] = renewed.token
        gitCredentials.approve(gitCredentials.new(tokenUrl(account), tokenUser(account), renewed.token))
        renewed.refreshToken?.let { saveRefreshToken(account, it) }
        return renewed.token
    }

    private fun saveRefreshToken(account: GitAccount, refreshToken: String) {
        sessionRefreshTokens[account] = refreshToken
        gitCredentials.approve(gitCredentials.new(refreshUrl(account), account.username, refreshToken))
    }

    private fun refreshTokenFor(account: GitAccount): String? {
        sessionRefreshTokens[account]?.let { return it }

        return gitCredentials.saved(refreshUrl(account), account.username, interactive = false).firstOrNull()?.password
    }

    suspend fun remove(account: GitAccount) = withContext(Dispatchers.IO) {
        gitCredentials.saved(refreshUrl(account), account.username, interactive = false).forEach(gitCredentials::reject)
        sessionTokens.remove(account)
        sessionRefreshTokens.remove(account)
        _accounts.value -= account
        save()
    }

    private fun tokenFor(account: GitAccount): String? {
        sessionTokens[account]?.let { return it }

        return listOf(tokenUser(account), account.username, null).distinct().firstNotNullOfOrNull { user ->
            gitCredentials.saved(tokenUrl(account), user, interactive = false).firstOrNull()?.password
        }?.also { sessionTokens[account] = it }
    }

    private fun tokenUrl(account: GitAccount) = "https://${account.host}"

    private fun tokenUser(account: GitAccount) = if (account.provider == GitProvider.GITLAB) "oauth2" else account.username

    private fun refreshUrl(account: GitAccount) = "https://gitia-refresh.${account.host}"

    private fun load(): List<GitAccount> = runCatching { json.decodeFromString<List<GitAccount>>(file.readText()) }
        .getOrDefault(emptyList())

    private fun save() {
        file.parentFile?.mkdirs()
        file.writeText(json.encodeToString(_accounts.value))
    }
}
