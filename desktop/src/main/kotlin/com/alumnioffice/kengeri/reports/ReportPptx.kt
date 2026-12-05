package com.alumnioffice.kengeri.reports

import com.alumnioffice.kengeri.data.*
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Builds a PowerPoint deck of activity reports on the office's slide template
 * (assets/slides_template.pptx: the uploaded design with its sample slides removed).
 * Slides are drawn with plain shapes, so they open the same in PowerPoint, Google Slides and Keynote.
 */
object ReportPptx {
    class Item(val report: ActivityReport, val photos: List<ReportDocx.Photo>)

    // Slide is 12,192,000 x 6,858,000 EMU (16:9)
    private const val W = 12_192_000L
    private const val BLUE = "0C5394"
    private const val GOLD = "D2AE6C"
    private const val INK = "1F2937"
    private const val GREY = "5B6573"
    private const val PALE = "EEF3F9"
    private const val HEAD = "Archivo Narrow"
    private const val BODY = "IBM Plex Sans Condensed"
    private const val LAYOUT_TITLE = "../slideLayouts/slideLayout1.xml"
    private const val LAYOUT_BODY = "../slideLayouts/slideLayout2.xml"

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    private fun clip(s: String, max: Int) = s.trim().let { if (it.length <= max) it else it.take(max - 1).trimEnd() + "…" }
    private fun num(s: String) = s.filter { it.isDigit() }.toIntOrNull() ?: 0

    private class Para(val text: String, val size: Int, val color: String = INK, val bold: Boolean = false,
                       val align: String = "l", val font: String = BODY, val bullet: Boolean = false, val spaceAfter: Int = 0)

    private class Slide(val layout: String) {
        val shapes = StringBuilder()
        val images = mutableListOf<ByteArray>()
        var nextId = 2
    }

    private fun Slide.text(x: Long, y: Long, w: Long, h: Long, paras: List<Para>, anchor: String = "t",
                           fill: String? = null, geom: String = "rect", inset: Long = 91440) {
        val id = nextId++
        val fillXml = if (fill != null) "<a:solidFill><a:srgbClr val=\"$fill\"/></a:solidFill>" else "<a:noFill/>"
        val ps = paras.joinToString("") { p ->
            val bu = if (p.bullet) "<a:pPr marL=\"285750\" indent=\"-285750\" algn=\"${p.align}\"><a:spcAft><a:spcPts val=\"${p.spaceAfter * 100}\"/></a:spcAft><a:buClr><a:srgbClr val=\"$GOLD\"/></a:buClr><a:buFont typeface=\"Arial\"/><a:buChar char=\"•\"/></a:pPr>"
            else "<a:pPr marL=\"0\" indent=\"0\" algn=\"${p.align}\"><a:spcAft><a:spcPts val=\"${p.spaceAfter * 100}\"/></a:spcAft><a:buNone/></a:pPr>"
            val rpr = "<a:rPr lang=\"en-IN\" sz=\"${p.size * 100}\" b=\"${if (p.bold) 1 else 0}\" dirty=\"0\"><a:solidFill><a:srgbClr val=\"${p.color}\"/></a:solidFill>" +
                "<a:latin typeface=\"${p.font}\"/><a:ea typeface=\"${p.font}\"/><a:cs typeface=\"${p.font}\"/><a:sym typeface=\"${p.font}\"/></a:rPr>"
            val runs = p.text.split("\n").joinToString("<a:br>$rpr</a:br>") { "<a:r>$rpr<a:t>${esc(it)}</a:t></a:r>" }
            "<a:p>$bu$runs<a:endParaRPr lang=\"en-IN\" sz=\"${p.size * 100}\" dirty=\"0\"/></a:p>"
        }
        val adj = if (geom == "roundRect") "<a:avLst><a:gd name=\"adj\" fmla=\"val 8000\"/></a:avLst>" else "<a:avLst/>"
        shapes.append(
            "<p:sp><p:nvSpPr><p:cNvPr id=\"$id\" name=\"Text $id\"/><p:cNvSpPr txBox=\"1\"/><p:nvPr/></p:nvSpPr>" +
                "<p:spPr><a:xfrm><a:off x=\"$x\" y=\"$y\"/><a:ext cx=\"$w\" cy=\"$h\"/></a:xfrm><a:prstGeom prst=\"$geom\">$adj</a:prstGeom>$fillXml<a:ln><a:noFill/></a:ln></p:spPr>" +
                "<p:txBody><a:bodyPr wrap=\"square\" lIns=\"$inset\" tIns=\"$inset\" rIns=\"$inset\" bIns=\"$inset\" anchor=\"$anchor\" rtlCol=\"0\"><a:normAutofit/></a:bodyPr><a:lstStyle/>$ps</p:txBody></p:sp>"
        )
    }

