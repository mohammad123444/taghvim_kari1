package ir.taghvimkari.app.data

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory

/** Reads the cells of the first sheet of an .xlsx (or a .csv) file as text, with no library. Rows are padded with "". */
object XlsxReader {
    fun readRows(bytes: ByteArray): List<List<String>> {
        val isZip = bytes.size > 3 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        return if (isZip) readXlsx(bytes) else readCsv(bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF"))
    }

    // ------------------------------------------------------------------ xlsx
    private fun readXlsx(bytes: ByteArray): List<List<String>> {
        var shared: ByteArray? = null
        val sheets = sortedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                when {
                    e.name == "xl/sharedStrings.xml" -> shared = zip.readBytes()
                    e.name.startsWith("xl/worksheets/sheet") && e.name.endsWith(".xml") -> sheets[e.name] = zip.readBytes()
                }
                e = zip.nextEntry
            }
        }
        val sheet = sheets["xl/worksheets/sheet1.xml"] ?: sheets.values.firstOrNull()
            ?: throw IllegalArgumentException("فایل اکسل معتبر نیست.")
        val strings = shared?.let { parseSharedStrings(it) } ?: emptyList()
        return parseSheet(sheet, strings)
    }

    private fun parser() = SAXParserFactory.newInstance().apply { isNamespaceAware = false }.newSAXParser()

    private fun local(q: String) = q.substringAfter(':')

    private fun parseSharedStrings(xml: ByteArray): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var inT = false
        var skip = 0 // phonetic runs (rPh) are not part of the text
        parser().parse(InputSource(ByteArrayInputStream(xml)), object : DefaultHandler() {
            override fun startElement(u: String?, l: String?, q: String, a: Attributes?) {
                when (local(q)) {
                    "si" -> cur.setLength(0)
                    "rPh" -> skip++
                    "t" -> inT = true
                }
            }
            override fun endElement(u: String?, l: String?, q: String) {
                when (local(q)) {
                    "si" -> out.add(cur.toString())
                    "rPh" -> skip--
                    "t" -> inT = false
                }
            }
            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inT && skip == 0) cur.append(ch, start, length)
            }
        })
        return out
    }

    private fun columnIndex(ref: String): Int {
        var n = 0
        for (c in ref) {
            if (c in 'A'..'Z') n = n * 26 + (c - 'A' + 1) else if (c in 'a'..'z') n = n * 26 + (c - 'a' + 1) else break
        }
        return n - 1
    }

    private fun numberText(raw: String): String {
        val d = raw.trim().toDoubleOrNull() ?: return raw.trim()
        return if (d == Math.rint(d) && Math.abs(d) < 1e15) d.toLong().toString() else raw.trim()
    }

    private fun parseSheet(xml: ByteArray, strings: List<String>): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        var type = ""
        var col = 0
        val text = StringBuilder()
        var inV = false
        var inT = false
        fun put(index: Int, value: String) {
            while (row.size <= index) row.add("")
            row[index] = value
        }
        parser().parse(InputSource(ByteArrayInputStream(xml)), object : DefaultHandler() {
            override fun startElement(u: String?, l: String?, q: String, a: Attributes?) {
                when (local(q)) {
                    "row" -> row = ArrayList()
                    "c" -> {
                        type = a?.getValue("t").orEmpty()
                        val ref = a?.getValue("r").orEmpty()
                        col = if (ref.isNotEmpty()) columnIndex(ref) else row.size
                        text.setLength(0)
                    }
                    "v" -> { inV = true; text.setLength(0) }
                    "t" -> { inT = true }
                }
            }
            override fun endElement(u: String?, l: String?, q: String) {
                when (local(q)) {
                    "v" -> inV = false
                    "t" -> inT = false
                    "c" -> {
                        val value = when (type) {
                            "s" -> text.toString().trim().toIntOrNull()?.let { strings.getOrNull(it) } ?: ""
                            "inlineStr", "str" -> text.toString()
                            "b" -> if (text.toString().trim() == "1") "TRUE" else "FALSE"
                            else -> numberText(text.toString())
                        }
                        put(col, value.trim())
                    }
                    "row" -> rows.add(row)
                }
            }
            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inV || inT) text.append(ch, start, length)
            }
        })
        return rows
    }

    // ------------------------------------------------------------------ csv
    private fun readCsv(content: String): List<List<String>> {
        val firstLine = content.lineSequence().firstOrNull().orEmpty()
        val delimiter = listOf(',', ';', '\t').maxByOrNull { d -> firstLine.count { it == d } }?.takeIf { d -> firstLine.contains(d) } ?: ','
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun endCell() { row.add(cell.toString().trim()); cell.setLength(0) }
        fun endRow() { endCell(); rows.add(row); row = ArrayList() }
        while (i < content.length) {
            val c = content[i]
            when {
                quoted && c == '"' && i + 1 < content.length && content[i + 1] == '"' -> { cell.append('"'); i++ }
                c == '"' -> quoted = !quoted
                !quoted && c == delimiter -> endCell()
                !quoted && c == '\n' -> endRow()
                !quoted && c == '\r' -> Unit
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }
}
