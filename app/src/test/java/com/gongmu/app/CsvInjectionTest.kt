package com.gongmu.app

import com.gongmu.app.data.SeedData
import com.gongmu.app.util.buildOrdersCsv
import com.gongmu.app.util.buildSupportersCsv
import com.gongmu.app.util.csvEscape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** CSV exports are opened in Excel/Sheets by creators: formula cells must stay inert text. */
class CsvInjectionTest {

    private fun unquote(cell: String): String =
        if (cell.startsWith("\"") && cell.endsWith("\"")) cell.substring(1, cell.length - 1) else cell

    @Test
    fun formulaLikeCellsAreNeutralisedBeforeQuoting() {
        val payloads = listOf(
            "=1+1",
            "+cmd|' /C calc'!A0",
            "-2+3",
            "@SUM(A1)",
            "\t=1",
            "\r=1",
            "\n=1",
            "  =HYPERLINK(\"http://evil.example\")",
            "=a,b",
        )
        payloads.forEach { payload ->
            val escaped = csvEscape(payload)
            val inner = unquote(escaped)
            assertTrue("formula-looking cell must be prefixed with an apostrophe: $escaped", inner.startsWith("'"))
            assertFalse(
                "escaped cell must not begin with a formula trigger: $escaped",
                inner.trimStart().first() in "=+-@",
            )
        }
        assertEquals("'=1+1", csvEscape("=1+1"))
        assertEquals("\"'=a,b\"", csvEscape("=a,b"))
        assertEquals("\"'@SUM(1,2)\"", csvEscape("@SUM(1,2)"))
    }

    @Test
    fun ordinaryCsvEscapingIsUnchanged() {
        assertEquals("\"a,b\"\"c\"", csvEscape("a,b\"c"))
        assertEquals("普通文本", csvEscape("普通文本"))
        assertEquals("wu-yin-chang-an", csvEscape("wu-yin-chang-an"))
        assertEquals("GM-p_1-1", csvEscape("GM-p_1-1"))
        assertEquals("2026-01-01 10:00", csvEscape("2026-01-01 10:00"))
    }

    @Test
    fun supportersAndOrdersCsvStayInertForHostileBackerFields() {
        val project = SeedData.seed().projects.first()
        val hostile = project.backers.first().copy(
            userName = "=cmd|' /C calc'!A0",
            tierTitle = "@SUM(1,2)",
            anonymous = false,
        )
        val supportCsv = buildSupportersCsv(project.copy(backers = listOf(hostile)))
        assertTrue(supportCsv.contains("'=cmd|' /C calc'!A0"))
        assertTrue(supportCsv.contains("\"'@SUM(1,2)\""))
        assertFalse(supportCsv.contains(",=cmd"))

        val orderCsv = buildOrdersCsv(project.copy(backers = listOf(hostile)))
        assertTrue(orderCsv.contains("'=cmd|' /C calc'!A0"))
        assertFalse(orderCsv.contains(",=cmd"))
    }
}
