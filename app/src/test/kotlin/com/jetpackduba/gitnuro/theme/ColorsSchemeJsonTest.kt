package com.jetpackduba.gitnuro.theme

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File

class ColorsSchemeJsonTest {
    // Same configuration App.kt uses to read the custom theme
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `built-in themes survive a round trip through the custom theme JSON`() {
        for (theme in listOf(darkTheme, lightTheme)) {
            val text = theme.toPrettyJson()
            assertEquals(theme, json.decodeFromString(ColorsScheme.serializer(), text))
            assert("\"primary\": \"" in text) { "Expected one field per line:\n$text" }
        }
    }

    @Test
    fun `every bundled preset decodes`() {
        val presets = File(javaClass.getResource("/themes")!!.toURI()).listFiles { f -> f.extension == "json" }!!
        assertEquals(9, presets.size)
        for (preset in presets) {
            json.decodeFromString(ColorsScheme.serializer(), preset.readText())
        }
    }
}
