package com.jetpackduba.gitnuro.domain.models

sealed interface CredentialsType {
    data class SshCredentials(
        val url: String,
        val password: String,
    ) : CredentialsType
}