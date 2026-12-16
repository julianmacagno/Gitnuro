package com.jetpackduba.gitnuro.data.git.credentials

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class GitCredentialsTest {
    @TempDir
    lateinit var tmp: File

    private val home by lazy { File(tmp, "home").apply { mkdirs() } }
    private val fallbackFile by lazy { File(tmp, "app dir/git-credentials").apply { parentFile.mkdirs() } }
    private val credentials by lazy {
        GitCredentials(
            fallbackFile,
            mapOf(
                "HOME" to home.path,
                "XDG_CONFIG_HOME" to File(home, ".config").path,
                "GIT_CONFIG_NOSYSTEM" to "1",
            ),
        )
    }

    private fun userHelper(helper: String) =
        File(home, ".gitconfig").appendText("[credential]\n\thelper = \"$helper\"\n")

    @Test
    fun `without user helpers a typed credential goes to our store, and a rejected one is forgotten`() {
        val url = "https://example.com/org/repo.git"

        assertTrue(credentials.approve(credentials.new(url, "me", "pass=with=equals")))
        assertTrue(fallbackFile.readText().contains("example.com"))

        val saved = credentials.saved(url).toList()
        assertEquals(listOf("me" to "pass=with=equals"), saved.map { it.username to it.password })
        assertEquals(Source.FALLBACK, saved.single().source)

        credentials.reject(saved.single())
        assertEquals(emptyList<Credential>(), credentials.saved(url).toList())
    }

    @Test
    fun `the user's helper is used first and keeps typed credentials, so our store stays empty`() {
        val userStore = File(tmp, "user store")
        userHelper("store --file='${userStore.path}'")

        assertTrue(credentials.approve(credentials.new("https://example.com", "me", "secret")))
        assertTrue(userStore.readText().contains("example.com"))
        assertFalse(fallbackFile.exists())

        assertEquals(Source.USER, credentials.saved("https://example.com/a/b").first().source)
    }

    @Test
    fun `a broken user helper (like libsecret not installed) falls back to our store`() {
        userHelper("this-helper-does-not-exist")

        assertTrue(credentials.approve(credentials.new("https://example.com", "me", "secret")))
        assertEquals("secret", credentials.saved("https://example.com").single().password)
    }

    @Test
    fun `shell helpers like gh are run by git, ours is asked after them`() {
        userHelper("")
        userHelper("!f() { echo username=gh; echo password=token; }; f")
        credentials.approve(credentials.new("https://example.com", "me", "secret"))

        assertEquals(listOf("token", "secret"), credentials.saved("https://example.com").map { it.password }.toList())
    }
}
