package com.jetpackduba.gitnuro.theme

import com.jetpackduba.gitnuro.domain.models.ui.Theme
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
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

    @Test
    fun `every preset theme finds its own file`() {
        val presets = Theme.entries - setOf(Theme.SYSTEM_DEFAULT, Theme.LIGHT, Theme.DARK, Theme.CUSTOM)
        assertEquals(9, presets.size)
        // A missing or misnamed file silently falls back to dark, so dark here means it wasn't found
        for (theme in presets) {
            assertNotEquals(darkTheme, colorsSchemeOf(theme), "$theme fell back to dark")
        }
        assertEquals(9, presets.map { colorsSchemeOf(it) }.toSet().size)
    }

    @Test
    fun `every built-in theme has a graph palette and writes it out`() {
        for (theme in Theme.entries - Theme.CUSTOM) {
            val scheme = colorsSchemeOf(theme)
            assertTrue(scheme.graphColors.isNotEmpty(), "$theme has no graph colors")
            assertTrue("\"graphColors\": [" in scheme.toPrettyJson(), "$theme JSON lacks graphColors")
        }
    }

    @Test
    fun `custom themes written before graphColors still load`() {
        val withoutGraph = darkTheme.toPrettyJson().substringBefore(",\n    \"graphColors\"") + "\n}"
        assertTrue("graphColors" !in withoutGraph)
        assertEquals(defaultGraphColors, json.decodeFromString(ColorsScheme.serializer(), withoutGraph).graphColors)
    }
}
