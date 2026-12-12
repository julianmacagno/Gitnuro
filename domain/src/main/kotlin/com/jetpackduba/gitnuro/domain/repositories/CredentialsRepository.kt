package com.jetpackduba.gitnuro.domain.repositories

import com.jetpackduba.gitnuro.domain.models.CredentialsType

interface CredentialsRepository {
    fun getCachedSshCredentials(url: String): CredentialsType.SshCredentials?

    suspend fun cacheSshCredentials(url: String, password: String)
}