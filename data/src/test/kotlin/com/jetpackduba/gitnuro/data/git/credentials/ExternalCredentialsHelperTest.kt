package com.jetpackduba.gitnuro.data.git.credentials

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ExternalCredentialsHelperTest {
    private fun unix(path: String, isBinary: Boolean = false) =
        ExternalCredentialsHelper(path, false, isBinary).command("get", isWindows = false)

    private fun windows(path: String) = ExternalCredentialsHelper(path, false).command("get", isWindows = true)

    @Test
    fun `gh helper with shell marker runs through sh`() {
        assertEquals(
            listOf("sh", "-c", "/usr/bin/gh auth git-credential get"),
            unix("!/usr/bin/gh auth git-credential"),
        )
    }

    @Test
    fun `gh helper with shell marker on windows is split with quotes`() {
        assertEquals(
            listOf("C:/Program Files/GitHub CLI/gh.exe", "auth", "git-credential", "get"),
            windows("!'C:/Program Files/GitHub CLI/gh.exe' auth git-credential"),
        )
        assertEquals(
            listOf("C:\\Program Files\\gh.exe", "auth", "git-credential", "get"),
            windows("!\"C:\\Program Files\\gh.exe\" auth git-credential"),
        )
    }

    @Test
    fun `absolute path with arguments runs through shell`() {
        assertEquals(
            listOf("sh", "-c", "/usr/bin/gh auth git-credential get"),
            unix("/usr/bin/gh auth git-credential"),
        )
        assertEquals(listOf("C:/tools/helper.exe", "--x", "get"), windows("C:/tools/helper.exe --x"))
    }

    @Test
    fun `plain name is a git credential helper`() {
        assertEquals(listOf("sh", "-c", "git credential-osxkeychain get"), unix("osxkeychain"))
        assertEquals(listOf("git", "credential-libsecret", "get"), windows("libsecret"))
    }

    @Test
    fun `resolved binary is never interpreted`() {
        assertEquals(listOf("git-credential-manager", "get"), unix("git-credential-manager", isBinary = true))
        assertEquals(
            listOf("C:\\Program Files\\Git\\gcm.exe", "get"),
            ExternalCredentialsHelper("C:\\Program Files\\Git\\gcm.exe", false, true).command("get", isWindows = true),
        )
    }

    @Test
    fun `split handles empty quotes and extra whitespace`() {
        assertEquals(listOf("a", "", "b c"), splitArguments("  a  ''  \"b c\" "))
    }
}
