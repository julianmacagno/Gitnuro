package com.jetpackduba.gitnuro.ui.diff

import com.jetpackduba.gitnuro.domain.models.Line
import com.jetpackduba.gitnuro.domain.models.LineType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DiffSearchTest {
    private fun line(text: String) = Line(text, 0, 0, LineType.CONTEXT)

    @Test
    fun `finds non overlapping occurrences ignoring case`() {
        assertEquals(listOf(0, 4), "FoooFOO".searchMatchStarts("foo"))
        assertEquals(listOf(0, 2), "aaaa".searchMatchStarts("aa"))
        assertEquals(emptyList<Int>(), "abc".searchMatchStarts(""))
        assertEquals(emptyList<Int>(), "abc".searchMatchStarts("x"))
    }

    @Test
    fun `match item indexes skip one header item per hunk`() {
        val first = line("val foo = 1")
        val second = line("bar")
        val third = line("foo(foo)")

        val matches = diffSearchMatches(
            hunkRows = listOf(
                listOf(listOf(first), listOf(second)),
                listOf(listOf(third)),
            ),
            query = "foo",
        )

        assertEquals(
            listOf(DiffSearchMatch(1, first, 4), DiffSearchMatch(4, third, 0), DiffSearchMatch(4, third, 4)),
            matches,
        )
    }
}