    private fun Slide.box(x: Long, y: Long, w: Long, h: Long, fill: String, geom: String = "rect") {
        val id = nextId++
        val adj = if (geom == "roundRect") "<a:avLst><a:gd name=\"adj\" fmla=\"val 12000\"/></a:avLst>" else "<a:avLst/>"
        shapes.append(
            "<p:sp><p:nvSpPr><p:cNvPr id=\"$id\" name=\"Shape $id\"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>" +
                "<p:spPr><a:xfrm><a:off x=\"$x\" y=\"$y\"/><a:ext cx=\"$w\" cy=\"$h\"/></a:xfrm><a:prstGeom prst=\"$geom\">$adj</a:prstGeom>" +
                "<a:solidFill><a:srgbClr val=\"$fill\"/></a:solidFill><a:ln><a:noFill/></a:ln></p:spPr></p:sp>"
        )
    }

    /** Photo cropped to fill the box (centre crop), with a thin gold frame. */
    private fun Slide.picture(p: ReportDocx.Photo, x: Long, y: Long, w: Long, h: Long) {
        images += p.bytes
        val rid = "rIdImg${images.size}"
        val id = nextId++
        val pw = p.widthPx.coerceAtLeast(1).toDouble(); val ph = p.heightPx.coerceAtLeast(1).toDouble()
        val boxR = w.toDouble() / h; val imgR = pw / ph
        var l = 0; var t = 0
        if (imgR > boxR) l = (((1 - boxR / imgR) / 2) * 100000).toInt() else t = (((1 - imgR / boxR) / 2) * 100000).toInt()
        shapes.append(
            "<p:pic><p:nvPicPr><p:cNvPr id=\"$id\" name=\"Photo $id\"/><p:cNvPicPr><a:picLocks noChangeAspect=\"1\"/></p:cNvPicPr><p:nvPr/></p:nvPicPr>" +
                "<p:blipFill><a:blip r:embed=\"$rid\"/><a:srcRect l=\"$l\" t=\"$t\" r=\"$l\" b=\"$t\"/><a:stretch><a:fillRect/></a:stretch></p:blipFill>" +
                "<p:spPr><a:xfrm><a:off x=\"$x\" y=\"$y\"/><a:ext cx=\"$w\" cy=\"$h\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom>" +
                "<a:ln w=\"19050\"><a:solidFill><a:srgbClr val=\"$GOLD\"/></a:solidFill></a:ln></p:spPr></p:pic>"
        )
    }

    private fun Slide.slideNumber() {
        val id = nextId++
        shapes.append(
            "<p:sp><p:nvSpPr><p:cNvPr id=\"$id\" name=\"Slide Number\"/><p:cNvSpPr txBox=\"1\"/><p:nvPr><p:ph idx=\"12\" type=\"sldNum\"/></p:nvPr></p:nvSpPr>" +
                "<p:spPr><a:xfrm><a:off x=\"11220400\" y=\"6408364\"/><a:ext cx=\"731700\" cy=\"401400\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></p:spPr>" +
                "<p:txBody><a:bodyPr anchor=\"ctr\"/><a:lstStyle/><a:p><a:pPr algn=\"r\"><a:buNone/></a:pPr><a:fld id=\"{00000000-1234-1234-1234-123412341234}\" type=\"slidenum\"><a:rPr lang=\"en-GB\"/><a:t>‹#›</a:t></a:fld><a:endParaRPr/></a:p></p:txBody></p:sp>"
        )
    }

