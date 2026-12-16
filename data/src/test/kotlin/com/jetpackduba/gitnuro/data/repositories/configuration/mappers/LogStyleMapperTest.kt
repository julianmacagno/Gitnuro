package com.jetpackduba.gitnuro.data.repositories.configuration.mappers

import com.jetpackduba.gitnuro.domain.models.LogStyle
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LogStyleMapperTest {
    private val mapper = LogStyleMapper()

    @Test
    fun `every style survives a round trip`() {
        LogStyle.entries.forEach { assertEquals(it, mapper.toDomain(mapper.toData(it))) }
    }

    @Test
    fun `unknown or missing names map to null so the default applies`() {
        assertNull(mapper.toDomain("RAINBOW"))
        assertNull(mapper.toDomain(null))
    }
}
