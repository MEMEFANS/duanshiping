package com.gongmu.app

import com.gongmu.app.data.SeedData
import com.gongmu.app.util.buildSupportersCsv
import com.gongmu.app.util.buildOrdersCsv
import com.gongmu.app.util.csvEscape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureHelpersTest {
    @Test
    fun supportersCsvHasBomHeaderOneRowPerBackerAndEscapedFields() {
        val project = SeedData.seed(1_798_588_800_000L).projects.first { it.slug == "wu-yin-chang-an" }
        val csv = buildSupportersCsv(project)
        assertTrue(csv.startsWith("\uFEFF序号,支持者,支持档位,支持金额（元）,支持时间,公开状态\r\n"))
        val lines = csv.removePrefix("\uFEFF").split("\r\n")
        assertEquals(project.backers.size + 1, lines.size)
        assertTrue(lines.drop(1).any { it.contains("匿名支持者") || it.contains("公开") })

        val trickyBacker = project.backers.first().copy(
            userName = "阿满, \"测试\"",
            tierTitle = "档位,A",
            anonymous = false,
        )
        val escaped = buildSupportersCsv(project.copy(backers = listOf(trickyBacker)))
        assertTrue(escaped.contains("\"阿满, \"\"测试\"\"\""))
        assertTrue(escaped.contains("\"档位,A\""))
        assertEquals("\"a,b\"\"c\"", csvEscape("a,b\"c"))
        assertEquals("普通文本", csvEscape("普通文本"))

        val ordersCsv = buildOrdersCsv(project)
        assertTrue(ordersCsv.startsWith("\uFEFF订单编号,支持者,支持档位,支持金额（元）,支持时间,订单状态\r\n"))
        val orderLines = ordersCsv.removePrefix("\uFEFF").split("\r\n")
        assertEquals(project.backers.size + 1, orderLines.size)
        assertTrue(orderLines[1].startsWith("GM-${project.id}-1,"))
        assertTrue(orderLines[1].endsWith(",已支持"))
        assertTrue(ordersCsv.contains("匿名支持者"))
    }
}
