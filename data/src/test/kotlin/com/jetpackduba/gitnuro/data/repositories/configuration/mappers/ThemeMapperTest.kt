package com.jetpackduba.gitnuro.data.repositories.configuration.mappers

import com.jetpackduba.gitnuro.domain.models.ui.Theme
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ThemeMapperTest {
    private val mapper = ThemeMapper()

    @Test
    fun `every theme is stored and read back`() {
        for (theme in Theme.entries) {
            assertEquals(theme, mapper.toDomain(mapper.toData(theme)))
        }
        assertEquals("dark", mapper.toData(Theme.DARK))
    }

    @Test
    fun `unknown stored values fall back to the default`() {
        assertNull(mapper.toDomain("not_a_theme"))
        assertNull(mapper.toDomain(null))
    }
}
