package com.alumnioffice.kengeri.events

import java.io.ByteArrayOutputStream

/**
 * A small PDF writer (no libraries) for tickets, certificates, brochures and reports.
 * Coordinates are in points from the top-left corner of the page. Text uses the standard
 * Helvetica and Times fonts (WinAnsi), so ₹ is written as "Rs.".
 */
class Pdf(val width: Float = 595f, val height: Float = 842f) {
    class Rgb(val r: Int, val g: Int, val b: Int) {
        constructor(hex: String) : this(hex.substring(0, 2).toInt(16), hex.substring(2, 4).toInt(16), hex.substring(4, 6).toInt(16))
        fun op(fill: Boolean) = "%.3f %.3f %.3f %s".format(java.util.Locale.US, r / 255f, g / 255f, b / 255f, if (fill) "rg" else "RG")
    }

    enum class Font(val ps: String, val res: String) {
        REG("Helvetica", "F1"), BOLD("Helvetica-Bold", "F2"), OBLIQUE("Helvetica-Oblique", "F3"),
        SERIF("Times-Roman", "F4"), SERIF_BOLD("Times-Bold", "F5"), SERIF_ITALIC("Times-BoldItalic", "F6"),
    }

    private class Img(val jpeg: ByteArray, val w: Int, val h: Int)

    private val pages = mutableListOf<StringBuilder>()
    private val pageImages = mutableListOf<MutableList<Int>>()
    private val images = mutableListOf<Img>()
    private var cur = StringBuilder()

    var y = 0f   // a cursor for flowing layouts

    init { newPage() }

    fun newPage() {
        cur = StringBuilder(); pages.add(cur); pageImages.add(mutableListOf()); y = 48f
    }

    private fun f(v: Float) = "%.2f".format(java.util.Locale.US, v)
    private fun py(top: Float) = height - top

    fun rect(x: Float, top: Float, w: Float, h: Float, fill: Rgb? = null, stroke: Rgb? = null, lineWidth: Float = 1f) {
        if (fill != null) cur.append(fill.op(true)).append('\n')
        if (stroke != null) cur.append(stroke.op(false)).append(' ').append(f(lineWidth)).append(" w\n")
        cur.append("${f(x)} ${f(py(top + h))} ${f(w)} ${f(h)} re ")
        cur.append(when { fill != null && stroke != null -> "B"; fill != null -> "f"; else -> "S" }).append('\n')
    }

    fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Rgb, lineWidth: Float = 1f) {
        cur.append(color.op(false)).append(' ').append(f(lineWidth)).append(" w ${f(x1)} ${f(py(y1))} m ${f(x2)} ${f(py(y2))} l S\n")
    }

    /** Draws [text] with its baseline at [top] + size. */
    fun text(x: Float, top: Float, text: String, size: Float = 11f, font: Font = Font.REG, color: Rgb = INK) {
        cur.append("BT ").append(color.op(true)).append(" /${font.res} ${f(size)} Tf ${f(x)} ${f(py(top + size))} Td (")
            .append(escape(text)).append(") Tj ET\n")
    }

    fun textCenter(cx: Float, top: Float, text: String, size: Float = 11f, font: Font = Font.REG, color: Rgb = INK) =
        text(cx - width(text, size, font) / 2, top, text, size, font, color)

    fun textRight(right: Float, top: Float, text: String, size: Float = 11f, font: Font = Font.REG, color: Rgb = INK) =
        text(right - width(text, size, font), top, text, size, font, color)

    /** Wraps [text] into lines of at most [maxWidth]. */
    fun wrap(text: String, maxWidth: Float, size: Float, font: Font = Font.REG): List<String> {
        val out = mutableListOf<String>()
        for (para in text.split('\n')) {
            var line = ""
            for (word in para.split(' ').filter { it.isNotEmpty() }) {
                val t = if (line.isEmpty()) word else "$line $word"
                if (width(t, size, font) <= maxWidth || line.isEmpty()) line = t else { out += line; line = word }
            }
            out += line
        }
        return out
    }

    /** Writes wrapped text from the cursor, starting new pages as needed. Returns the height used. */
    fun para(x: Float, text: String, maxWidth: Float, size: Float = 10.5f, font: Font = Font.REG, color: Rgb = INK, lead: Float = 1.35f, center: Boolean = false) {
        for (l in wrap(text, maxWidth, size, font)) {
            ensure(size * lead)
            if (center) textCenter(x + maxWidth / 2, y, l, size, font, color) else text(x, y, l, size, font, color)
            y += size * lead
        }
    }

    /** Starts a new page when fewer than [needed] points remain. */
    fun ensure(needed: Float, bottom: Float = 56f) { if (y + needed > height - bottom) newPage() }

    fun jpeg(bytes: ByteArray, w: Int, h: Int, x: Float, top: Float, dw: Float, dh: Float) {
        images += Img(bytes, w, h)
        val n = images.size
        pageImages.last() += n
        cur.append("q ${f(dw)} 0 0 ${f(dh)} ${f(x)} ${f(py(top + dh))} cm /Im$n Do Q\n")
    }

    /** Draws a QR code from a module grid. */
    fun qr(modules: Array<BooleanArray>, x: Float, top: Float, size: Float, color: Rgb = INK) {
        val n = modules.size
        if (n == 0) return
        val m = size / n
        cur.append(color.op(true)).append('\n')
        for (r in 0 until n) for (c in 0 until n) if (modules[r][c]) cur.append("${f(x + c * m)} ${f(py(top + (r + 1) * m))} ${f(m + 0.02f)} ${f(m + 0.02f)} re\n")
        cur.append("f\n")
    }

    /** A simple table from the cursor; [widths] are fractions of [w]. Header row is shaded. */
    fun table(x: Float, w: Float, header: List<String>, rows: List<List<String>>, widths: List<Float>, size: Float = 9f, rightAlign: Set<Int> = emptySet()) {
        val rowH = size * 2f
        fun drawRow(cells: List<String>, head: Boolean, shade: Boolean) {
            ensure(rowH)
            if (head) rect(x, y, w, rowH, fill = BLUE) else if (shade) rect(x, y, w, rowH, fill = Rgb("F1F5F9"))
            var cx = x
            cells.forEachIndexed { i, cell ->
                val cw = w * widths[i]
                val font = if (head) Font.BOLD else Font.REG
                var t = cell
                while (t.isNotEmpty() && width(t, size, font) > cw - 8) t = t.dropLast(1)
                if (t != cell && t.length > 1) t = t.dropLast(1) + "…"
                val col = if (head) WHITE else INK
                if (i in rightAlign) textRight(cx + cw - 4, y + size * 0.45f, t, size, font, col) else text(cx + 4, y + size * 0.45f, t, size, font, col)
                cx += cw
            }
            y += rowH
        }
        drawRow(header, head = true, shade = false)
        rows.forEachIndexed { i, r -> if (y + rowH > height - 56f) { newPage(); drawRow(header, true, false) }; drawRow(r, false, i % 2 == 1) }
        y += 6f
    }

    /** Horizontal bars from the cursor. */
    fun bars(x: Float, w: Float, data: List<Pair<String, Double>>, color: Rgb = BLUE, format: (Double) -> String = { it.toLong().toString() }) {
        val max = data.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: 1.0
        val labelW = w * 0.34f
        for ((label, v) in data) {
            ensure(16f)
            var t = label; while (t.isNotEmpty() && width(t, 8.5f, Font.REG) > labelW - 6) t = t.dropLast(1)
            textRight(x + labelW - 6, y + 2f, t, 8.5f)
            val bw = ((w - labelW - 50) * (v / max)).toFloat()
            if (bw > 0) rect(x + labelW, y + 1f, bw, 10f, fill = color)
            text(x + labelW + bw + 4, y + 2f, format(v), 8.5f, Font.BOLD)
            y += 15f
        }
        y += 4f
    }

    fun tiles(x: Float, w: Float, items: List<Pair<String, String>>, color: Rgb = BLUE) {
        val n = items.size.coerceAtLeast(1)
        val gap = 6f
        val tw = (w - gap * (n - 1)) / n
        ensure(52f)
        items.forEachIndexed { i, (value, label) ->
            val tx = x + i * (tw + gap)
            rect(tx, y, tw, 48f, fill = color)
            textCenter(tx + tw / 2, y + 8f, value, 15f, Font.BOLD, WHITE)
            textCenter(tx + tw / 2, y + 31f, label, 7.5f, Font.REG, WHITE)
        }
        y += 58f
    }

    fun heading(x: Float, w: Float, text: String) {
        ensure(40f)
        y += 6f
        text(x, y, text, 14f, Font.BOLD, BLUE)
        y += 20f
        line(x, y, x + w, y, GOLD, 1.2f)
        y += 8f
    }

    fun build(): ByteArray {
        val objs = mutableListOf<ByteArray>()
        fun add(s: String): Int { objs += s.toByteArray(Charsets.ISO_8859_1); return objs.size }
        fun addBytes(b: ByteArray): Int { objs += b; return objs.size }
        val catalogId = add("") ; val pagesId = add("")
        val fontIds = Font.values().map { add("<< /Type /Font /Subtype /Type1 /BaseFont /${it.ps} /Encoding /WinAnsiEncoding >>") }
        val imgIds = images.map { im ->
            val head = "<< /Type /XObject /Subtype /Image /Width ${im.w} /Height ${im.h} /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${im.jpeg.size} >>\nstream\n"
            addBytes(head.toByteArray(Charsets.ISO_8859_1) + im.jpeg + "\nendstream".toByteArray(Charsets.ISO_8859_1))
        }
        val fontRes = Font.values().mapIndexed { i, ft -> "/${ft.res} ${fontIds[i]} 0 R" }.joinToString(" ")
        val pageIds = pages.mapIndexed { pi, content ->
            val bytes = content.toString().toByteArray(Charsets.ISO_8859_1)
            val cId = addBytes("<< /Length ${bytes.size} >>\nstream\n".toByteArray(Charsets.ISO_8859_1) + bytes + "endstream".toByteArray(Charsets.ISO_8859_1))
            val xo = pageImages[pi].joinToString(" ") { "/Im$it ${imgIds[it - 1]} 0 R" }
            add("<< /Type /Page /Parent $pagesId 0 R /MediaBox [0 0 ${f(width)} ${f(height)}] /Resources << /Font << $fontRes >> /XObject << $xo >> >> /Contents $cId 0 R >>")
        }
        objs[catalogId - 1] = "<< /Type /Catalog /Pages $pagesId 0 R >>".toByteArray(Charsets.ISO_8859_1)
        objs[pagesId - 1] = "<< /Type /Pages /Kids [${pageIds.joinToString(" ") { "$it 0 R" }}] /Count ${pageIds.size} >>".toByteArray(Charsets.ISO_8859_1)
        val out = ByteArrayOutputStream()
        out.write("%PDF-1.4\n%âãÏÓ\n".toByteArray(Charsets.ISO_8859_1))
        val offsets = mutableListOf<Int>()
        objs.forEachIndexed { i, b ->
            offsets += out.size()
            out.write("${i + 1} 0 obj\n".toByteArray(Charsets.ISO_8859_1)); out.write(b); out.write("\nendobj\n".toByteArray(Charsets.ISO_8859_1))
        }
        val xref = out.size()
        val sb = StringBuilder("xref\n0 ${objs.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { sb.append("%010d 00000 n \n".format(it)) }
        sb.append("trailer\n<< /Size ${objs.size + 1} /Root $catalogId 0 R >>\nstartxref\n$xref\n%%EOF\n")
        out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
        return out.toByteArray()
    }

    companion object {
        val INK = Rgb("1F2937")
        val GREY = Rgb("6B7280")
        val BLUE = Rgb("0C5394")
        val GOLD = Rgb("D2AE6C")
        val WHITE = Rgb(255, 255, 255)
        val LIGHT = Rgb("EEF4FB")

        private val HELV = intArrayOf(278,278,355,556,556,889,667,191,333,333,389,584,278,333,278,278,556,556,556,556,556,556,556,556,556,556,278,278,584,584,584,556,
            1015,667,667,722,722,667,611,778,722,278,500,667,556,833,722,778,667,778,722,667,611,722,667,944,667,667,611,278,278,278,469,556,
            333,556,556,500,556,556,278,556,556,222,222,500,222,833,556,556,556,556,333,500,278,556,500,722,500,500,500,334,260,334,584)
        private val HELV_B = intArrayOf(278,333,474,556,556,889,722,238,333,333,389,584,278,333,278,278,556,556,556,556,556,556,556,556,556,556,333,333,584,584,584,611,
            975,722,722,722,722,667,611,778,722,278,556,722,611,833,722,778,667,778,722,667,611,722,667,944,667,667,611,333,278,333,584,556,
            333,556,611,556,611,556,333,611,611,278,278,556,278,889,611,611,611,611,389,556,333,611,556,778,556,556,500,389,280,389,584)

        /** Text width in points (Times is approximated from Helvetica). */
        fun width(s: String, size: Float, font: Font): Float {
            val t = clean(s)
            val table = if (font == Font.BOLD || font == Font.SERIF_BOLD || font == Font.SERIF_ITALIC) HELV_B else HELV
            var w = 0
            for (ch in t) w += if (ch.code in 32..126) table[ch.code - 32] else 556
            val k = if (font == Font.SERIF || font == Font.SERIF_BOLD || font == Font.SERIF_ITALIC) 0.92f else 1f
            return w * size / 1000f * k
        }

        fun clean(s: String): String = buildString {
            for (ch in s) when (ch) {
                '₹' -> append("Rs. ")
                '–', '—' -> append('-')
                '‘', '’' -> append('\'')
                '“', '”' -> append('"')
                '•', '·' -> append('·')
                '…' -> append("...")
                '\t' -> append(' ')
                else -> if (ch.code in 32..126 || ch.code in 160..255) append(ch) else if (ch.code >= 32) append('?')
            }
        }

        private fun escape(s: String) = clean(s).replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
    }
}