    // ---------- slide kinds ----------

    private fun titleSlide(title: String, subtitle: String, line3: String): Slide = Slide(LAYOUT_TITLE).apply {
        val size = when { title.length > 90 -> 30; title.length > 55 -> 36; else -> 44 }
        text(700_000, 1_250_000, W - 1_400_000, 2_300_000, listOf(Para(clip(title, 140), size, BLUE, bold = true, align = "ctr", font = HEAD)), anchor = "b")
        box(W / 2 - 600_000, 3_650_000, 1_200_000, 45_720, GOLD)
        val paras = mutableListOf<Para>()
        if (subtitle.isNotBlank()) paras += Para(clip(subtitle, 160), 20, GREY, align = "ctr", spaceAfter = 6)
        if (line3.isNotBlank()) paras += Para(clip(line3, 120), 16, GOLD, bold = true, align = "ctr")
        if (paras.isNotEmpty()) text(700_000, 3_800_000, W - 1_400_000, 1_600_000, paras)
    }

    private fun Slide.heading(title: String, kicker: String = "") {
        if (kicker.isNotBlank()) text(415_600, 330_000, 9_500_000, 380_000, listOf(Para(clip(kicker, 90).uppercase(), 12, GOLD, bold = true, font = BODY)), inset = 45720)
        val size = if (title.length > 60) 24 else 32
        text(415_600, 640_000, 11_200_000, 700_000, listOf(Para(clip(title, 110), size, BLUE, bold = true, font = HEAD)), anchor = "ctr", inset = 45720)
        box(470_000, 1_370_000, 900_000, 38_100, GOLD)
    }

    /** Big-number cards in a row. */
    private fun Slide.statCards(stats: List<Pair<String, String>>, x: Long, y: Long, w: Long, h: Long) {
        if (stats.isEmpty()) return
        val gap = 180_000L
        val cw = minOf(2_700_000L, (w - gap * (stats.size - 1)) / stats.size)
        stats.forEachIndexed { i, (value, label) ->
            val cx = x + i * (cw + gap)
            box(cx, y, cw, h, BLUE, "roundRect")
            text(cx, y + 90_000, cw, h * 58 / 100, listOf(Para(clip(value, 14), if (value.length > 8) 24 else 36, "FFFFFF", bold = true, align = "ctr", font = HEAD)), anchor = "b")
            text(cx, y + h * 62 / 100, cw, h * 36 / 100, listOf(Para(clip(label, 40), 13, GOLD, bold = true, align = "ctr")), anchor = "t")
        }
    }

    /** Horizontal bar chart drawn with shapes (one hue, value labels at the bar end). */
    private fun Slide.bars(title: String, rows: List<Pair<String, Int>>, x: Long, y: Long, w: Long, h: Long) {
        val data = rows.filter { it.second > 0 }.take(8)
        if (data.isEmpty()) return
        box(x, y, w, h, PALE, "roundRect")
        text(x + 150_000, y + 80_000, w - 300_000, 420_000, listOf(Para(title, 15, BLUE, bold = true)), anchor = "ctr", inset = 45720)
        val top = y + 560_000; val avail = h - 680_000
        val rowH = minOf(560_000L, avail / data.size)
        val labelW = w * 36 / 100
        val barMax = w - labelW - 900_000
        val max = data.maxOf { it.second }.toDouble()
        data.forEachIndexed { i, (label, v) ->
            val ry = top + i * rowH
            text(x + 120_000, ry, labelW, rowH, listOf(Para(clip(label, 34), if (rowH < 380_000) 11 else 13, INK, align = "r")), anchor = "ctr", inset = 45720)
            val bw = maxOf(60_000L, (barMax * (v / max)).toLong())
            val bh = rowH * 58 / 100
            box(x + labelW + 220_000, ry + (rowH - bh) / 2, bw, bh, BLUE)
            text(x + labelW + 260_000 + bw, ry, 700_000, rowH, listOf(Para(v.toString(), 13, INK, bold = true)), anchor = "ctr", inset = 45720)
        }
    }

