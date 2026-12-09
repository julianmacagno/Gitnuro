package com.jetpackduba.gitnuro.accounts

import com.jetpackduba.gitnuro.common.printError
import com.jetpackduba.gitnuro.data.DataStoreFilesProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "GitAccountsRepository"

@Singleton
class GitAccountsRepository @Inject constructor(
    filesProvider: DataStoreFilesProvider,
) {
    private val file = File(filesProvider.getGitAccountsPath())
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
        val persisted = hasCredentialHelper() &&
                runGit(listOf("credential", "approve"), credentialInput(account, token)) != null
        if (refreshToken != null) saveRefreshToken(account, refreshToken, persisted)

        _accounts.value = _accounts.value.filter { it.provider != provider || it.host != host || it.username != account.username } + account
        save()
        persisted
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
        val persisted = hasCredentialHelper() &&
                runGit(listOf("credential", "approve"), credentialInput(account, renewed.token)) != null
        renewed.refreshToken?.let { saveRefreshToken(account, it, persisted) }
        return renewed.token
    }

    private fun saveRefreshToken(account: GitAccount, refreshToken: String, persist: Boolean) {
        sessionRefreshTokens[account] = refreshToken
        if (persist) runGit(listOf("credential", "approve"), refreshInput(account, refreshToken))
    }

    private fun refreshTokenFor(account: GitAccount): String? {
        sessionRefreshTokens[account]?.let { return it }

        val output = runGit(listOf("credential", "fill"), refreshInput(account, null)) ?: return null
        return output.lineSequence().firstOrNull { it.startsWith("password=") }?.removePrefix("password=")
    }

    suspend fun remove(account: GitAccount) = withContext(Dispatchers.IO) {
        tokenFor(account)?.let { runGit(listOf("credential", "reject"), credentialInput(account, it)) }
        refreshTokenFor(account)?.let { runGit(listOf("credential", "reject"), refreshInput(account, it)) }
        sessionTokens.remove(account)
        sessionRefreshTokens.remove(account)
        _accounts.value -= account
        save()
    }

    private fun tokenFor(account: GitAccount): String? {
        sessionTokens[account]?.let { return it }

        val output = runGit(listOf("credential", "fill"), credentialInput(account, null)) ?: return null
        return output.lineSequence().firstOrNull { it.startsWith("password=") }?.removePrefix("password=")
            ?.also { sessionTokens[account] = it }
    }

    private fun credentialInput(account: GitAccount, token: String?) = buildString {
        append("protocol=https\nhost=${account.host}\n")
        append("username=${if (account.provider == GitProvider.GITLAB) "oauth2" else account.username}\n")
        if (token != null) append("password=$token\n")
        append("\n")
    }

    private fun refreshInput(account: GitAccount, refreshToken: String?) = buildString {
        append("protocol=https\nhost=gitia-refresh.${account.host}\nusername=${account.username}\n")
        if (refreshToken != null) append("password=$refreshToken\n")
        append("\n")
    }

    private fun hasCredentialHelper() =
        runGit(listOf("config", "--get-all", "credential.helper"), null)?.isNotBlank() == true

    private fun runGit(args: List<String>, stdin: String?): String? = try {
        val process = ProcessBuilder(listOf("git") + args)
            .apply {
                environment()["GIT_TERMINAL_PROMPT"] = "0"
                environment()["GCM_INTERACTIVE"] = "never"
            }
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()

        process.outputStream.use { if (stdin != null) it.write(stdin.toByteArray()) }
        val output = process.inputStream.readBytes().decodeToString()

        if (process.waitFor(15, TimeUnit.SECONDS) && process.exitValue() == 0) output else null.also { process.destroyForcibly() }
    } catch (e: IOException) {
        printError(TAG, "git is not available: ${e.message}", e)
        null
    }

    private fun load(): List<GitAccount> = runCatching { json.decodeFromString<List<GitAccount>>(file.readText()) }
        .getOrDefault(emptyList())

    private fun save() {
        file.parentFile?.mkdirs()
        file.writeText(json.encodeToString(_accounts.value))
    }
}
