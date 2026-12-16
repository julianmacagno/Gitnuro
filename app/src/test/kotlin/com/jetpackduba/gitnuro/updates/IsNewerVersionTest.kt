package com.jetpackduba.gitnuro.updates

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue

class IsNewerVersionTest {
    @Test
    fun comparesNumerically() {
        assertTrue(isNewerVersion("v2.10", "2.9"))
        assertTrue(isNewerVersion("2.4.1", "2.4"))
        assertFalse(isNewerVersion("v2.4", "2.4"))
        assertFalse(isNewerVersion("2.3", "2.4"))
    }
}