    private fun detailLines(r: ActivityReport): List<Para> {
        val pairs = listOf(
            "Type" to r.activityType, "Date" to r.dates, "Time" to r.time, "Venue" to r.venue,
            "Collaboration" to r.collaboration, "Participants" to r.participantType, "Organised by" to listOf(r.organiserName, r.organiserDesignation).filter { it.isNotBlank() }.joinToString(", "),
        ).filter { it.second.isNotBlank() }
        return pairs.map { (k, v) -> Para("$k:  ${clip(v, 120)}", 16, INK, bullet = true, spaceAfter = 6) }
    }

    private fun stats(r: ActivityReport, photos: Int): List<Pair<String, String>> {
        val att = r.attendance.sumOf { num(it.number) }
        val participants = num(r.participantCount).takeIf { it > 0 } ?: att
        val speakers = r.speakers.count { it.name.isNotBlank() }
        return listOfNotNull(
            participants.takeIf { it > 0 }?.let { it.toString() to "Participants" },
            speakers.takeIf { it > 0 }?.let { it.toString() to if (it == 1) "Speaker / guest" else "Speakers / guests" },
            r.attendance.count { it.category.isNotBlank() }.takeIf { it > 1 }?.let { it.toString() to "Participant groups" },
            photos.takeIf { it > 0 }?.let { it.toString() to if (it == 1) "Photograph" else "Photographs" },
        ).ifEmpty { listOf((r.dates.ifBlank { "—" }) to "Date") }
    }

    private fun glanceSlide(r: ActivityReport, photos: Int, kicker: String): Slide = Slide(LAYOUT_BODY).apply {
        heading(r.title.ifBlank { "Activity" }, kicker.ifBlank { "At a glance" })
        val s = stats(r, photos)
        statCards(s, 470_000, 1_600_000, 11_250_000, 1_250_000)
        val rows = r.attendance.filter { it.category.isNotBlank() && num(it.number) > 0 }.map { it.category to num(it.number) }
        val lines = detailLines(r)
        if (rows.isNotEmpty()) {
            text(470_000, 3_100_000, 5_400_000, 3_150_000, lines)
            bars("Attendance", rows, 6_100_000, 3_100_000, 5_620_000, 3_150_000)
        } else text(470_000, 3_100_000, 11_250_000, 3_150_000, lines)
        slideNumber()
    }

    private fun speakersSlide(r: ActivityReport): Slide? {
        val sp = r.speakers.filter { it.name.isNotBlank() }.take(4)
        if (sp.isEmpty()) return null
        return Slide(LAYOUT_BODY).apply {
            heading(if (sp.size == 1) "Speaker" else "Speakers & guests", r.title)
            val cols = sp.size
            val gap = 200_000L
            val cw = (11_250_000L - gap * (cols - 1)) / cols
            sp.forEachIndexed { i, s ->
                val x = 470_000 + i * (cw + gap)
                box(x, 1_750_000, cw, 4_200_000, PALE, "roundRect")
                box(x + cw / 2 - 450_000, 1_750_000, 900_000, 60_000, GOLD)
                val big = cols <= 2
                val paras = mutableListOf(Para(clip(s.name, 60), if (big) 28 else if (cols == 3) 22 else 19, BLUE, bold = true, align = "ctr", font = HEAD, spaceAfter = 6))
                listOf(s.position, s.organisation).filter { it.isNotBlank() }.forEach { paras += Para(clip(it, 90), if (big) 18 else 15, GREY, align = "ctr", spaceAfter = 2) }
                if (s.topic.isNotBlank()) { paras += Para(" ", 10); paras += Para("“${clip(s.topic, 160)}”", if (big) 20 else 16, INK, align = "ctr") }
                text(x + 80_000, 1_900_000, cw - 160_000, 3_900_000, paras, anchor = "ctr")
            }
            slideNumber()
        }
    }

