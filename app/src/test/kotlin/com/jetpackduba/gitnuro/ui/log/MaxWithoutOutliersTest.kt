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

class FittingRefsCountTest {
    @Test
    fun `shows the labels that fit, with room for the counter of the rest`() {
        // Everything fits: no counter needed
        assertEquals(3, fittingRefsCount(listOf(100f, 100f, 100f), 300f, hiddenAfter = 0))
        // The third doesn't fit with the counter for it
        assertEquals(2, fittingRefsCount(listOf(100f, 100f, 100f), 290f, hiddenAfter = 0))
        // Hidden tags need the counter even after the last branch
        assertEquals(1, fittingRefsCount(listOf(100f, 100f), 200f, hiddenAfter = 1))
        // The first one is always shown
        assertEquals(1, fittingRefsCount(listOf(500f, 100f), 100f, hiddenAfter = 0))
        assertEquals(0, fittingRefsCount(emptyList(), 100f, hiddenAfter = 0))
    }
}
