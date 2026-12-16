package com.jetpackduba.gitnuro.data.git.lfs

import com.jetpackduba.gitnuro.data.git.credentials.Credential
import com.jetpackduba.gitnuro.data.git.credentials.GitCredentials
import com.jetpackduba.gitnuro.domain.credentials.CredentialsStateManager
import com.jetpackduba.gitnuro.domain.errors.Either
import com.jetpackduba.gitnuro.domain.errors.LfsError
import com.jetpackduba.gitnuro.domain.interfaces.IProvideLfsCredentialsGitAction
import io.ktor.http.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

class ProvideLfsCredentialsGitAction @Inject constructor(
    private val gitCredentials: GitCredentials,
    private val credentialsStateManager: CredentialsStateManager,
) : IProvideLfsCredentialsGitAction {
    override suspend operator fun <T> invoke(
        url: String,
        callback: suspend (username: String?, password: String?) -> Either<T, LfsError>,
    ): Either<T, LfsError> = withContext(Dispatchers.IO) {
        val anonymous = callback(null, null)

        if (!anonymous.isUnauthorizedError()) {
            return@withContext anonymous
        }

        for (credential in gitCredentials.saved(url)) {
            val res = callback(credential.username, credential.password)

            if (!res.isUnauthorizedError()) {
                if (res is Either.Ok) gitCredentials.approve(credential)
                return@withContext res
            }

            gitCredentials.reject(credential)
        }

        var credential: Credential
        var res: Either<T, LfsError>

        do {
            val typed = credentialsStateManager.requestLfsCredentials()
            credential = gitCredentials.new(url, typed.user, typed.password)
            res = callback(credential.username, credential.password)
        } while (res.isUnauthorizedError())

        if (res is Either.Ok) gitCredentials.approve(credential)
        res
    }

    private fun <T> Either<T, LfsError>.isUnauthorizedError(): Boolean {
        return this is Either.Err &&
                this.error is LfsError.HttpError &&
                (this.error as LfsError.HttpError).code == HttpStatusCode.Unauthorized
    }
}