    private fun bulletsOf(s: String, max: Int): List<String> {
        val parts = s.split(Regex("\\n+|(?<=[.;])\\s+(?=[A-Z0-9•\\-])")).map { it.trim().trimStart('•', '-', '*', '–').trim() }.filter { it.length > 2 }
        return parts.take(max)
    }

    private fun synopsisSlide(r: ActivityReport): Slide? {
        val hi = bulletsOf(r.highlights, 6); val tk = bulletsOf(r.takeaways, 6)
        val summary = r.summary.trim()
        if (hi.isEmpty() && tk.isEmpty() && summary.isEmpty()) return null
        return Slide(LAYOUT_BODY).apply {
            heading("Highlights & outcomes", r.title)
            val columns = listOfNotNull(
                hi.takeIf { it.isNotEmpty() }?.let { "Highlights" to it },
                tk.takeIf { it.isNotEmpty() }?.let { "Key takeaways" to it },
            ).ifEmpty { listOf("Summary" to bulletsOf(summary, 7)) }
            val gap = 300_000L
            val cw = (11_250_000L - gap * (columns.size - 1)) / columns.size
            columns.forEachIndexed { i, (title, items) ->
                val x = 470_000 + i * (cw + gap)
                val total = items.sumOf { it.length }
                val size = when { total > 900 -> 12; total > 600 -> 14; total > 350 -> 16; else -> 18 }
                text(x, 1_600_000, cw, 480_000, listOf(Para(title, 18, BLUE, bold = true, font = HEAD)), anchor = "ctr", inset = 45720)
                text(x, 2_100_000, cw, 4_100_000, items.map { Para(clip(it, 260), size, INK, bullet = true, spaceAfter = 8) })
            }
            slideNumber()
        }
    }

    private fun photoSlides(r: ActivityReport, photos: List<ReportDocx.Photo>): List<Slide> =
        photos.chunked(4).mapIndexed { page, group ->
            Slide(LAYOUT_BODY).apply {
                heading(if (photos.size > 4) "Moments from the event (${page + 1})" else "Moments from the event", r.title)
                val x0 = 470_000L; val y0 = 1_600_000L; val aw = 11_250_000L; val ah = 4_650_000L; val g = 160_000L
                when (group.size) {
                    1 -> picture(group[0], x0 + 1_400_000, y0, aw - 2_800_000, ah)
                    2 -> group.forEachIndexed { i, p -> picture(p, x0 + i * ((aw - g) / 2 + g), y0, (aw - g) / 2, ah) }
                    3 -> {
                        picture(group[0], x0, y0, aw * 58 / 100, ah)
                        val rx = x0 + aw * 58 / 100 + g; val rw = aw - aw * 58 / 100 - g
                        picture(group[1], rx, y0, rw, (ah - g) / 2)
                        picture(group[2], rx, y0 + (ah - g) / 2 + g, rw, (ah - g) / 2)
                    }
                    else -> group.forEachIndexed { i, p ->
                        val cw = (aw - g) / 2; val chh = (ah - g) / 2
                        picture(p, x0 + (i % 2) * (cw + g), y0 + (i / 2) * (chh + g), cw, chh)
                    }
                }
                slideNumber()
            }
        }

