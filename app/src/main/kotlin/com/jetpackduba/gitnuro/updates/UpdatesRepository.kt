package com.jetpackduba.gitnuro.updates

import com.jetpackduba.gitnuro.common.AppConstants
import com.jetpackduba.gitnuro.common.printLog
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.request.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

private val updateJson = Json {
    this.ignoreUnknownKeys = true
}

@Serializable
private data class GitHubRelease(@SerialName("tag_name") val tagName: String)

/** "v2.10" > "2.9": compares dotted numbers, ignoring a leading "v" and any non-numeric suffix. */
internal fun isNewerVersion(candidate: String, current: String): Boolean {
    fun parts(v: String) = v.removePrefix("v").split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
    val a = parts(candidate)
    val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val diff = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
        if (diff != 0) return diff > 0
    }
    return false
}

private const val TAG = "UpdatesRepository"

@Singleton
class UpdatesRepository @Inject constructor(
    private val httpClient: HttpClient,
) {
    /** One check every 5 minutes for the whole app, however many tabs collect it (each tab used to run its own). */
    val hasUpdatesFlow: StateFlow<Update?> = flow {
        while (currentCoroutineContext().isActive) {
            printLog(TAG, "Checking for new updates in ${AppConstants.LATEST_RELEASE_API_URL}")

            val update = try {
                // Only published releases: drafts and prereleases are not returned by /releases/latest
                val latestReleaseJson = httpClient
                    .get(AppConstants.LATEST_RELEASE_API_URL)
                    .body<String>()

                val version = updateJson.decodeFromString<GitHubRelease>(latestReleaseJson).tagName.removePrefix("v")
                Update(version)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                printLog(TAG, "Could not check for updates: ${e.message}")
                null
            }

            if (update != null && isNewerVersion(update.appVersion, AppConstants.APP_VERSION)) {
                emit(update)
            }

            delay(5.minutes)
        }
    }.stateIn(CoroutineScope(SupervisorJob() + Dispatchers.IO), SharingStarted.Lazily, null)
}
