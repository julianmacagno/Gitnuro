package com.jetpackduba.gitnuro.accounts

import com.jetpackduba.gitnuro.common.AppConstants
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.io.IOException
import java.net.ConnectException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpTimeoutException
import java.time.Duration
import javax.net.ssl.SSLException

enum class GitProvider(val label: String, val defaultHost: String) {
    GITHUB("GitHub", "github.com"),
    GITLAB("GitLab", "gitlab.com"),
}

@Serializable
data class GitAccount(val provider: GitProvider, val host: String, val username: String) {
    val displayName get() = "${provider.label}: $username" + if (host != provider.defaultHost) " ($host)" else ""
}

data class RemoteRepo(val fullName: String, val description: String, val cloneUrl: String, val isPrivate: Boolean)

data class DeviceCode(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val intervalSeconds: Int,
    val expiresInSeconds: Int,
)

data class DevicePoll(val token: String?, val refreshToken: String?, val error: String?)

data class RefreshedToken(val token: String, val refreshToken: String?)

object GitHostingApi {
    private const val PAGE_SIZE = 100
    private const val MAX_PAGES = 30
    private const val GRANT_TYPE = "urn:ietf:params:oauth:grant-type:device_code"

    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build()

    fun normalizeHost(provider: GitProvider, host: String): String =
        host.trim().removePrefix("https://").removePrefix("http://").trimEnd('/').substringBefore('/')
            .ifEmpty { provider.defaultHost }

    fun oauthClientId(provider: GitProvider, host: String): String? = when (provider) {
        GitProvider.GITHUB -> AppConstants.GITHUB_OAUTH_CLIENT_ID
        GitProvider.GITLAB -> AppConstants.GITLAB_OAUTH_CLIENT_ID.takeIf { host == GitProvider.GITLAB.defaultHost }
    }?.takeIf { it.isNotBlank() }

    fun fetchUsername(provider: GitProvider, host: String, token: String): String {
        val user = getJson("${apiBase(provider, host)}/user", token).jsonObject
        val key = if (provider == GitProvider.GITHUB) "login" else "username"
        return user[key]?.jsonPrimitive?.contentOrNull ?: throw IOException("The $provider response has no username")
    }

    fun fetchRepos(provider: GitProvider, host: String, token: String): List<RemoteRepo> {
        val base = apiBase(provider, host)
        val repos = mutableListOf<RemoteRepo>()

        for (page in 1..MAX_PAGES) {
            val url = when (provider) {
                GitProvider.GITHUB -> "$base/user/repos?per_page=$PAGE_SIZE&sort=updated&page=$page"
                GitProvider.GITLAB ->
                    "$base/projects?membership=true&simple=true&order_by=last_activity_at&per_page=$PAGE_SIZE&page=$page"
            }
            val items = getJson(url, token).jsonArray

            items.map { it.jsonObject }.mapTo(repos) { o ->
                fun str(key: String) = o[key]?.jsonPrimitive?.contentOrNull.orEmpty()

                when (provider) {
                    GitProvider.GITHUB -> RemoteRepo(
                        str("full_name"), str("description"), str("clone_url"), o["private"]?.jsonPrimitive?.booleanOrNull == true,
                    )

                    GitProvider.GITLAB -> RemoteRepo(
                        str("path_with_namespace"), str("description"), str("http_url_to_repo"), str("visibility") != "public",
                    )
                }
            }

            if (items.size < PAGE_SIZE) break
        }

        return repos
    }

