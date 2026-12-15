package com.jetpackduba.gitnuro.ui.log

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MaxWithoutOutliersTest {
    @Test
    fun `leaves out only the values far from the rest`() {
        // A tail only a bit wider than the rest fits; a lone extreme doesn't
        val widths = List(15) { 100f } + List(4) { 130f } + 600f
        assertEquals(130f, widths.maxWithoutOutliers(40f))

        // Most values equal (IQR 0): the slack still lets close ones in
        assertEquals(2f, (List(30) { 1f } + 2f + 9f).maxWithoutOutliers(1f))

        // Few values: nothing is an outlier
        assertEquals(900f, listOf(100f, 120f, 900f).maxWithoutOutliers(40f))
        assertEquals(null, emptyList<Float>().maxWithoutOutliers(40f))
    }
}
