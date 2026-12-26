package com.yoshi0311.sharedledger.data.export

import com.yoshi0311.sharedledger.data.db.entity.CategoryEntity
import com.yoshi0311.sharedledger.data.db.entity.TransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class LedgerExportTest {
    private val kst = TimeZone.getTimeZone("Asia/Seoul")
    private fun at(s: String) = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = kst }.parse(s)!!
    private val cats = listOf(CategoryEntity(id = 1, ledgerId = 1, name = "식비", color = "#000"), CategoryEntity(id = 2, ledgerId = 1, name = "월급", color = "#000", type = "income"))
    private val all = listOf(
        TransactionEntity(id = 1, ledgerId = 1, categoryId = 1, type = "expense", amount = 12000, date = at("2026-03-01 09:00"), time = "12:30", description = "김밥 & <천국>"),
        TransactionEntity(id = 2, ledgerId = 1, categoryId = 2, type = "income", amount = 3000000, date = at("2026-03-25 09:00"), time = "09:00", description = "월급"),
        TransactionEntity(id = 3, ledgerId = 1, categoryId = null, type = "expense", amount = 5000, date = at("2026-04-02 00:10"), time = "00:10", description = ""),
    )
    private fun ids(f: ExportFilter) = LedgerExport.rows(all, cats, f, kst).map { it[4] }

    @Test fun `기본은 전부`() = assertEquals(3, ids(ExportFilter()).size)

    @Test fun `종류와 기간과 구분으로 고른다`() {
        assertEquals(listOf<Any?>(12000L, 5000L), ids(ExportFilter(type = "expense")))
        assertEquals(listOf<Any?>(3000000L), ids(ExportFilter(type = "income")))
        assertEquals(listOf<Any?>(12000L, 3000000L), ids(ExportFilter(from = "2026-03-01", to = "2026-03-25")))
        assertEquals(listOf<Any?>(5000L), ids(ExportFilter(from = "2026-04-02")))
        assertEquals(listOf<Any?>(12000L), ids(ExportFilter(categories = setOf(1L))))
        assertEquals(listOf<Any?>(5000L), ids(ExportFilter(categories = setOf(NO_CATEGORY))))
    }

    @Test fun `줄에는 날짜 시간 종류 구분 금액 내용이 담긴다`() =
        assertEquals(listOf<Any?>("2026-03-01", "12:30", "지출", "식비", 12000L, "김밥 & <천국>"), LedgerExport.rows(all, cats, ExportFilter(), kst)[0])

    @Test fun `xlsx 의 모든 조각이 올바른 XML 이다`() {
        val out = ByteArrayOutputStream()
        Xlsx.write(out, "가계부", LedgerExport.HEADER, LedgerExport.rows(all, cats, ExportFilter(), kst), LedgerExport.WIDTHS)
        val names = mutableListOf<String>()
        var sheet = ""
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val bytes = zip.readBytes()
                DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(bytes))
                names += e.name
                if (e.name == "xl/worksheets/sheet1.xml") sheet = String(bytes, Charsets.UTF_8)
            }
        }
        assertEquals(6, names.size)
        assertTrue(sheet.contains("김밥 &amp; &lt;천국&gt;"))
        assertTrue(sheet.contains("<v>3000000</v>"))
        assertTrue(sheet.contains("A1:F4"))
    }
}