    private fun overviewSlide(items: List<Item>): Slide = Slide(LAYOUT_BODY).apply {
        heading("Alumni activities at a glance", "Overview")
        val participants = items.sumOf { (num(it.report.participantCount).takeIf { n -> n > 0 } ?: it.report.attendance.sumOf { a -> num(a.number) }) }
        val speakers = items.sumOf { it.report.speakers.count { s -> s.name.isNotBlank() } }
        val photos = items.sumOf { it.photos.size }
        statCards(listOfNotNull(
            items.size.toString() to if (items.size == 1) "Activity" else "Activities",
            participants.takeIf { it > 0 }?.let { it.toString() to "Participants" },
            speakers.takeIf { it > 0 }?.let { it.toString() to "Speakers / guests" },
            photos.takeIf { it > 0 }?.let { it.toString() to "Photographs" },
        ), 470_000, 1_600_000, 11_250_000, 1_250_000)
        val perActivity = items.map { it.report.title.ifBlank { "Activity" } to (num(it.report.participantCount).takeIf { n -> n > 0 } ?: it.report.attendance.sumOf { a -> num(a.number) }) }
        val byType = items.groupBy { it.report.activityType.ifBlank { "Other" } }.map { (k, v) -> k to v.size }.sortedByDescending { it.second }
        if (perActivity.any { it.second > 0 }) {
            bars("Participants per activity", perActivity.sortedByDescending { it.second }, 470_000, 3_100_000, 6_900_000, 3_150_000)
            text(7_600_000, 3_100_000, 4_120_000, 3_150_000,
                listOf(Para("Activities by type", 15, BLUE, bold = true, spaceAfter = 6)) + byType.take(7).map { (k, n) -> Para("${clip(k, 48)}:  $n", 14, INK, bullet = true, spaceAfter = 4) })
        } else {
            text(470_000, 3_100_000, 11_250_000, 3_150_000,
                listOf(Para("Activities by type", 15, BLUE, bold = true, spaceAfter = 6)) + byType.take(8).map { (k, n) -> Para("${clip(k, 60)}:  $n", 15, INK, bullet = true, spaceAfter = 4) })
        }
        slideNumber()
    }

    private fun agendaSlide(items: List<Item>): Slide = Slide(LAYOUT_BODY).apply {
        heading("Activities covered", "Contents")
        val list = items.take(14)
        val size = if (list.size > 8) 13 else 16
        val half = (list.size + 1) / 2
        val cols = if (list.size > 7) listOf(list.take(half), list.drop(half)) else listOf(list)
        val cw = if (cols.size == 2) 5_500_000L else 11_250_000L
        cols.forEachIndexed { c, col ->
            text(470_000 + c * (cw + 250_000), 1_650_000, cw, 4_600_000, col.map { it2 ->
                val r = it2.report
                Para(clip(r.title.ifBlank { "Activity" }, 70) + if (r.dates.isNotBlank()) "  ·  ${clip(r.dates, 30)}" else "", size, INK, bullet = true, spaceAfter = 6)
            })
        }
        slideNumber()
    }

    private fun closingSlide(office: String): Slide = Slide(LAYOUT_TITLE).apply {
        text(700_000, 1_700_000, W - 1_400_000, 1_700_000, listOf(Para("Thank you", 48, BLUE, bold = true, align = "ctr", font = HEAD)), anchor = "b")
        box(W / 2 - 600_000, 3_550_000, 1_200_000, 45_720, GOLD)
        if (office.isNotBlank()) text(700_000, 3_700_000, W - 1_400_000, 900_000, listOf(Para(office, 18, GREY, align = "ctr")))
    }

