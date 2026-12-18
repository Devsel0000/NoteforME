package com.noteforme

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.AlignmentSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/** 텍스트 파일 글자 판별: UTF-8로 읽고, 아니면 윈도우 한글(CP949). 메모장으로 만든 한글 txt가 깨지지 않게 */
internal fun decodeText(bytes: ByteArray): String =
    runCatching { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString() }
        .getOrElse { String(bytes, runCatching { charset("MS949") }.getOrElse { charset("EUC-KR") }) }
        .removePrefix("\uFEFF")

/**
 * PDF 외의 문서 형식 (DOCX, XLSX, PPTX, TXT)을 인쇄용 PDF로 변환하여
 * 기존의 고성능 PDF 뷰어/필기 엔진에서 바로 열 수 있도록 변환합니다.
 */
object DocumentConverter {

    fun convertToPdf(resolver: ContentResolver, uri: Uri, name: String, out: OutputStream): Boolean {
        val lower = name.lowercase()
        val mime = resolver.getType(uri)?.lowercase() ?: ""
        return resolver.openInputStream(uri)?.buffered()?.use { input ->
            // 구형 바이너리 .doc/.xls/.ppt(OLE2: D0 CF 11 E0)는 읽을 수 없음 → "빈 문서" 노트 대신 실패로 알림
            input.mark(4)
            val head = ByteArray(4).also { input.read(it) }
            input.reset()
            if (head.contentEquals(byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte()))) return@use false
            when {
                lower.endsWith(".docx") || lower.endsWith(".doc") || mime.contains("wordprocessingml") || mime.contains("msword") -> convertDocx(input, out)
                lower.endsWith(".xlsx") || lower.endsWith(".xls") || mime.contains("spreadsheetml") || mime.contains("excel") -> convertXlsx(input, out)
                lower.endsWith(".pptx") || lower.endsWith(".ppt") || mime.contains("presentationml") || mime.contains("powerpoint") -> convertPptx(input, out)
                lower.endsWith(".txt") || lower.endsWith(".md") || lower.endsWith(".csv") || mime.startsWith("text/") -> convertText(input, out)
                else -> false
            }
        } ?: false
    }

    /** DOCX -> PDF: word/document.xml 내 문단과 텍스트를 추출하여 A4 문서로 조판 */
    private fun convertDocx(input: InputStream, out: OutputStream): Boolean {
        val paragraphs = mutableListOf<String>()
        try {
            val zis = ZipInputStream(input)
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name.replace('\\', '/') == "word/document.xml") {
                    val factory = XmlPullParserFactory.newInstance()
                    val parser = factory.newPullParser()
                    parser.setInput(zis, "UTF-8")
                    var event = parser.eventType
                    var currentP = StringBuilder()
                    var inText = false
                    while (event != XmlPullParser.END_DOCUMENT) {
                        val tag = parser.name?.substringAfter(':')?.lowercase() ?: ""
                        when (event) {
                            XmlPullParser.START_TAG -> {
                                if (tag == "t") inText = true
                            }
                            XmlPullParser.TEXT -> {
                                if (inText) currentP.append(parser.text)
                            }
                            XmlPullParser.END_TAG -> {
                                if (tag == "t") inText = false
                                else if (tag == "p") {
                                    val text = currentP.toString().trim()
                                    if (text.isNotEmpty()) paragraphs.add(text)
                                    currentP = StringBuilder()
                                }
                            }
                        }
                        event = parser.next()
                    }
                    break
                }
                entry = zis.nextEntry
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        if (paragraphs.isEmpty()) paragraphs.add("(내용이 없거나 읽을 수 없는 문서입니다)")
        return renderTextParagraphsToPdf(paragraphs, out, isA4 = true)
    }

    /** XLSX -> PDF: sharedStrings와 sheet1.xml에서 셀 값을 읽어 표 형식으로 렌더링 */
    private fun convertXlsx(input: InputStream, out: OutputStream): Boolean {
        val strings = mutableListOf<String>()
        val rows = mutableListOf<MutableList<String>>()
        try {
            val bytes = input.readBytes()
            // 1. sharedStrings.xml 읽기
            var zis = ZipInputStream(bytes.inputStream())
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name.replace('\\', '/') == "xl/sharedStrings.xml") {
                    val parser = XmlPullParserFactory.newInstance().newPullParser()
                    parser.setInput(zis, "UTF-8")
                    var event = parser.eventType
                    var curStr = StringBuilder()
                    var inT = false
                    while (event != XmlPullParser.END_DOCUMENT) {
                        val tag = parser.name?.substringAfter(':')?.lowercase() ?: ""
                        if (event == XmlPullParser.START_TAG && tag == "t") inT = true
                        else if (event == XmlPullParser.TEXT && inT) curStr.append(parser.text)
                        else if (event == XmlPullParser.END_TAG && tag == "t") inT = false
                        else if (event == XmlPullParser.END_TAG && tag == "si") {
                            strings.add(curStr.toString())
                            curStr = StringBuilder()
                        }
                        event = parser.next()
                    }
                    break
                }
                entry = zis.nextEntry
            }

            // 2. sheet1.xml 읽기
            zis = ZipInputStream(bytes.inputStream())
            entry = zis.nextEntry
            while (entry != null) {
                val norm = entry.name.replace('\\', '/')
                if (norm.startsWith("xl/worksheets/sheet") && norm.endsWith(".xml")) {
                    val parser = XmlPullParserFactory.newInstance().newPullParser()
                    parser.setInput(zis, "UTF-8")
                    var event = parser.eventType
                    var curRow = mutableListOf<String>()
                    var isString = false
                    var inV = false
                    var curV = StringBuilder()
                    while (event != XmlPullParser.END_DOCUMENT) {
                        val tag = parser.name?.substringAfter(':')?.lowercase() ?: ""
                        when (event) {
                            XmlPullParser.START_TAG -> {
                                if (tag == "c") {
                                    isString = parser.getAttributeValue(null, "t") == "s"
                                } else if (tag == "v") {
                                    inV = true
                                    curV = StringBuilder()
                                }
                            }
                            XmlPullParser.TEXT -> {
                                if (inV) curV.append(parser.text)
                            }
                            XmlPullParser.END_TAG -> {
                                if (tag == "v") {
                                    inV = false
                                    val raw = curV.toString()
                                    val cellText = if (isString) {
                                        val idx = raw.toIntOrNull() ?: -1
                                        if (idx in strings.indices) strings[idx] else raw
                                    } else raw
                                    curRow.add(cellText)
                                } else if (tag == "row") {
                                    if (curRow.isNotEmpty()) rows.add(curRow)
                                    curRow = mutableListOf()
                                }
                            }
                        }
                        event = parser.next()
                    }
                    break
                }
                entry = zis.nextEntry
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // 스프레드시트 렌더링 (가로 A4: 842 x 595)
        val doc = PdfDocument()
        val pageW = 842
        val pageH = 595
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; color = Color.BLACK; AppFonts.applyToPaint(this, "sans") }
        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; color = Color.BLACK; AppFonts.applyToPaint(this, "sans", bold = true) }
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD0D5DD.toInt(); strokeWidth = 1f }
        val headerBg = Paint().apply { color = 0xFFF2F4F7.toInt() }

        val rowsPerPage = 22
        val maxCols = rows.maxOfOrNull { it.size }?.coerceIn(1, 10) ?: 5
        val colW = (pageW - 60f) / maxCols
        val rowH = 22f

        val totalPages = (rows.size + rowsPerPage - 1) / rowsPerPage
        val numPages = maxOf(1, totalPages)

        for (p in 0 until numPages) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, p + 1).create())
            val c = page.canvas
            c.drawColor(Color.WHITE)

            var y = 40f
            val startR = p * rowsPerPage
            val endR = minOf(rows.size, startR + rowsPerPage)

            // 표 헤더 배경
            c.drawRect(30f, y, pageW - 30f, y + rowH, headerBg)
            // 헤더 가로선
            c.drawLine(30f, y + rowH, pageW - 30f, y + rowH, gridPaint)

            for (rIdx in startR until endR) {
                val row = rows[rIdx]
                val currentY = y + (rIdx - startR) * rowH
                c.drawLine(30f, currentY + rowH, pageW - 30f, currentY + rowH, gridPaint)
                for (cIdx in 0 until maxCols) {
                    val cell = row.getOrNull(cIdx) ?: ""
                    val x = 30f + cIdx * colW
                    c.drawText(cell.take(18), x + 4f, currentY + 15f, if (rIdx == 0) headerPaint else paint)
                }
            }
            // 세로 그리드 선
            for (cIdx in 0..maxCols) {
                val x = 30f + cIdx * colW
                c.drawLine(x, y, x, y + (endR - startR) * rowH, gridPaint)
            }

            doc.finishPage(page)
        }
        doc.writeTo(out)
        doc.close()
        return true
    }

    private class PptRel(val target: String, val type: String)

    private data class PptTransform(
        val x: Float = 0f,
        val y: Float = 0f,
        val w: Float = 0f,
        val h: Float = 0f,
        val rotDeg: Float = 0f,
        val flipH: Boolean = false,
        val flipV: Boolean = false,
        val hasBounds: Boolean = false
    )

    private class PptGroupTransform(
        val offX: Long,
        val offY: Long,
        val extX: Long,
        val extY: Long,
        val chOffX: Long,
        val chOffY: Long,
        val chExtX: Long,
        val chExtY: Long,
        val rotDeg: Float = 0f
    ) {
        fun applyTo(child: PptTransform): PptTransform {
            val sx = if (chExtX > 0L && extX > 0L) extX.toFloat() / chExtX.toFloat() else 1f
            val sy = if (chExtY > 0L && extY > 0L) extY.toFloat() / chExtY.toFloat() else 1f
            return PptTransform(
                x = offX.toFloat() + (child.x - chOffX.toFloat()) * sx,
                y = offY.toFloat() + (child.y - chOffY.toFloat()) * sy,
                w = child.w * sx,
                h = child.h * sy,
                rotDeg = child.rotDeg + rotDeg,
                flipH = child.flipH,
                flipV = child.flipV,
                hasBounds = child.hasBounds
            )
        }
    }

    private class PptRun(
        val text: String,
        val fontSizePt: Float? = null,
        val bold: Boolean? = null,
        val italic: Boolean? = null,
        val underline: Boolean = false,
        val color: Int? = null,
        val fontKey: String? = null
    )

    private class PptPara(
        val runs: MutableList<PptRun> = mutableListOf(),
        var align: String? = null,
        var level: Int = 0,
        var bulletChar: String? = null,
        var autoNum: Boolean = false,
        var noBullet: Boolean = false,
        var defSizePt: Float? = null,
        var defBold: Boolean? = null,
        var defItalic: Boolean? = null,
        var defColor: Int? = null,
        var spaceBeforePt: Float = 0f,
        var spaceAfterPt: Float = 3f
    )

    private class PptTextBody(
        val paragraphs: MutableList<PptPara> = mutableListOf(),
        var anchor: String = "t",
        var lInsPt: Float = 7.2f,
        var tInsPt: Float = 3.6f,
        var rInsPt: Float = 7.2f,
        var bInsPt: Float = 3.6f,
        var fontScale: Float = 1f,
        var listDefSizes: MutableMap<Int, Float> = mutableMapOf(),
        var listDefColors: MutableMap<Int, Int> = mutableMapOf(),
        var listDefAligns: MutableMap<Int, String> = mutableMapOf(),
        var listDefBolds: MutableMap<Int, Boolean> = mutableMapOf()
    )

    private sealed class PptElement(val phType: String?, val phIdx: String?)
    private class PptShape(
        var xfrm: PptTransform,
        val geom: String,
        val isConnector: Boolean,
        val fillColor: Int?,
        val strokeColor: Int?,
        val strokeWidthPt: Float,
        val textBody: PptTextBody?,
        phType: String?,
        phIdx: String?
    ) : PptElement(phType, phIdx)

    private class PptPic(
        var xfrm: PptTransform,
        val imagePath: String,
        val srcRect: RectF?,
        phType: String?,
        phIdx: String?
    ) : PptElement(phType, phIdx)

    private class PptTableCell(
        val textBody: PptTextBody?,
        val fillColor: Int?,
        val borderColor: Int?,
        val gridSpan: Int,
        val rowSpan: Int,
        val hMerge: Boolean,
        val vMerge: Boolean
    )

    private class PptTableRow(
        val heightEmu: Long,
        val cells: List<PptTableCell>
    )

    private class PptTable(
        var xfrm: PptTransform,
        val colWidthsEmu: List<Long>,
        val rows: List<PptTableRow>
    ) : PptElement(null, null)

    private class PptContainer(
        val bgColor: Int?,
        val bgImagePath: String?,
        val showMasterSp: Boolean,
        val elements: List<PptElement>,
        val phByIdx: Map<String, PptShape>,
        val phByType: Map<String, PptShape>,
        val titleStyleSize: Float?,
        val titleStyleColor: Int?,
        val bodyStyleSize: Float?,
        val bodyStyleColor: Int?,
        val clrMap: Map<String, String>
    )

    private fun resolveZipPath(baseDir: String, target: String): String {
        val raw = if (target.startsWith("/")) target.removePrefix("/") else if (baseDir.isEmpty()) target else "$baseDir/$target"
        val parts = raw.replace('\\', '/').split('/')
        val stack = ArrayList<String>()
        for (p in parts) {
            when (p) {
                "", "." -> Unit
                ".." -> if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
                else -> stack.add(p)
            }
        }
        return stack.joinToString("/")
    }

    private fun parseRels(fileMap: Map<String, ByteArray>, xmlPath: String): Map<String, PptRel> {
        val dir = xmlPath.substringBeforeLast('/', "")
        val file = xmlPath.substringAfterLast('/')
        val relsPath = if (dir.isEmpty()) "_rels/$file.rels" else "$dir/_rels/$file.rels"
        val bytes = fileMap[relsPath] ?: return emptyMap()
        val map = mutableMapOf<String, PptRel>()
        runCatching {
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(bytes.inputStream(), "UTF-8")
            var ev = parser.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                val tag = parser.name?.substringAfter(':')?.lowercase() ?: ""
                if (ev == XmlPullParser.START_TAG && tag == "relationship") {
                    val id = parser.getAttributeValue(null, "Id")
                    val tgt = parser.getAttributeValue(null, "Target")
                    val type = parser.getAttributeValue(null, "Type") ?: ""
                    if (id != null && tgt != null) {
                        map[id] = PptRel(resolveZipPath(dir, tgt), type)
                    }
                }
                ev = parser.next()
            }
        }
        return map
    }

    private fun defaultThemeColors(): MutableMap<String, Int> = mutableMapOf(
        "dk1" to 0xFF1C1C1E.toInt(),
        "lt1" to 0xFFFFFFFF.toInt(),
        "dk2" to 0xFF44546A.toInt(),
        "lt2" to 0xFFE7E6E6.toInt(),
        "accent1" to 0xFF4472C4.toInt(),
        "accent2" to 0xFFED7D31.toInt(),
        "accent3" to 0xFFA5A5A5.toInt(),
        "accent4" to 0xFFFFC000.toInt(),
        "accent5" to 0xFF5B9BD5.toInt(),
        "accent6" to 0xFF70AD47.toInt(),
        "hlink" to 0xFF0563C1.toInt(),
        "folhlink" to 0xFF954F72.toInt()
    )

    private fun parseThemeColors(fileMap: Map<String, ByteArray>, themePath: String?): Map<String, Int> {
        val colors = defaultThemeColors()
        val bytes = (themePath?.let { fileMap[it] }) ?: fileMap["ppt/theme/theme1.xml"] ?: return colors
        runCatching {
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(bytes.inputStream(), "UTF-8")
            var ev = parser.eventType
            var currentSlot: String? = null
            var inClrScheme = false
            while (ev != XmlPullParser.END_DOCUMENT) {
                val tag = parser.name?.substringAfter(':')?.lowercase() ?: ""
                when (ev) {
                    XmlPullParser.START_TAG -> {
                        if (tag == "clrscheme") inClrScheme = true
                        else if (inClrScheme && currentSlot == null && tag in colors.keys) currentSlot = tag
                        else if (inClrScheme && currentSlot != null) {
                            val hex = when (tag) {
                                "srgbclr" -> parser.getAttributeValue(null, "val")
                                "sysclr" -> parser.getAttributeValue(null, "lastClr") ?: parser.getAttributeValue(null, "val")
                                else -> null
                            }
                            if (hex != null) {
                                parseHexColor(hex)?.let { colors[currentSlot] = it }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (tag == "clrscheme") inClrScheme = false
                        else if (tag == currentSlot) currentSlot = null
                    }
                }
                ev = parser.next()
            }
        }
        return colors
    }

    private fun parseHexColor(hex: String?): Int? {
        val h = hex?.trim()?.removePrefix("#") ?: return null
        return try {
            when (h.length) {
                6 -> (0xFF000000L or h.toLong(16)).toInt()
                8 -> h.toLong(16).toInt()
                else -> null
            }
        } catch (_: Exception) { null }
    }

    private fun presetColor(name: String?): Int? = when (name?.lowercase()) {
        "black" -> Color.BLACK
        "white" -> Color.WHITE
        "red" -> Color.RED
        "green" -> Color.GREEN
        "blue" -> Color.BLUE
        "yellow" -> Color.YELLOW
        "gray", "grey" -> Color.GRAY
        "dkgray", "darkgray" -> Color.DKGRAY
        "ltgray", "lightgray" -> Color.LTGRAY
        else -> null
    }

    private fun applyColorMods(base: Int, lumMod: Float?, lumOff: Float?, tint: Float?, shade: Float?, alpha: Float?): Int {
        var r = Color.red(base) / 255f
        var g = Color.green(base) / 255f
        var b = Color.blue(base) / 255f
        if (tint != null) {
            r = r + (1f - r) * (1f - tint)
            g = g + (1f - g) * (1f - tint)
            b = b + (1f - b) * (1f - tint)
        }
        if (shade != null) {
            r *= shade
            g *= shade
            b *= shade
        }
        if (lumMod != null || lumOff != null) {
            val m = lumMod ?: 1f
            val o = lumOff ?: 0f
            r = (r * m + o).coerceIn(0f, 1f)
            g = (g * m + o).coerceIn(0f, 1f)
            b = (b * m + o).coerceIn(0f, 1f)
        }
        val a = ((alpha ?: (Color.alpha(base) / 255f)) * 255f).roundToInt().coerceIn(0, 255)
        return Color.argb(a, (r * 255f).roundToInt().coerceIn(0, 255), (g * 255f).roundToInt().coerceIn(0, 255), (b * 255f).roundToInt().coerceIn(0, 255))
    }

    private fun readColorElement(parser: XmlPullParser, colorTag: String, themeColors: Map<String, Int>, clrMap: Map<String, String>): Int? {
        val rawVal = parser.getAttributeValue(null, "val")
        var base: Int? = when (colorTag) {
            "srgbclr" -> parseHexColor(rawVal)
            "sysclr" -> parseHexColor(parser.getAttributeValue(null, "lastClr") ?: rawVal)
            "prstclr" -> presetColor(rawVal)
            "schemeclr" -> {
                val key = rawVal?.lowercase() ?: ""
                val mapped = clrMap[key] ?: when (key) {
                    "tx1" -> clrMap["tx1"] ?: "dk1"
                    "tx2" -> clrMap["tx2"] ?: "dk2"
                    "bg1" -> clrMap["bg1"] ?: "lt1"
                    "bg2" -> clrMap["bg2"] ?: "lt2"
                    else -> key
                }
                themeColors[mapped] ?: themeColors[key]
            }
            else -> null
        }
        var lumMod: Float? = null
        var lumOff: Float? = null
        var tint: Float? = null
        var shade: Float? = null
        var alpha: Float? = null
        val startDepth = parser.depth
        var ev = parser.next()
        while (!(ev == XmlPullParser.END_TAG && parser.depth == startDepth)) {
            if (ev == XmlPullParser.END_DOCUMENT) break
            if (ev == XmlPullParser.START_TAG) {
                val t = parser.name?.substringAfter(':')?.lowercase() ?: ""
                val v = parser.getAttributeValue(null, "val")?.toFloatOrNull()?.div(100000f)
                when (t) {
                    "lummod" -> lumMod = v
                    "lumoff" -> lumOff = v
                    "tint" -> tint = v
                    "shade" -> shade = v
                    "alpha" -> alpha = v
                }
            }
            ev = parser.next()
        }
        return base?.let { applyColorMods(it, lumMod, lumOff, tint, shade, alpha) }
    }

    private fun decodeBoundedBitmap(bytes: ByteArray, maxDim: Int = 1800): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        var sample = 1
        while ((opts.outWidth / sample) > maxDim || (opts.outHeight / sample) > maxDim) {
            sample *= 2
        }
        val decOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decOpts)
    }

    private fun parsePptContainer(
        bytes: ByteArray,
        rels: Map<String, PptRel>,
        themeColors: Map<String, Int>,
        inheritedClrMap: Map<String, String>,
        slideNumber: Int? = null
    ): PptContainer {
        val elements = mutableListOf<PptElement>()
        val phByIdx = mutableMapOf<String, PptShape>()
        val phByType = mutableMapOf<String, PptShape>()
        val clrMap = inheritedClrMap.toMutableMap()
        var bgColor: Int? = null
        var bgImagePath: String? = null
        var showMasterSp = true
        var titleStyleSize: Float? = null
        var titleStyleColor: Int? = null
        var bodyStyleSize: Float? = null
        var bodyStyleColor: Int? = null

        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(bytes.inputStream(), "UTF-8")

        val tagStack = ArrayList<String>()
        val groupStack = ArrayList<PptGroupTransform>()

        // Group parse state
        var pendingGrpOffX = 0L; var pendingGrpOffY = 0L
        var pendingGrpExtX = 0L; var pendingGrpExtY = 0L
        var pendingGrpChOffX = 0L; var pendingGrpChOffY = 0L
        var pendingGrpChExtX = 0L; var pendingGrpChExtY = 0L
        var pendingGrpRot = 0f

        // Active shape/pic state
        var inShape = false
        var inPic = false
        var isConnector = false
        var shPhType: String? = null
        var shPhIdx: String? = null
        var shX = 0f; var shY = 0f; var shW = 0f; var shH = 0f; var shRot = 0f
        var shFlipH = false; var shFlipV = false; var shHasBounds = false
        var shGeom = "rect"
        var shFill: Int? = null
        var shNoFill = false
        var shStroke: Int? = null
        var shStrokeNoFill = false
        var shStrokeW = 1f
        var shTextBody: PptTextBody? = null
        var picPath: String? = null
        var picSrcRect: RectF? = null

        // Text / paragraph / run state
        var curPara: PptPara? = null
        var curRunText = StringBuilder()
        var curRunSize: Float? = null
        var curRunBold: Boolean? = null
        var curRunItalic: Boolean? = null
        var curRunUnderline = false
        var curRunColor: Int? = null
        var curRunFontKey: String? = null
        var curFldType: String? = null
        var inText = false
        var inSpFillGrad = false

        // GraphicFrame / Table state
        var inGraphicFrame = false
        var gfX = 0f; var gfY = 0f; var gfW = 0f; var gfH = 0f; var gfRot = 0f; var gfHasBounds = false
        var inTable = false
        var tblCols = mutableListOf<Long>()
        var tblRows = mutableListOf<PptTableRow>()
        var curRowHeight = 0L
        var curRowCells = mutableListOf<PptTableCell>()
        var curCellTextBody: PptTextBody? = null
        var curCellFill: Int? = null
        var curCellBorder: Int? = null
        var curCellGridSpan = 1
        var curCellRowSpan = 1
        var curCellHMerge = false
        var curCellVMerge = false

        fun parentTag(offset: Int = 1): String = tagStack.getOrNull(tagStack.size - 1 - offset) ?: ""

        fun applyGroupStack(t: PptTransform): PptTransform {
            var res = t
            for (i in groupStack.indices.reversed()) {
                res = groupStack[i].applyTo(res)
            }
            return res
        }

        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            val tag = parser.name?.substringAfter(':')?.lowercase() ?: ""
            when (ev) {
                XmlPullParser.START_TAG -> {
                    tagStack.add(tag)
                    val p1 = parentTag(1)
                    val p2 = parentTag(2)
                    val p3 = parentTag(3)

                    when (tag) {
                        "sld", "sldlayout" -> {
                            if (parser.getAttributeValue(null, "showMasterSp") == "0") showMasterSp = false
                        }
                        "clrmap", "overrideclrmapping" -> {
                            for (a in 0 until parser.attributeCount) {
                                val k = parser.getAttributeName(a).lowercase()
                                val v = parser.getAttributeValue(a).lowercase()
                                clrMap[k] = v
                            }
                        }
                        "grpsp" -> {
                            pendingGrpOffX = 0L; pendingGrpOffY = 0L
                            pendingGrpExtX = 0L; pendingGrpExtY = 0L
                            pendingGrpChOffX = 0L; pendingGrpChOffY = 0L
                            pendingGrpChExtX = 0L; pendingGrpChExtY = 0L
                            pendingGrpRot = 0f
                        }
                        "sp", "cxnsp" -> {
                            inShape = true; inPic = false; isConnector = (tag == "cxnsp")
                            shPhType = null; shPhIdx = null
                            shX = 0f; shY = 0f; shW = 0f; shH = 0f; shRot = 0f
                            shFlipH = false; shFlipV = false; shHasBounds = false
                            shGeom = if (isConnector) "line" else "rect"
                            shFill = null; shNoFill = false
                            shStroke = null; shStrokeNoFill = false; shStrokeW = 1f
                            shTextBody = null
                        }
                        "pic" -> {
                            inPic = true; inShape = false; isConnector = false
                            shPhType = null; shPhIdx = null
                            shX = 0f; shY = 0f; shW = 0f; shH = 0f; shRot = 0f
                            shFlipH = false; shFlipV = false; shHasBounds = false
                            picPath = null; picSrcRect = null
                        }
                        "graphicframe" -> {
                            inGraphicFrame = true
                            gfX = 0f; gfY = 0f; gfW = 0f; gfH = 0f; gfRot = 0f; gfHasBounds = false
                        }
                        "tbl" -> if (inGraphicFrame) {
                            inTable = true
                            tblCols = mutableListOf()
                            tblRows = mutableListOf()
                        }
                        "gridcol" -> if (inTable) {
                            tblCols.add(parser.getAttributeValue(null, "w")?.toLongOrNull() ?: 0L)
                        }
                        "tr" -> if (inTable) {
                            curRowHeight = parser.getAttributeValue(null, "h")?.toLongOrNull() ?: 370840L
                            curRowCells = mutableListOf()
                        }
                        "tc" -> if (inTable) {
                            curCellTextBody = null
                            curCellFill = null
                            curCellBorder = 0xFFD0D5DD.toInt()
                            curCellGridSpan = parser.getAttributeValue(null, "gridSpan")?.toIntOrNull() ?: 1
                            curCellRowSpan = parser.getAttributeValue(null, "rowSpan")?.toIntOrNull() ?: 1
                            curCellHMerge = parser.getAttributeValue(null, "hMerge") == "1"
                            curCellVMerge = parser.getAttributeValue(null, "vMerge") == "1"
                        }
                        "ph" -> if (inShape || inPic) {
                            shPhType = parser.getAttributeValue(null, "type")?.lowercase()
                            shPhIdx = parser.getAttributeValue(null, "idx")
                            if (shPhType == null && shPhIdx == null) shPhType = "body"
                        }
                        "xfrm" -> {
                            val rotVal = parser.getAttributeValue(null, "rot")?.toLongOrNull()?.let { it / 60000f } ?: 0f
                            val fh = parser.getAttributeValue(null, "flipH") == "1"
                            val fv = parser.getAttributeValue(null, "flipV") == "1"
                            when (p1) {
                                "grpsppr" -> pendingGrpRot = rotVal
                                "sppr" -> if (inShape || inPic) { shRot = rotVal; shFlipH = fh; shFlipV = fv }
                                "graphicframe" -> if (inGraphicFrame) gfRot = rotVal
                            }
                        }
                        "off" -> if (p1 == "xfrm") {
                            val ox = parser.getAttributeValue(null, "x")?.toLongOrNull() ?: 0L
                            val oy = parser.getAttributeValue(null, "y")?.toLongOrNull() ?: 0L
                            when (p2) {
                                "grpsppr" -> { pendingGrpOffX = ox; pendingGrpOffY = oy }
                                "sppr" -> if (inShape || inPic) { shX = ox.toFloat(); shY = oy.toFloat(); shHasBounds = true }
                                "graphicframe" -> if (inGraphicFrame) { gfX = ox.toFloat(); gfY = oy.toFloat(); gfHasBounds = true }
                            }
                        }
                        "ext" -> if (p1 == "xfrm") {
                            val cx = parser.getAttributeValue(null, "cx")?.toLongOrNull() ?: 0L
                            val cy = parser.getAttributeValue(null, "cy")?.toLongOrNull() ?: 0L
                            when (p2) {
                                "grpsppr" -> { pendingGrpExtX = cx; pendingGrpExtY = cy }
                                "sppr" -> if (inShape || inPic) { shW = cx.toFloat(); shH = cy.toFloat(); shHasBounds = true }
                                "graphicframe" -> if (inGraphicFrame) { gfW = cx.toFloat(); gfH = cy.toFloat(); gfHasBounds = true }
                            }
                        }
                        "choff" -> if (p1 == "xfrm" && p2 == "grpsppr") {
                            pendingGrpChOffX = parser.getAttributeValue(null, "x")?.toLongOrNull() ?: 0L
                            pendingGrpChOffY = parser.getAttributeValue(null, "y")?.toLongOrNull() ?: 0L
                        }
                        "chext" -> if (p1 == "xfrm" && p2 == "grpsppr") {
                            pendingGrpChExtX = parser.getAttributeValue(null, "cx")?.toLongOrNull() ?: 0L
                            pendingGrpChExtY = parser.getAttributeValue(null, "cy")?.toLongOrNull() ?: 0L
                        }
                        "prstgeom" -> if (inShape && p1 == "sppr") {
                            shGeom = parser.getAttributeValue(null, "prst")?.lowercase() ?: "rect"
                        }
                        "nofill" -> {
                            when (p1) {
                                "sppr" -> if (inShape) shNoFill = true
                                "ln" -> if (inShape) shStrokeNoFill = true
                            }
                        }
                        "ln" -> if (inShape && p1 == "sppr") {
                            val wEmu = parser.getAttributeValue(null, "w")?.toFloatOrNull()
                            if (wEmu != null) shStrokeW = (wEmu / 12700f).coerceIn(0.5f, 12f)
                        }
                        "gradfill" -> if (inShape && p1 == "sppr") inSpFillGrad = true
                        "srgbclr", "schemeclr", "sysclr", "prstclr" -> {
                            if (p1 == "solidfill" || p1 == "gs") {
                                val resolved = readColorElement(parser, tag, themeColors, clrMap)
                                // readColorElement already consumed the end tag for this color element!
                                tagStack.removeAt(tagStack.lastIndex)
                                if (resolved != null) {
                                    if (p1 == "gs") {
                                        if (inShape && "sppr" in tagStack && shFill == null) shFill = resolved
                                        else if ("bgpr" in tagStack && bgColor == null) bgColor = resolved
                                    } else when (p2) {
                                        "bgpr" -> bgColor = resolved
                                        "sppr" -> if (inShape && shFill == null) shFill = resolved
                                        "ln" -> if (inShape) shStroke = resolved
                                        "tcpr" -> if (inTable) curCellFill = resolved
                                        "rpr" -> curRunColor = resolved
                                        "defrpr", "endpararpr" -> {
                                            val cp = curPara
                                            if (cp != null) {
                                                if (cp.defColor == null) cp.defColor = resolved
                                            } else {
                                                val lvl = (p3.removePrefix("lvl").removeSuffix("ppr").toIntOrNull() ?: 1) - 1
                                                val tb = if (inTable) curCellTextBody else shTextBody
                                                if (tb != null && !tb.listDefColors.containsKey(lvl)) {
                                                    tb.listDefColors[lvl] = resolved
                                                } else if ("titlestyle" in tagStack) {
                                                    if (titleStyleColor == null) titleStyleColor = resolved
                                                } else if ("bodystyle" in tagStack) {
                                                    if (bodyStyleColor == null) bodyStyleColor = resolved
                                                }
                                            }
                                        }
                                    }
                                }
                                ev = parser.next()
                                continue
                            }
                        }
                        "srcrect" -> if (inPic && p1 == "blipfill") {
                            val l = (parser.getAttributeValue(null, "l")?.toFloatOrNull() ?: 0f) / 100000f
                            val t = (parser.getAttributeValue(null, "t")?.toFloatOrNull() ?: 0f) / 100000f
                            val r = (parser.getAttributeValue(null, "r")?.toFloatOrNull() ?: 0f) / 100000f
                            val b = (parser.getAttributeValue(null, "b")?.toFloatOrNull() ?: 0f) / 100000f
                            if (l > 0f || t > 0f || r > 0f || b > 0f) {
                                picSrcRect = RectF(l.coerceIn(0f, 0.9f), t.coerceIn(0f, 0.9f), (1f - r).coerceIn(0.1f, 1f), (1f - b).coerceIn(0.1f, 1f))
                            }
                        }
                        "blip" -> {
                            var embedId: String? = null
                            for (a in 0 until parser.attributeCount) {
                                if (parser.getAttributeName(a).substringAfter(':').lowercase() == "embed") {
                                    embedId = parser.getAttributeValue(a)
                                    break
                                }
                            }
                            if (embedId != null) {
                                val tgt = rels[embedId]?.target
                                if (inPic && p1 == "blipfill") picPath = tgt
                                else if ("bgpr" in tagStack) bgImagePath = tgt
                            }
                        }
                        "txbody" -> {
                            val tb = PptTextBody()
                            if (inTable) curCellTextBody = tb else if (inShape) shTextBody = tb
                        }
                        "bodypr" -> {
                            val tb = if (inTable) curCellTextBody else shTextBody
                            if (tb != null) {
                                parser.getAttributeValue(null, "anchor")?.lowercase()?.let { tb.anchor = it }
                                parser.getAttributeValue(null, "lIns")?.toFloatOrNull()?.let { tb.lInsPt = it / 12700f }
                                parser.getAttributeValue(null, "tIns")?.toFloatOrNull()?.let { tb.tInsPt = it / 12700f }
                                parser.getAttributeValue(null, "rIns")?.toFloatOrNull()?.let { tb.rInsPt = it / 12700f }
                                parser.getAttributeValue(null, "bIns")?.toFloatOrNull()?.let { tb.bInsPt = it / 12700f }
                            }
                        }
                        "normautofit" -> {
                            val tb = if (inTable) curCellTextBody else shTextBody
                            parser.getAttributeValue(null, "fontScale")?.toFloatOrNull()?.let {
                                tb?.fontScale = (it / 100000f).coerceIn(0.4f, 1f)
                            }
                        }
                        "p" -> if (p1 == "txbody") {
                            curPara = PptPara()
                        }
                        "ppr" -> {
                            val algn = parser.getAttributeValue(null, "algn")?.lowercase()
                            val lvl = parser.getAttributeValue(null, "lvl")?.toIntOrNull() ?: 0
                            curPara?.let {
                                it.align = algn
                                it.level = lvl
                            }
                        }
                        "lvl1ppr", "lvl2ppr", "lvl3ppr", "lvl4ppr" -> {
                            val algn = parser.getAttributeValue(null, "algn")?.lowercase()
                            val lvl = tag.removePrefix("lvl").removeSuffix("ppr").toInt() - 1
                            val tb = if (inTable) curCellTextBody else shTextBody
                            if (tb != null && algn != null) tb.listDefAligns[lvl] = algn
                        }
                        "buchar" -> curPara?.bulletChar = parser.getAttributeValue(null, "char") ?: "•"
                        "buautonum" -> curPara?.autoNum = true
                        "bunone" -> curPara?.noBullet = true
                        "r", "fld" -> if (curPara != null) {
                            curRunText = StringBuilder()
                            curRunSize = null; curRunBold = null; curRunItalic = null; curRunUnderline = false
                            curRunColor = null; curRunFontKey = null
                            curFldType = if (tag == "fld") parser.getAttributeValue(null, "type")?.lowercase() else null
                        }
                        "br" -> curPara?.runs?.add(PptRun("\n"))
                        "rpr" -> if (curPara != null) {
                            parser.getAttributeValue(null, "sz")?.toFloatOrNull()?.let { curRunSize = it / 100f }
                            parser.getAttributeValue(null, "b")?.let { curRunBold = (it == "1" || it == "true") }
                            parser.getAttributeValue(null, "i")?.let { curRunItalic = (it == "1" || it == "true") }
                            parser.getAttributeValue(null, "u")?.let { curRunUnderline = (it != "none") }
                        }
                        "defrpr", "endpararpr" -> {
                            val sz = parser.getAttributeValue(null, "sz")?.toFloatOrNull()?.div(100f)
                            val b = parser.getAttributeValue(null, "b")?.let { it == "1" || it == "true" }
                            val itVal = parser.getAttributeValue(null, "i")?.let { it == "1" || it == "true" }
                            val cp = curPara
                            if (cp != null) {
                                if (sz != null && cp.defSizePt == null) cp.defSizePt = sz
                                if (b != null && cp.defBold == null) cp.defBold = b
                                if (itVal != null && cp.defItalic == null) cp.defItalic = itVal
                            } else {
                                val lvl = (p1.removePrefix("lvl").removeSuffix("ppr").toIntOrNull() ?: 1) - 1
                                val tb = if (inTable) curCellTextBody else shTextBody
                                if (tb != null) {
                                    if (sz != null) tb.listDefSizes[lvl] = sz
                                    if (b != null) tb.listDefBolds[lvl] = b
                                } else if (sz != null) {
                                    if ("titlestyle" in tagStack && titleStyleSize == null) titleStyleSize = sz
                                    else if ("bodystyle" in tagStack && bodyStyleSize == null) bodyStyleSize = sz
                                }
                            }
                        }
                        "latin", "ea" -> {
                            val typeface = parser.getAttributeValue(null, "typeface")?.lowercase() ?: ""
                            if (p1 == "rpr" && curRunFontKey == null) {
                                curRunFontKey = when {
                                    typeface.contains("명조") || typeface.contains("바탕") || typeface.contains("궁서") || typeface.contains("serif") || typeface.contains("batang") -> "serif"
                                    typeface.contains("consolas") || typeface.contains("courier") || typeface.contains("mono") || typeface.contains("coding") -> "monospace"
                                    else -> null
                                }
                            }
                        }
                        "t" -> if (curPara != null && (p1 == "r" || p1 == "fld")) {
                            inText = true
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inText) curRunText.append(parser.text)
                }
                XmlPullParser.END_TAG -> {
                    when (tag) {
                        "grpsppr" -> {
                            groupStack.add(
                                PptGroupTransform(
                                    pendingGrpOffX, pendingGrpOffY,
                                    pendingGrpExtX, pendingGrpExtY,
                                    pendingGrpChOffX, pendingGrpChOffY,
                                    pendingGrpChExtX, pendingGrpChExtY,
                                    pendingGrpRot
                                )
                            )
                        }
                        "grpsp" -> if (groupStack.isNotEmpty()) groupStack.removeAt(groupStack.lastIndex)
                        "gradfill" -> inSpFillGrad = false
                        "t" -> inText = false
                        "r", "fld" -> curPara?.let { cp ->
                            val txt = if (curFldType == "slidenum" && slideNumber != null) {
                                slideNumber.toString()
                            } else {
                                curRunText.toString()
                            }
                            if (txt.isNotEmpty()) {
                                cp.runs.add(PptRun(txt, curRunSize, curRunBold, curRunItalic, curRunUnderline, curRunColor, curRunFontKey))
                            }
                            curFldType = null
                        }
                        "p" -> curPara?.takeIf { parentTag(1) == "txbody" }?.let { cp ->
                            val tb = if (inTable) curCellTextBody else shTextBody
                            tb?.paragraphs?.add(cp)
                            curPara = null
                        }
                        "tc" -> if (inTable) {
                            curRowCells.add(
                                PptTableCell(
                                    curCellTextBody,
                                    curCellFill,
                                    curCellBorder,
                                    curCellGridSpan,
                                    curCellRowSpan,
                                    curCellHMerge,
                                    curCellVMerge
                                )
                            )
                        }
                        "tr" -> if (inTable) {
                            tblRows.add(PptTableRow(curRowHeight, curRowCells))
                        }
                        "tbl" -> if (inTable && inGraphicFrame) {
                            val finalXfrm = applyGroupStack(PptTransform(gfX, gfY, gfW, gfH, gfRot, hasBounds = gfHasBounds))
                            elements.add(PptTable(finalXfrm, tblCols, tblRows))
                            inTable = false
                        }
                        "graphicframe" -> inGraphicFrame = false
                        "sp", "cxnsp" -> if (inShape) {
                            val rawXfrm = PptTransform(shX, shY, shW, shH, shRot, shFlipH, shFlipV, shHasBounds)
                            val finalXfrm = if (shHasBounds) applyGroupStack(rawXfrm) else rawXfrm
                            val strokeC = if (shStrokeNoFill) null else shStroke
                            val fillC = if (shNoFill) null else shFill
                            val shapeObj = PptShape(finalXfrm, shGeom, isConnector, fillC, strokeC, shStrokeW, shTextBody, shPhType, shPhIdx)
                            elements.add(shapeObj)
                            shPhIdx?.let { phByIdx[it] = shapeObj }
                            shPhType?.let { if (!phByType.containsKey(it)) phByType[it] = shapeObj }
                            inShape = false
                        }
                        "pic" -> if (inPic) {
                            val rawXfrm = PptTransform(shX, shY, shW, shH, shRot, shFlipH, shFlipV, shHasBounds)
                            val finalXfrm = if (shHasBounds) applyGroupStack(rawXfrm) else rawXfrm
                            val path = picPath
                            if (path != null) {
                                val picObj = PptPic(finalXfrm, path, picSrcRect, shPhType, shPhIdx)
                                elements.add(picObj)
                            }
                            inPic = false
                        }
                    }
                    if (tagStack.isNotEmpty()) tagStack.removeAt(tagStack.lastIndex)
                }
            }
            ev = parser.next()
        }

        return PptContainer(
            bgColor, bgImagePath, showMasterSp, elements, phByIdx, phByType,
            titleStyleSize, titleStyleColor, bodyStyleSize, bodyStyleColor, clrMap
        )
    }

    private fun findPlaceholder(phType: String?, phIdx: String?, layout: PptContainer?, master: PptContainer?): PptShape? {
        if (phIdx != null) {
            layout?.phByIdx?.get(phIdx)?.let { return it }
            master?.phByIdx?.get(phIdx)?.let { return it }
        }
        if (phType != null) {
            layout?.phByType?.get(phType)?.let { return it }
            master?.phByType?.get(phType)?.let { return it }
            if (phType == "ctrtitle") {
                layout?.phByType?.get("title")?.let { return it }
                master?.phByType?.get("title")?.let { return it }
            }
            if (phType == "subtitle") {
                layout?.phByType?.get("body")?.let { return it }
                master?.phByType?.get("body")?.let { return it }
            }
        }
        return null
    }

    private fun renderTextBodyToCanvas(
        c: Canvas,
        tb: PptTextBody,
        boxW: Float,
        boxH: Float,
        ptScale: Float,
        phTemplate: PptShape?,
        layout: PptContainer?,
        master: PptContainer?,
        phType: String?,
        defaultColor: Int = 0xFF1C1C1E.toInt()
    ) {
        if (tb.paragraphs.isEmpty()) return
        val nonEmpty = tb.paragraphs.any { p -> p.runs.any { it.text.isNotBlank() } }
        if (!nonEmpty) return

        val lIns = tb.lInsPt * ptScale
        val tIns = tb.tInsPt * ptScale
        val rIns = tb.rInsPt * ptScale
        val bIns = tb.bInsPt * ptScale
        val availW = (boxW - lIns - rIns).roundToInt().coerceAtLeast(16)
        val availH = (boxH - tIns - bIns).coerceAtLeast(12f)

        val isTitle = phType == "title" || phType == "ctrtitle"
        val isSub = phType == "subtitle"
        val isFooter = phType == "sldnum" || phType == "ftr" || phType == "dt"
        val fallbackSz = when {
            isTitle -> layout?.titleStyleSize ?: master?.titleStyleSize ?: 32f
            isSub -> 20f
            isFooter -> 11f
            else -> layout?.bodyStyleSize ?: master?.bodyStyleSize ?: 18f
        }
        val fallbackColor = when {
            isTitle -> master?.titleStyleColor ?: defaultColor
            else -> master?.bodyStyleColor ?: defaultColor
        }

        fun buildParaLayouts(extraScale: Float): Pair<List<Triple<StaticLayout, Float, Float>>, Float> {
            val layouts = mutableListOf<Triple<StaticLayout, Float, Float>>()
            var totalH = 0f
            var autoCounter = 1
            for (para in tb.paragraphs) {
                val lvl = para.level.coerceIn(0, 4)
                val tplTb = phTemplate?.textBody
                val lvlDefSz = tb.listDefSizes[lvl] ?: tplTb?.listDefSizes?.get(lvl)
                val lvlDefColor = tb.listDefColors[lvl] ?: tplTb?.listDefColors?.get(lvl)
                val lvlDefAlign = para.align ?: tb.listDefAligns[lvl] ?: tplTb?.listDefAligns?.get(lvl)
                val lvlDefBold = para.defBold ?: tb.listDefBolds[lvl] ?: tplTb?.listDefBolds?.get(lvl)

                val ssb = SpannableStringBuilder()
                val rawText = para.runs.joinToString("") { it.text }
                val hasBullet = !para.noBullet && rawText.isNotBlank() && (para.bulletChar != null || para.autoNum || (!isTitle && !isSub && !isFooter && lvl > 0))
                val bulletPrefix = when {
                    para.autoNum -> "${autoCounter++}. "
                    para.bulletChar != null -> "${para.bulletChar} "
                    hasBullet -> "• "
                    else -> ""
                }

                val basePt = ((para.defSizePt ?: lvlDefSz ?: fallbackSz) * tb.fontScale * ptScale * extraScale).coerceIn(6f, 96f)
                val baseColor = para.defColor ?: lvlDefColor ?: fallbackColor
                val baseBold = lvlDefBold ?: isTitle

                if (bulletPrefix.isNotEmpty()) {
                    val start = ssb.length
                    ssb.append(bulletPrefix)
                    val pxSize = basePt.roundToInt().coerceAtLeast(6)
                    ssb.setSpan(AbsoluteSizeSpan(pxSize, false), start, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    ssb.setSpan(ForegroundColorSpan(para.runs.firstOrNull()?.color ?: baseColor), start, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }

                for (run in para.runs) {
                    val start = ssb.length
                    ssb.append(run.text)
                    val end = ssb.length
                    if (end > start) {
                        val rPt = ((run.fontSizePt ?: para.defSizePt ?: lvlDefSz ?: fallbackSz) * tb.fontScale * ptScale * extraScale).coerceIn(6f, 96f)
                        val rPx = rPt.roundToInt().coerceAtLeast(6)
                        val rColor = run.color ?: baseColor
                        val rBold = run.bold ?: baseBold
                        val rItalic = run.italic ?: para.defItalic ?: false
                        ssb.setSpan(AbsoluteSizeSpan(rPx, false), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        ssb.setSpan(ForegroundColorSpan(rColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        val style = when {
                            rBold && rItalic -> android.graphics.Typeface.BOLD_ITALIC
                            rBold -> android.graphics.Typeface.BOLD
                            rItalic -> android.graphics.Typeface.ITALIC
                            else -> android.graphics.Typeface.NORMAL
                        }
                        if (style != android.graphics.Typeface.NORMAL) {
                            ssb.setSpan(StyleSpan(style), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                        if (run.underline) {
                            ssb.setSpan(UnderlineSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                    }
                }

                val align = when (lvlDefAlign) {
                    "ctr" -> Layout.Alignment.ALIGN_CENTER
                    "r" -> Layout.Alignment.ALIGN_OPPOSITE
                    else -> Layout.Alignment.ALIGN_NORMAL
                }
                if (ssb.isNotEmpty()) {
                    ssb.setSpan(AlignmentSpan.Standard(align), 0, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }

                val firstKey = para.runs.firstOrNull { it.fontKey != null }?.fontKey ?: "sans"
                val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = basePt
                    color = baseColor
                    AppFonts.applyToPaint(this, firstKey, baseBold, para.defItalic == true)
                }
                val indent = if (lvl > 0) lvl * 14f * ptScale else 0f
                val w = (availW - indent.roundToInt()).coerceAtLeast(16)
                val sl = StaticLayout.Builder.obtain(ssb, 0, ssb.length, tp, w)
                    .setLineSpacing(0f, 1.12f)
                    .build()
                val gap = (para.spaceAfterPt * ptScale * extraScale).coerceAtLeast(1f)
                layouts.add(Triple(sl, indent, gap))
                totalH += sl.height + gap
            }
            return layouts to totalH
        }

        var (layouts, totalH) = buildParaLayouts(1f)
        if (totalH > availH * 1.05f && boxH > 20f) {
            val fitScale = (availH / totalH).coerceIn(0.55f, 1f)
            val rebuilt = buildParaLayouts(fitScale)
            layouts = rebuilt.first
            totalH = rebuilt.second
        }

        val startY = when (tb.anchor) {
            "ctr" -> tIns + max(0f, (availH - totalH) / 2f)
            "b" -> tIns + max(0f, availH - totalH)
            else -> tIns
        }

        var y = startY
        for ((sl, indent, gap) in layouts) {
            c.save()
            c.translate(lIns + indent, y)
            sl.draw(c)
            c.restore()
            y += sl.height + gap
        }
    }

    private fun renderPptElement(
        c: Canvas,
        el: PptElement,
        emuToPx: Float,
        ptScale: Float,
        fileMap: Map<String, ByteArray>,
        decodedBitmaps: MutableList<Bitmap>,
        layout: PptContainer?,
        master: PptContainer?,
        isMasterPass: Boolean
    ) {
        when (el) {
            is PptPic -> {
                val ph = if (!el.xfrm.hasBounds) findPlaceholder(el.phType, el.phIdx, layout, master) else null
                val xfrm = if (el.xfrm.hasBounds) el.xfrm else ph?.xfrm ?: return
                val x = xfrm.x * emuToPx
                val y = xfrm.y * emuToPx
                val w = xfrm.w * emuToPx
                val h = xfrm.h * emuToPx
                if (w <= 0.5f || h <= 0.5f) return

                val imgBytes = fileMap[el.imagePath] ?: return
                val bmp = decodeBoundedBitmap(imgBytes) ?: return
                decodedBitmaps.add(bmp)

                val srcRect = el.srcRect?.let { sr ->
                    Rect(
                        (sr.left * bmp.width).roundToInt().coerceIn(0, bmp.width - 1),
                        (sr.top * bmp.height).roundToInt().coerceIn(0, bmp.height - 1),
                        (sr.right * bmp.width).roundToInt().coerceIn(1, bmp.width),
                        (sr.bottom * bmp.height).roundToInt().coerceIn(1, bmp.height)
                    )
                }
                val dstRect = RectF(x, y, x + w, y + h)
                val pPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

                c.save()
                val cx = x + w / 2f
                val cy = y + h / 2f
                if (xfrm.rotDeg != 0f) c.rotate(xfrm.rotDeg, cx, cy)
                if (xfrm.flipH || xfrm.flipV) c.scale(if (xfrm.flipH) -1f else 1f, if (xfrm.flipV) -1f else 1f, cx, cy)
                c.drawBitmap(bmp, srcRect, dstRect, pPaint)
                c.restore()
            }
            is PptShape -> {
                if (isMasterPass && (el.phType != null || el.phIdx != null)) return
                val ph = findPlaceholder(el.phType, el.phIdx, layout, master)
                val xfrm = if (el.xfrm.hasBounds) el.xfrm else ph?.xfrm ?: return
                val x = xfrm.x * emuToPx
                val y = xfrm.y * emuToPx
                val w = xfrm.w * emuToPx
                val h = xfrm.h * emuToPx
                if (w < 0.5f && h < 0.5f) return

                c.save()
                val cx = x + w / 2f
                val cy = y + h / 2f
                if (xfrm.rotDeg != 0f) c.rotate(xfrm.rotDeg, cx, cy)

                if (el.isConnector || el.geom == "line" || el.geom == "straightconnector1") {
                    val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = el.strokeColor ?: 0xFF475467.toInt()
                        strokeWidth = max(1f, el.strokeWidthPt * ptScale)
                        style = Paint.Style.STROKE
                    }
                    val x0 = if (xfrm.flipH) x + w else x
                    val y0 = if (xfrm.flipV) y + h else y
                    val x1 = if (xfrm.flipH) x else x + w
                    val y1 = if (xfrm.flipV) y else y + h
                    c.drawLine(x0, y0, x1, y1, lineP)
                } else {
                    val rect = RectF(x, y, x + w, y + h)
                    val effFill = el.fillColor ?: ph?.fillColor
                    if (effFill != null && w > 0.5f && h > 0.5f) {
                        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = effFill; style = Paint.Style.FILL }
                        when {
                            el.geom == "ellipse" -> c.drawOval(rect, fp)
                            el.geom.contains("roundrect") -> {
                                val r = minOf(w, h) * 0.12f
                                c.drawRoundRect(rect, r, r, fp)
                            }
                            else -> c.drawRect(rect, fp)
                        }
                    }
                    val effStroke = el.strokeColor ?: ph?.strokeColor
                    if (effStroke != null && el.strokeWidthPt > 0f && w > 0.5f && h > 0.5f) {
                        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = effStroke
                            strokeWidth = el.strokeWidthPt * ptScale
                            style = Paint.Style.STROKE
                        }
                        when {
                            el.geom == "ellipse" -> c.drawOval(rect, sp)
                            el.geom.contains("roundrect") -> {
                                val r = minOf(w, h) * 0.12f
                                c.drawRoundRect(rect, r, r, sp)
                            }
                            else -> c.drawRect(rect, sp)
                        }
                    }
                    if (el.textBody != null && w > 8f && h > 8f) {
                        c.save()
                        c.translate(x, y)
                        renderTextBodyToCanvas(c, el.textBody, w, h, ptScale, ph, layout, master, el.phType)
                        c.restore()
                    }
                }
                c.restore()
            }
            is PptTable -> {
                if (!el.xfrm.hasBounds) return
                val tx = el.xfrm.x * emuToPx
                val ty = el.xfrm.y * emuToPx
                val tw = el.xfrm.w * emuToPx
                val th = el.xfrm.h * emuToPx
                if (tw <= 1f || th <= 1f || el.rows.isEmpty()) return

                val totalGridW = el.colWidthsEmu.sum().toFloat().coerceAtLeast(1f)
                val colScaleX = tw / totalGridW
                val colStarts = FloatArray(el.colWidthsEmu.size + 1)
                for (ci in el.colWidthsEmu.indices) {
                    colStarts[ci + 1] = colStarts[ci] + el.colWidthsEmu[ci] * colScaleX
                }

                val totalRowH = el.rows.sumOf { it.heightEmu }.toFloat().coerceAtLeast(1f)
                val rowScaleY = th / totalRowH
                val rowStarts = FloatArray(el.rows.size + 1)
                for (ri in el.rows.indices) {
                    rowStarts[ri + 1] = rowStarts[ri] + el.rows[ri].heightEmu * rowScaleY
                }

                val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFD0D5DD.toInt()
                    style = Paint.Style.STROKE
                    strokeWidth = 0.8f * ptScale
                }

                for (ri in el.rows.indices) {
                    val row = el.rows[ri]
                    for (ci in row.cells.indices) {
                        val cell = row.cells[ci]
                        if (cell.hMerge || cell.vMerge) continue
                        val endCol = (ci + cell.gridSpan).coerceAtMost(colStarts.lastIndex)
                        val endRow = (ri + cell.rowSpan).coerceAtMost(rowStarts.lastIndex)
                        val cx0 = tx + (colStarts.getOrNull(ci) ?: 0f)
                        val cy0 = ty + rowStarts[ri]
                        val cx1 = tx + (colStarts.getOrNull(endCol) ?: tw)
                        val cy1 = ty + rowStarts[endRow]
                        val cellRect = RectF(cx0, cy0, cx1, cy1)

                        val fill = cell.fillColor ?: if (ri == 0) 0xFFF2F4F7.toInt() else Color.WHITE
                        c.drawRect(cellRect, Paint().apply { color = fill })
                        c.drawRect(cellRect, gridPaint)

                        cell.textBody?.let { tb ->
                            c.save()
                            c.translate(cx0, cy0)
                            renderTextBodyToCanvas(c, tb, cx1 - cx0, cy1 - cy0, ptScale, null, layout, master, null)
                            c.restore()
                        }
                    }
                }
            }
        }
    }

    /** PPTX -> PDF: 슬라이드 원본 크기, 이미지 크롭/그룹 좌표, 레이아웃/마스터 상속, 표와 도형을 그대로 보존하여 PDF로 렌더링 */
    private fun convertPptx(input: InputStream, out: OutputStream): Boolean {
        try {
            val fileMap = mutableMapOf<String, ByteArray>()
            val imageExt = setOf("png", "jpg", "jpeg", "gif", "bmp", "webp")
            ZipInputStream(input).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val norm = entry.name.replace('\\', '/')
                    // media는 그림만: 슬라이드에 든 동영상·음성까지 메모리에 올리면 OOM
                    val isImage = norm.startsWith("ppt/media/") && norm.substringAfterLast('.').lowercase() in imageExt
                    if (!entry.isDirectory && (norm.endsWith(".xml") || norm.endsWith(".rels") || isImage)) {
                        fileMap[norm] = zis.readBytes()
                    }
                    entry = zis.nextEntry
                }
            }

            if (fileMap.isEmpty()) return false

            // 1. 슬라이드 원본 크기 (1 pt = 12700 EMU)
            var slideCx = 12192000L
            var slideCy = 6858000L
            fileMap["ppt/presentation.xml"]?.let { presBytes ->
                runCatching {
                    val parser = XmlPullParserFactory.newInstance().newPullParser()
                    parser.setInput(presBytes.inputStream(), "UTF-8")
                    var ev = parser.eventType
                    while (ev != XmlPullParser.END_DOCUMENT) {
                        val tag = parser.name?.substringAfter(':')?.lowercase() ?: ""
                        if (ev == XmlPullParser.START_TAG && tag == "sldsz") {
                            parser.getAttributeValue(null, "cx")?.toLongOrNull()?.let { if (it > 0) slideCx = it }
                            parser.getAttributeValue(null, "cy")?.toLongOrNull()?.let { if (it > 0) slideCy = it }
                        }
                        ev = parser.next()
                    }
                }
            }

            val rawPtW = slideCx / 12700f
            val rawPtH = slideCy / 12700f
            val ptScale = if (maxOf(rawPtW, rawPtH) in 480f..1200f) 1f else 960f / maxOf(rawPtW, rawPtH)
            val slideW = (rawPtW * ptScale).roundToInt().coerceAtLeast(100)
            val slideH = (rawPtH * ptScale).roundToInt().coerceAtLeast(100)
            val emuToPx = ptScale / 12700f

            // 2. 슬라이드 순서 결정
            val slideNames = mutableListOf<String>()
            val presRels = parseRels(fileMap, "ppt/presentation.xml")
            val presBytes = fileMap["ppt/presentation.xml"]
            if (presRels.isNotEmpty() && presBytes != null) {
                runCatching {
                    val presParser = XmlPullParserFactory.newInstance().newPullParser()
                    presParser.setInput(presBytes.inputStream(), "UTF-8")
                    var ev = presParser.eventType
                    while (ev != XmlPullParser.END_DOCUMENT) {
                        val tag = presParser.name?.substringAfter(':')?.lowercase() ?: ""
                        if (ev == XmlPullParser.START_TAG && tag == "sldid") {
                            var rId: String? = null
                            for (a in 0 until presParser.attributeCount) {
                                if (presParser.getAttributeName(a).substringAfter(':').lowercase() == "id") {
                                    rId = presParser.getAttributeValue(a)
                                    break
                                }
                            }
                            val path = rId?.let { presRels[it]?.target }
                            if (path != null && fileMap.containsKey(path)) slideNames.add(path)
                        }
                        ev = presParser.next()
                    }
                }
            }

            if (slideNames.isEmpty()) {
                val regex = Regex("ppt/slides/slide(\\d+)\\.xml")
                slideNames.addAll(
                    fileMap.keys
                        .filter { regex.matches(it) }
                        .sortedBy { regex.find(it)?.groupValues?.get(1)?.toIntOrNull() ?: 0 }
                )
            }
            if (slideNames.isEmpty()) return false

            val themeCache = mutableMapOf<String, Map<String, Int>>()
            val masterCache = mutableMapOf<String, PptContainer>()
            val layoutCache = mutableMapOf<String, PptContainer>()
            val baseTheme = parseThemeColors(fileMap, null)

            val doc = PdfDocument()

            slideNames.forEachIndexed { idx, sname ->
                val sRels = parseRels(fileMap, sname)
                val layoutPath = sRels.values.firstOrNull { it.type.contains("slidelayout", ignoreCase = true) }?.target
                val layoutRels = layoutPath?.let { parseRels(fileMap, it) } ?: emptyMap()
                val masterPath = layoutRels.values.firstOrNull { it.type.contains("slidemaster", ignoreCase = true) }?.target
                val masterRels = masterPath?.let { parseRels(fileMap, it) } ?: emptyMap()
                val themePath = masterRels.values.firstOrNull { it.type.contains("theme", ignoreCase = true) }?.target

                val themeColors = themePath?.let {
                    themeCache.getOrPut(it) { parseThemeColors(fileMap, it) }
                } ?: baseTheme

                val defaultClrMap = mapOf("bg1" to "lt1", "tx1" to "dk1", "bg2" to "lt2", "tx2" to "dk2")

                val master = masterPath?.let { mp ->
                    fileMap[mp]?.let { mb ->
                        masterCache.getOrPut(mp) { parsePptContainer(mb, masterRels, themeColors, defaultClrMap) }
                    }
                }

                val masterClrMap = master?.clrMap ?: defaultClrMap
                val layout = layoutPath?.let { lp ->
                    fileMap[lp]?.let { lb ->
                        layoutCache.getOrPut(lp) { parsePptContainer(lb, layoutRels, themeColors, masterClrMap) }
                    }
                }

                val slideBytes = fileMap[sname] ?: return@forEachIndexed
                val slide = parsePptContainer(slideBytes, sRels, themeColors, layout?.clrMap ?: masterClrMap, slideNumber = idx + 1)

                val page = doc.startPage(PdfDocument.PageInfo.Builder(slideW, slideH, idx + 1).create())
                val c = page.canvas
                val bgCol = slide.bgColor ?: layout?.bgColor ?: master?.bgColor ?: Color.WHITE
                c.drawColor(bgCol)

                val decodedBitmaps = mutableListOf<Bitmap>()
                val bgImgPath = slide.bgImagePath ?: layout?.bgImagePath ?: master?.bgImagePath
                if (bgImgPath != null) {
                    fileMap[bgImgPath]?.let { b ->
                        decodeBoundedBitmap(b)?.let { bmp ->
                            decodedBitmaps.add(bmp)
                            c.drawBitmap(bmp, null, RectF(0f, 0f, slideW.toFloat(), slideH.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
                        }
                    }
                }

                // 1) 마스터 및 레이아웃의 배경 장식 도형/이미지 먼저 그리기 (Z-order)
                if (slide.showMasterSp) {
                    if (layout?.showMasterSp != false) {
                        master?.elements?.forEach { el ->
                            if (el.phType == null && el.phIdx == null) {
                                renderPptElement(c, el, emuToPx, ptScale, fileMap, decodedBitmaps, null, master, isMasterPass = true)
                            }
                        }
                    }
                    layout?.elements?.forEach { el ->
                        if (el.phType == null && el.phIdx == null) {
                            renderPptElement(c, el, emuToPx, ptScale, fileMap, decodedBitmaps, layout, master, isMasterPass = true)
                        }
                    }
                }

                // 2) 슬라이드의 실제 요소들(도형, 이미지, 표)을 원본 XML Z-order 및 정확한 위치/크기로 그리기
                for (el in slide.elements) {
                    renderPptElement(c, el, emuToPx, ptScale, fileMap, decodedBitmaps, layout, master, isMasterPass = false)
                }

                doc.finishPage(page)
                for (bmp in decodedBitmaps) {
                    try { bmp.recycle() } catch (_: Exception) {}
                }
            }

            doc.writeTo(out)
            doc.close()
            return true
        } catch (e: Exception) {
            e.printStackTrace()
            return false
        }
    }

    /** 텍스트/마크다운 -> A4 PDF 조판 */
    private fun convertText(input: InputStream, out: OutputStream): Boolean =
        renderTextParagraphsToPdf(decodeText(input.readBytes()).lines(), out, isA4 = true)

    private fun renderTextParagraphsToPdf(paragraphs: List<String>, out: OutputStream, isA4: Boolean): Boolean {
        val doc = PdfDocument()
        val pageW = if (isA4) 595 else 842
        val pageH = if (isA4) 842 else 595
        val marginX = 48f
        val marginY = 56f
        val contentW = (pageW - 2 * marginX).roundToInt()
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 13f
            color = 0xFF1C1C1E.toInt()
            AppFonts.applyToPaint(this, "sans")
        }

        var pageNum = 1
        var curPage = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var curCanvas = curPage.canvas
        curCanvas.drawColor(Color.WHITE)
        var curY = marginY

        for (p in paragraphs) {
            val layout = StaticLayout.Builder.obtain(p, 0, p.length, textPaint, contentW).build()
            // 한 문단이 한 쪽보다 길어도 줄 단위로 나눠 다음 쪽에 이어 그림 (예전에는 쪽 아래로 넘친 줄이 잘려 사라짐)
            var line = 0
            while (line < layout.lineCount) {
                val avail = pageH - marginY - curY
                val top = layout.getLineTop(line)
                var end = line
                while (end < layout.lineCount && layout.getLineBottom(end) - top <= avail) end++
                if (end == line) {
                    if (curY > marginY) { // 이 쪽에는 한 줄도 안 들어감 → 새 쪽
                        doc.finishPage(curPage)
                        pageNum++
                        curPage = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                        curCanvas = curPage.canvas
                        curCanvas.drawColor(Color.WHITE)
                        curY = marginY
                        continue
                    }
                    end = line + 1 // 빈 쪽인데도 안 들어가는 아주 큰 줄: 한 줄만이라도 그림
                }
                val bottom = layout.getLineBottom(end - 1)
                curCanvas.save()
                curCanvas.translate(marginX, curY - top)
                curCanvas.clipRect(0f, top.toFloat(), contentW.toFloat(), bottom.toFloat())
                layout.draw(curCanvas)
                curCanvas.restore()
                curY += (bottom - top).toFloat()
                line = end
                if (line < layout.lineCount) { // 문단이 남았으면 새 쪽에서 이어서
                    doc.finishPage(curPage)
                    pageNum++
                    curPage = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                    curCanvas = curPage.canvas
                    curCanvas.drawColor(Color.WHITE)
                    curY = marginY
                }
            }
            curY += 10f
        }
        doc.finishPage(curPage)
        doc.writeTo(out)
        doc.close()
        return true
    }
}
