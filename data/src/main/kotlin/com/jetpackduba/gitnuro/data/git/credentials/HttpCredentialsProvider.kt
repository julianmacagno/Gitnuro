package com.jetpackduba.gitnuro.data.git.credentials

import com.jetpackduba.gitnuro.domain.credentials.CredentialsStateManager
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import kotlinx.coroutines.runBlocking
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.transport.CredentialItem
import org.eclipse.jgit.transport.CredentialItem.*
import org.eclipse.jgit.transport.CredentialsProvider
import org.eclipse.jgit.transport.URIish

@AssistedFactory
interface HttpCredentialsFactory {
    fun create(git: Git?): HttpCredentialsProvider
}

class HttpCredentialsProvider @AssistedInject constructor(
    private val credentialsStateManager: CredentialsStateManager,
    private val gitCredentials: GitCredentials,
    @Assisted git: Git?,
) : CredentialsProvider(), CredentialsCache {
    private val dir = git?.repository?.directory
    private var saved: Iterator<Credential>? = null
    private var offered: Credential? = null

    override fun isInteractive() = true

    override fun supports(vararg items: CredentialItem?): Boolean {
        val fields = items.map { credentialItem -> credentialItem?.promptText }
        val isEmpty = fields.isEmpty()

        val isUserPasswordAuth = fields.size == 2 &&
                fields.contains("Username") &&
                fields.contains("Password")

        val isAskingForSslDisable = items.any { it is YesNoType }

        return isEmpty || isUserPasswordAuth || isAskingForSslDisable
    }

    override fun get(uri: URIish, vararg items: CredentialItem): Boolean {
        val userItem = items.filterIsInstance<Username>().firstOrNull()
        val passwordItem = items.filterIsInstance<Password>().firstOrNull()

        if (userItem == null || passwordItem == null) {
            return false
        }

        val url = uri.setUser(null).setPass(null).toString()
        val saved = saved ?: gitCredentials.saved(url, dir = dir).iterator().also { saved = it }
        val credential = if (saved.hasNext()) saved.next() else askForCredentials(url)

        offered = credential
        userItem.value = credential.username
        passwordItem.value = credential.password.toCharArray()

        return true
    }

    override fun reset(uri: URIish) {
        offered?.let { gitCredentials.reject(it, dir) }
        offered = null
    }

    private fun askForCredentials(url: String): Credential = runBlocking {
        val credentials = credentialsStateManager.requestHttpCredentials()
        gitCredentials.new(url, credentials.user, credentials.password)
    }

    override suspend fun cacheCredentialsIfNeeded() {
        offered?.let { gitCredentials.approve(it, dir) }
    }
}