    /**
     * One report: title, at-a-glance, speakers, highlights, photos, thank-you.
     * Several reports: title, overview with statistics, contents, then the slides of each activity.
     */
    fun build(template: ByteArray, items: List<Item>, deckTitle: String, deckSubtitle: String, office: String, overview: Boolean = false): ByteArray {
        require(items.isNotEmpty()) { "No activities chosen" }
        val slides = mutableListOf<Slide>()
        if (items.size == 1 && !overview) {
            val r = items[0].report
            slides += titleSlide(r.title.ifBlank { deckTitle }, listOf(r.activityType, r.dates, r.venue).filter { it.isNotBlank() }.joinToString("  ·  "), r.department.ifBlank { office })
            slides += glanceSlide(r, items[0].photos.size, "At a glance")
            speakersSlide(r)?.let { slides += it }
            synopsisSlide(r)?.let { slides += it }
            slides += photoSlides(r, items[0].photos)
        } else {
            slides += titleSlide(deckTitle, deckSubtitle, office)
            slides += overviewSlide(items)
            slides += agendaSlide(items)
            items.forEachIndexed { i, it ->
                slides += glanceSlide(it.report, it.photos.size, "Activity ${i + 1} of ${items.size}")
                speakersSlide(it.report)?.let { s -> slides += s }
                synopsisSlide(it.report)?.let { s -> slides += s }
                slides += photoSlides(it.report, it.photos)
            }
        }
        slides += closingSlide(office)
        return assemble(template, slides)
    }

    private fun assemble(template: ByteArray, slides: List<Slide>): ByteArray {
        val parts = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(template)).use { z ->
            var e = z.nextEntry
            while (e != null) { if (!e.isDirectory) parts[e.name] = z.readBytes(); e = z.nextEntry }
        }
        var types = parts.getValue("[Content_Types].xml").decodeToString()
        var presRels = parts.getValue("ppt/_rels/presentation.xml.rels").decodeToString()
        var pres = parts.getValue("ppt/presentation.xml").decodeToString()
        if (!types.contains("Extension=\"jpeg\"")) types = types.replace("</Types>", "<Default Extension=\"jpeg\" ContentType=\"image/jpeg\"/></Types>")
        val ids = StringBuilder()
        var media = 0
        slides.forEachIndexed { i, s ->
            val n = i + 1
            val rels = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
            rels.append("<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout\" Target=\"${s.layout}\"/>")
            s.images.forEachIndexed { k, bytes ->
                media++
                parts["ppt/media/activity_photo$media.jpeg"] = bytes
                rels.append("<Relationship Id=\"rIdImg${k + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"../media/activity_photo$media.jpeg\"/>")
            }
            rels.append("</Relationships>")
            parts["ppt/slides/_rels/slide$n.xml.rels"] = rels.toString().toByteArray()
            parts["ppt/slides/slide$n.xml"] = (
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                    "<p:sld xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\">" +
                    "<p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>" +
                    "<p:grpSpPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"0\" cy=\"0\"/><a:chOff x=\"0\" y=\"0\"/><a:chExt cx=\"0\" cy=\"0\"/></a:xfrm></p:grpSpPr>" +
                    s.shapes + "</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>"
                ).toByteArray()
            types = types.replace("</Types>", "<Override PartName=\"/ppt/slides/slide$n.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slide+xml\"/></Types>")
            presRels = presRels.replace("</Relationships>", "<Relationship Id=\"rIdSlide$n\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide\" Target=\"slides/slide$n.xml\"/></Relationships>")
            ids.append("<p:sldId id=\"${255 + n}\" r:id=\"rIdSlide$n\"/>")
        }
        pres = pres.replace("<p:sldIdLst></p:sldIdLst>", "<p:sldIdLst>$ids</p:sldIdLst>")
        parts["[Content_Types].xml"] = types.toByteArray()
        parts["ppt/_rels/presentation.xml.rels"] = presRels.toByteArray()
        parts["ppt/presentation.xml"] = pres.toByteArray()
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            val order = parts.keys.sortedBy { if (it == "[Content_Types].xml") 0 else 1 }
            for (k in order) { z.putNextEntry(ZipEntry(k)); z.write(parts.getValue(k)); z.closeEntry() }
        }
        return out.toByteArray()
    }
}
