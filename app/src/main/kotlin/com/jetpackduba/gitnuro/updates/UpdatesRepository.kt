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
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

private val updateJson = Json {
    this.ignoreUnknownKeys = true
}

private const val TAG = "UpdatesRepository"

@Singleton
class UpdatesRepository @Inject constructor(
    private val httpClient: HttpClient,
) {
    /** One check every 5 minutes for the whole app, however many tabs collect it (each tab used to run its own). */
    val hasUpdatesFlow: StateFlow<Update?> = flow {
        while (currentCoroutineContext().isActive) {
            printLog(TAG, "Checking for new updates in ${AppConstants.VERSION_CHECK_URL}")

            val update = try {
                val latestReleaseJson = httpClient
                    .get(AppConstants.VERSION_CHECK_URL)
                    .body<String>()

                updateJson.decodeFromString<Update?>(latestReleaseJson)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                printLog(TAG, "Could not check for updates: ${e.message}")
                null
            }

            if (update != null && update.appCode > AppConstants.APP_VERSION_CODE) {
                emit(update)
            }

            delay(5.minutes)
        }
    }.stateIn(CoroutineScope(SupervisorJob() + Dispatchers.IO), SharingStarted.Lazily, null)
}
