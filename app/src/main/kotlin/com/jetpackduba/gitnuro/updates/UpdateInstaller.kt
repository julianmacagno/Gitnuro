package com.jetpackduba.gitnuro.updates

import com.jetpackduba.gitnuro.AppConstants
import com.jetpackduba.gitnuro.Installer
import com.jetpackduba.gitnuro.common.printError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.util.concurrent.TimeUnit

private const val TAG = "UpdateInstaller"

/** One-click update: downloads the latest release jar and installs it over the current installation. */
object UpdateInstaller {
    enum class State { IDLE, INSTALLING, DONE, FAILED }

    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state

    private val scope = CoroutineScope(Dispatchers.IO)

    fun install() {
        if (!_state.compareAndSet(State.IDLE, State.INSTALLING) && !_state.compareAndSet(State.FAILED, State.INSTALLING)) return

        scope.launch {
            try {
                val jar = Files.createTempFile("GitIA-update", ".jar")
                val request = HttpRequest.newBuilder(URI(AppConstants.UPDATE_JAR_URL)).build()
                val response = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.ALWAYS)
                    .build()
                    .send(request, HttpResponse.BodyHandlers.ofFile(jar))
                check(response.statusCode() == 200) { "Download failed, HTTP ${response.statusCode()}" }

                val process = Installer.spawnInstallFrom(jar)
                // On Windows the installer keeps waiting for this app to close, so still running after 10 s is fine.
                if (process.waitFor(10, TimeUnit.SECONDS)) check(process.exitValue() == 0) { "Installer failed" }

                _state.value = State.DONE
            } catch (e: Exception) {
                printError(TAG, "Update failed: ${e.message}", e)
                _state.value = State.FAILED
            }
        }
    }
}
