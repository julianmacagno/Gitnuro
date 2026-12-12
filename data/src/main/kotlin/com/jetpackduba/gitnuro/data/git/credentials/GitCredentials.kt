package com.jetpackduba.gitnuro.data.git.credentials

import com.jetpackduba.gitnuro.common.printError
import com.jetpackduba.gitnuro.data.DataStoreFilesProvider
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "GitCredentials"

private const val INTERACTIVE_TIMEOUT_MIN = 3L
private const val TIMEOUT_MIN = 1L

@Singleton
class GitCredentials internal constructor(
    fallbackFile: File,
    private val env: Map<String, String>,
) {
    @Inject
    constructor(filesProvider: DataStoreFilesProvider) : this(File(filesProvider.getGitCredentialsPath()), emptyMap())

    private val fallbackConfig = listOf(
        "-c", "credential.helper=",
        "-c", "credential.helper=store --file=${shellQuote(fallbackFile.path)}",
    )
    private val inMemory = ConcurrentHashMap<String, Credential>()
    private val gitAvailable by lazy { run(listOf("--version"), null, null, interactive = false) != null }

    fun saved(url: String, username: String? = null, dir: File? = null, interactive: Boolean = true) = sequence {
        val query = listOfNotNull("url=$url", username?.let { "username=$it" })

        if (!gitAvailable) {
            inMemory[url]?.takeIf { username == null || it.username == username }?.let { yield(it) }
            return@sequence
        }

        fill(Source.USER, url, query, dir, interactive)?.let { yield(it) }
        fill(Source.FALLBACK, url, query, dir, interactive = false)?.let { yield(it) }
    }

    fun new(url: String, username: String, password: String) =
        Credential(url, listOf("url=$url", "username=$username", "password=$password"), Source.NEW)

    fun approve(credential: Credential, dir: File? = null): Boolean = when (credential.source) {
        Source.USER, Source.FALLBACK -> git(credential.source, "approve", credential.fields, dir) != null
        Source.MEMORY -> false
        Source.NEW -> save(credential, dir)
    }

    fun reject(credential: Credential, dir: File? = null) {
        when (credential.source) {
            Source.USER, Source.FALLBACK -> git(credential.source, "reject", credential.fields, dir)
            Source.MEMORY -> inMemory.remove(credential.url)
            Source.NEW -> Unit
        }
    }

    private fun save(credential: Credential, dir: File?): Boolean {
        if (!gitAvailable) {
            inMemory[credential.url] = credential.copy(source = Source.MEMORY)
            return false
        }

        git(Source.USER, "approve", credential.fields, dir)
        val query = credential.fields.filterNot { it.startsWith("password=") }
        val kept = fill(Source.USER, credential.url, query, dir, interactive = false)?.password == credential.password

        return kept || git(Source.FALLBACK, "approve", credential.fields, dir) != null
    }

    private fun fill(source: Source, url: String, query: List<String>, dir: File?, interactive: Boolean): Credential? {
        val fields = git(source, "fill", query, dir, interactive) ?: return null
        return Credential(url, fields, source).takeIf { it.field("password") != null }
    }

    private fun git(source: Source, operation: String, fields: List<String>, dir: File?, interactive: Boolean = false) =
        run(
            args = (if (source == Source.FALLBACK) fallbackConfig else emptyList()) + listOf("credential", operation),
            stdin = fields.joinToString("\n", postfix = "\n\n"),
            dir = dir,
            interactive = interactive,
        )?.lines()?.filter { it.isNotBlank() }

    private fun run(args: List<String>, stdin: String?, dir: File?, interactive: Boolean): String? = try {
        val process = ProcessBuilder(listOf("git") + args)
            .directory(dir?.takeIf { it.isDirectory })
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .apply {
                environment().putAll(env)
                environment()["GIT_TERMINAL_PROMPT"] = "0"
                environment()["GIT_ASKPASS"] = ""
                if (!interactive) environment()["GCM_INTERACTIVE"] = "never"
            }
            .start()

        process.outputStream.use { if (stdin != null) it.write(stdin.toByteArray()) }

        val finished = process.waitFor(if (interactive) INTERACTIVE_TIMEOUT_MIN else TIMEOUT_MIN, TimeUnit.MINUTES)

        if (finished && process.exitValue() == 0) {
            process.inputStream.readBytes().decodeToString()
        } else {
            process.destroyForcibly()
            null
        }
    } catch (e: IOException) {
        printError(TAG, "Could not run git ${args.joinToString(" ")}: ${e.message}")
        null
    }
}

data class Credential internal constructor(
    internal val url: String,
    internal val fields: List<String>,
    internal val source: Source,
) {
    val username: String get() = field("username").orEmpty()
    val password: String get() = field("password").orEmpty()

    internal fun field(key: String) = fields.lastOrNull { it.startsWith("$key=") }?.substringAfter('=')

    override fun toString() = "Credential(url=$url, username=$username, source=$source)"
}

internal enum class Source { USER, FALLBACK, MEMORY, NEW }

private fun shellQuote(path: String) = "'" + path.replace('\\', '/').replace("'", "'\\''") + "'"
