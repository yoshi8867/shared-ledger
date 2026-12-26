package com.yoshi0311.sharedledger.data.export

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 표 한 장짜리 xlsx 를 직접 쓴다. 엑셀 라이브러리(POI 등)는 앱을 수 MB 키우므로 쓰지 않는다.
 * 칸 값이 [Number] 면 숫자(천 단위 쉼표), 그 밖은 글자로 들어간다. 첫 줄은 굵은 제목 줄이고 고정된다.
 */
object Xlsx {
    const val MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    fun write(out: OutputStream, sheetName: String, header: List<String>, rows: List<List<Any?>>, widths: List<Int>) {
        ZipOutputStream(out).use { zip ->
            fun put(name: String, body: String) {
                zip.putNextEntry(ZipEntry(name)); zip.write((XML + body).toByteArray(Charsets.UTF_8)); zip.closeEntry()
            }
            put("[Content_Types].xml", """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/></Types>""")
            put("_rels/.rels", """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            put("xl/workbook.xml", """<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="${esc(sheetName)}" sheetId="1" r:id="rId1"/></sheets></workbook>""")
            put("xl/_rels/workbook.xml.rels", """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>""")
            // 서식 0: 기본, 1: 굵게(제목 줄), 2: 천 단위 쉼표(numFmt 3 = #,##0)
            put("xl/styles.xml", """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><fonts count="2"><font><sz val="11"/><name val="맑은 고딕"/></font><font><b/><sz val="11"/><name val="맑은 고딕"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="3"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/><xf numFmtId="3" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>""")

            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            val w = zip.bufferedWriter(Charsets.UTF_8)
            w.write(XML)
            w.write("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews><cols>""")
            widths.forEachIndexed { i, width -> w.write("""<col min="${i + 1}" max="${i + 1}" width="$width" customWidth="1"/>""") }
            w.write("</cols><sheetData>")
            w.write("<row>"); header.forEach { w.write(text(it, 1)) }; w.write("</row>")
            for (row in rows) {
                w.write("<row>")
                for (v in row) w.write(if (v is Number) """<c s="2"><v>$v</v></c>""" else text(v?.toString().orEmpty(), 0))
                w.write("</row>")
            }
            w.write("</sheetData>")
            if (rows.isNotEmpty()) w.write("""<autoFilter ref="A1:${('A' + header.size - 1)}${rows.size + 1}"/>""")
            w.write("</worksheet>")
            w.flush()
            zip.closeEntry()
        }
    }

    private const val XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>"""

    private fun text(s: String, style: Int) = """<c t="inlineStr" s="$style"><is><t xml:space="preserve">${esc(s)}</t></is></c>"""

    /** XML 에 못 넣는 제어 문자는 빼고, 특수 문자는 바꾼다 */
    private fun esc(s: String) = buildString(s.length) {
        for (ch in s) when {
            ch == '&' -> append("&amp;")
            ch == '<' -> append("&lt;")
            ch == '>' -> append("&gt;")
            ch == '"' -> append("&quot;")
            ch == '\n' || ch == '\t' -> append(ch)
            ch < ' ' || ch == '\uFFFE' || ch == '\uFFFF' -> {}
            else -> append(ch)
        }
    }
}