    fun startDeviceFlow(provider: GitProvider, host: String): DeviceCode {
        val clientId = oauthClientId(provider, host) ?: throw IOException("OAuth login is not configured for $provider")
        val (url, scope) = when (provider) {
            GitProvider.GITHUB -> "https://github.com/login/device/code" to "repo workflow"
            GitProvider.GITLAB -> "https://$host/oauth/authorize_device" to "read_api read_repository write_repository"
        }
        val json = postForm(url, "client_id" to clientId, "scope" to scope).jsonObject

        fun str(key: String) = json[key]?.jsonPrimitive?.contentOrNull
        return DeviceCode(
            deviceCode = str("device_code") ?: throw IOException(str("error_description") ?: "Device login failed"),
            userCode = str("user_code").orEmpty(),
            verificationUri = str("verification_uri").orEmpty(),
            intervalSeconds = json["interval"]?.jsonPrimitive?.intOrNull ?: 5,
            expiresInSeconds = json["expires_in"]?.jsonPrimitive?.intOrNull ?: 900,
        )
    }

    fun pollDeviceToken(provider: GitProvider, host: String, deviceCode: String): DevicePoll {
        val clientId = oauthClientId(provider, host) ?: throw IOException("OAuth login is not configured for $provider")
        val json = postForm(
            tokenUrl(provider, host),
            "client_id" to clientId,
            "device_code" to deviceCode,
            "grant_type" to GRANT_TYPE,
        ).jsonObject

        return DevicePoll(
            token = json["access_token"]?.jsonPrimitive?.contentOrNull,
            refreshToken = json["refresh_token"]?.jsonPrimitive?.contentOrNull,
            error = json["error"]?.jsonPrimitive?.contentOrNull,
        )
    }

    fun refreshToken(provider: GitProvider, host: String, refreshToken: String): RefreshedToken? {
        val clientId = oauthClientId(provider, host) ?: return null
        val json = postForm(
            tokenUrl(provider, host),
            "client_id" to clientId,
            "grant_type" to "refresh_token",
            "refresh_token" to refreshToken,
        ).jsonObject

        val token = json["access_token"]?.jsonPrimitive?.contentOrNull ?: return null
        return RefreshedToken(token, json["refresh_token"]?.jsonPrimitive?.contentOrNull)
    }

    private fun tokenUrl(provider: GitProvider, host: String) = when (provider) {
        GitProvider.GITHUB -> "https://github.com/login/oauth/access_token"
        GitProvider.GITLAB -> "https://$host/oauth/token"
    }

    private fun send(request: HttpRequest): HttpResponse<String> = try {
        http.send(request, HttpResponse.BodyHandlers.ofString())
    } catch (e: ConnectException) {
        throw IOException("Could not connect to ${request.uri().authority}. Check the server address and your network or VPN")
    } catch (e: HttpTimeoutException) {
        throw IOException("${request.uri().authority} took too long to answer")
    } catch (e: SSLException) {
        throw IOException("Could not verify the certificate of ${request.uri().authority}: ${e.message}")
    }

    private fun apiBase(provider: GitProvider, host: String) = when (provider) {
        GitProvider.GITHUB -> "https://api.github.com"
        GitProvider.GITLAB -> "https://$host/api/v4"
    }

    private fun getJson(url: String, token: String): JsonElement {
        val request = HttpRequest.newBuilder(URI(url))
            .timeout(Duration.ofSeconds(30))
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .build()

        return parse(send(request))
    }

    private fun postForm(url: String, vararg fields: Pair<String, String>): JsonElement {
        val body = fields.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, Charsets.UTF_8)}" }
        val request = HttpRequest.newBuilder(URI(url))
            .timeout(Duration.ofSeconds(30))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header("Accept", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build()

        return parse(send(request), allowErrorBody = true)
    }

    private fun parse(response: HttpResponse<String>, allowErrorBody: Boolean = false): JsonElement {
        val status = response.statusCode()
        if (status in 200..299 || allowErrorBody && response.body().trimStart().startsWith("{")) {
            return Json.parseToJsonElement(response.body())
        }

        val message = when (status) {
            401 -> throw UnauthorizedException()
            403 -> "Access denied (missing token permissions or rate limited)"
            else -> "HTTP $status"
        }
        throw IOException(message)
    }
}

class UnauthorizedException : IOException("Invalid or expired token")
