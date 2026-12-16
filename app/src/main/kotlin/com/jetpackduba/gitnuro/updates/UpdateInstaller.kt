package com.jetpackduba.gitnuro.updates

import com.jetpackduba.gitnuro.common.AppConstants
import com.jetpackduba.gitnuro.Installer
import com.jetpackduba.gitnuro.common.printError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.deleteIfExists
import kotlin.system.exitProcess

private const val TAG = "UpdateInstaller"

object UpdateInstaller {
    enum class State { IDLE, INSTALLING, DONE, FAILED }

    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state

    // SupervisorJob: a failed download must not cancel the scope, the next click retries it
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private class Download(val version: String, val jar: Deferred<Path>)

    private var download: Download? = null
    private var installedFrom: Pair<Path, Process>? = null

    /**
     * Downloads the jar of [version] once, into a private directory of the system temp folder (the OS cleans it, like
     * /tmp on Linux). Only one jar is kept: a newer version deletes the previous one.
     */
    @Synchronized
    fun prefetch(version: String): Deferred<Path> {
        download?.takeIf { it.version == version }?.let { return it.jar }

        download?.let { old -> scope.launch { old.jar.runCatching { await().deleteIfExists() } } }

        val jar = scope.async { fetch() }
        download = Download(version, jar)
        jar.invokeOnCompletion { error ->
            if (error != null) {
                printError(TAG, "Update download failed: ${error.message}", error as? Exception)
                synchronized(this) { if (download?.jar === jar) download = null } // so the next click retries
            }
        }

        return jar
    }

    private fun fetch(): Path {
        // createTempDirectory: unpredictable name and owner-only permissions, so nobody else can plant the jar we run
        val jar = Files.createTempDirectory("GitIA-update").resolve("GitIA-universal.jar")
        val request = HttpRequest.newBuilder(URI(AppConstants.UPDATE_JAR_URL)).build()
        val response = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.ALWAYS)
            .build()
            .send(request, HttpResponse.BodyHandlers.ofFile(jar))
        check(response.statusCode() == 200) { "Download failed, HTTP ${response.statusCode()}" }

        return jar
    }

    /** Installs the jar of [version]: the one already downloaded, or waits for the download in progress. */
    fun install(version: String) {
        if (!_state.compareAndSet(State.IDLE, State.INSTALLING) && !_state.compareAndSet(State.FAILED, State.INSTALLING)) return

        scope.launch {
            try {
                val jar = prefetch(version).await()

                val process = Installer.spawnInstallFrom(jar)
                installedFrom = jar to process
                if (process.waitFor(10, TimeUnit.SECONDS)) check(process.exitValue() == 0) { "Installer failed" }

                _state.value = State.DONE
            } catch (e: Exception) {
                printError(TAG, "Update failed: ${e.message}", e)
                _state.value = State.FAILED
            }
        }
    }

    /** Opens the installed (new) app and closes this one. */
    fun restart() {
        installedFrom?.let { (jar, installer) -> Installer.restartInstalled(jar, installer) }
        exitProcess(0)
    }
}
