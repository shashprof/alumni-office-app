package com.alumnioffice.kengeri.reports

import com.alumnioffice.kengeri.data.ActivityReport
import com.alumnioffice.kengeri.data.AttendanceRow
import com.alumnioffice.kengeri.data.Speaker
import com.alumnioffice.kengeri.data.attendance
import com.alumnioffice.kengeri.data.speakers
import com.alumnioffice.kengeri.data.withAttendance
import com.alumnioffice.kengeri.data.withSpeakers
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Builds the activity report .docx from the office's own template (bundled as
 * report_template.docx: the original file with fill-in markers in place of the sample text),
 * and reads a report .docx in that format back into an [ActivityReport] for editing.
 * Pure JVM code, shared by the phone and Windows apps.
 */
object ReportDocx {

    class Photo(val bytes: ByteArray, val widthPx: Int, val heightPx: Int)

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    /** Escaped text; line breaks become Word line breaks inside the same run. */
    private fun text(s: String) = esc(s.trim()).replace("\r", "").replace("\n", "</w:t><w:br/><w:t xml:space=\"preserve\">")

    private fun block(doc: String, name: String): Triple<String, String, String> {
        val start = "<!--$name-->"; val end = "<!--/$name-->"
        val a = doc.indexOf(start); val b = doc.indexOf(end)
        return Triple(doc.substring(0, a), doc.substring(a + start.length, b), doc.substring(b + end.length))
    }

    fun build(template: ByteArray, r: ActivityReport, photos: List<Photo>): ByteArray {
        val parts = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(template)).use { z ->
            var e = z.nextEntry
            while (e != null) { if (!e.isDirectory) parts[e.name] = z.readBytes(); e = z.nextEntry }
        }
        var doc = parts.getValue("word/document.xml").decodeToString()

        val values = mapOf(
            "INSTITUTION" to r.institution, "SCHOOL" to r.school, "DEPARTMENT" to r.department,
            "TYPE" to r.activityType, "TITLE" to r.title, "DATES" to r.dates, "TIME" to r.time, "VENUE" to r.venue,
            "COLLAB" to r.collaboration, "PTYPE" to r.participantType, "PCOUNT" to r.participantCount,
            "HIGHLIGHTS" to r.highlights, "TAKEAWAYS" to r.takeaways, "SUMMARY" to r.summary, "FOLLOWUP" to r.followUp,
            "ORG_NAME" to r.organiserName, "ORG_DESIG" to r.organiserDesignation, "ATT_TITLE" to r.attendanceTitle,
        )

        // Speakers: one 4-row block per speaker
        val (s0, sBlock, s1) = block(doc, "SPEAKERS")
        val speakers = r.speakers.filter { it.name.isNotBlank() || it.topic.isNotBlank() }.ifEmpty { listOf(Speaker()) }
        doc = s0 + speakers.joinToString("") { sp ->
            sBlock.replace("{{S_NAME}}", text(sp.name)).replace("{{S_POS}}", text(sp.position))
                .replace("{{S_ORG}}", text(sp.organisation)).replace("{{S_TOPIC}}", text(sp.topic))
        } + s1

        // Attendance rows and total
        val (a0, aRow, a1) = block(doc, "ATT")
        val rows = r.attendance.filter { it.category.isNotBlank() || it.number.isNotBlank() }
        doc = a0 + rows.mapIndexed { i, row ->
            aRow.replace("{{A_NO}}", "${i + 1}").replace("{{A_CAT}}", text(row.category)).replace("{{A_NUM}}", text(row.number))
        }.joinToString("") + a1
        val total = rows.sumOf { it.number.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        doc = doc.replace("{{A_TOTAL}}", if (rows.isEmpty()) "" else total.toString())

        values.forEach { (k, v) -> doc = doc.replace("{{$k}}", text(v)) }

        // Photos
        var rels = parts.getValue("word/_rels/document.xml.rels").decodeToString()
        val photoXml = StringBuilder()
        photos.forEachIndexed { i, p ->
            val n = i + 1
            val rid = "rIdPhoto$n"
            parts["word/media/report_photo$n.jpeg"] = p.bytes
            rels = rels.replace("</Relationships>",
                "<Relationship Id=\"$rid\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"media/report_photo$n.jpeg\"/></Relationships>")
            photoXml.append(photoParagraph(rid, 9000 + n, p))
        }
        doc = doc.replace("<!--PHOTOS-->", photoXml.toString())

        parts["word/document.xml"] = doc.toByteArray()
        parts["word/_rels/document.xml.rels"] = rels.toByteArray()
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            // [Content_Types].xml must come first
            val order = parts.keys.sortedBy { if (it == "[Content_Types].xml") 0 else 1 }
            for (k in order) { z.putNextEntry(ZipEntry(k)); z.write(parts.getValue(k)); z.closeEntry() }
        }
        return out.toByteArray()
    }

    private fun photoParagraph(rid: String, id: Int, p: Photo): String {
        val maxW = 4_600_000L; val maxH = 3_500_000L          // EMU (about 12.8 × 9.7 cm)
        var w = maxW; var h = if (p.widthPx > 0) maxW * p.heightPx / p.widthPx else maxH
        if (h > maxH) { w = w * maxH / h; h = maxH }
        val a = "http://schemas.openxmlformats.org/drawingml/2006/main"
        val pic = "http://schemas.openxmlformats.org/drawingml/2006/picture"
        return "<w:p><w:pPr><w:spacing w:before=\"120\" w:after=\"120\"/><w:jc w:val=\"center\"/></w:pPr><w:r><w:drawing>" +
            "<wp:inline distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\"><wp:extent cx=\"$w\" cy=\"$h\"/>" +
            "<wp:docPr id=\"$id\" name=\"Activity photo $id\"/>" +
            "<wp:cNvGraphicFramePr><a:graphicFrameLocks xmlns:a=\"$a\" noChangeAspect=\"1\"/></wp:cNvGraphicFramePr>" +
            "<a:graphic xmlns:a=\"$a\"><a:graphicData uri=\"$pic\"><pic:pic xmlns:pic=\"$pic\">" +
            "<pic:nvPicPr><pic:cNvPr id=\"$id\" name=\"photo$id.jpeg\"/><pic:cNvPicPr/></pic:nvPicPr>" +
            "<pic:blipFill><a:blip r:embed=\"$rid\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>" +
            "<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"$w\" cy=\"$h\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr>" +
            "</pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>"
    }

    /** Width and height of a JPEG from its header (0,0 if unknown). */
    fun jpegSize(b: ByteArray): Pair<Int, Int> {
        var i = 2
        while (i + 9 < b.size) {
            if (b[i].toInt() and 0xFF != 0xFF) { i++; continue }
            val m = b[i + 1].toInt() and 0xFF
            val len = ((b[i + 2].toInt() and 0xFF) shl 8) or (b[i + 3].toInt() and 0xFF)
            if (m in 0xC0..0xCF && m != 0xC4 && m != 0xC8 && m != 0xCC) {
                val h = ((b[i + 5].toInt() and 0xFF) shl 8) or (b[i + 6].toInt() and 0xFF)
                val w = ((b[i + 7].toInt() and 0xFF) shl 8) or (b[i + 8].toInt() and 0xFF)
                return w to h
            }
            i += 2 + len
        }
        return 0 to 0
    }

    // ---------------- Reading a report back ----------------

    private val tblRe = Regex("<w:tbl>.*?</w:tbl>|<w:tbl .*?</w:tbl>", RegexOption.DOT_MATCHES_ALL)
    private val trRe = Regex("<w:tr[ >].*?</w:tr>", RegexOption.DOT_MATCHES_ALL)
    private val tcRe = Regex("<w:tc>.*?</w:tc>", RegexOption.DOT_MATCHES_ALL)
    private val pRe = Regex("<w:p[ >].*?</w:p>|<w:p/>", RegexOption.DOT_MATCHES_ALL)
    private val tokenRe = Regex("<w:t[^>]*>([^<]*)</w:t>|<w:br/>|<w:tab/>")

    private fun unesc(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")

    private fun paraText(p: String): String = tokenRe.findAll(p).joinToString("") { m ->
        when (m.value) { "<w:br/>" -> "\n"; "<w:tab/>" -> "\t"; else -> unesc(m.groupValues[1]) }
    }

    private fun cellText(tc: String) = pRe.findAll(tc).map { paraText(it.value) }.joinToString("\n").trim()

    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    /** Reads a report .docx in the office format. Returns the report and the photo images found in it. */
    fun parse(docx: ByteArray): Pair<ActivityReport, List<ByteArray>> {
        val parts = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(docx)).use { z ->
            var e = z.nextEntry
            while (e != null) { if (!e.isDirectory) parts[e.name] = z.readBytes(); e = z.nextEntry }
        }
        val doc = parts["word/document.xml"]?.decodeToString() ?: throw IllegalArgumentException("Not a Word .docx file")
        val body = doc.substringAfter("<w:body>")

        // Paragraphs outside tables
        val outside = tblRe.replace(body, "<w:p><w:t>\u0000TABLE</w:t></w:p>")
        val paras = pRe.findAll(outside).map { paraText(it.value).trim() }.toList()
        val heading = paras.filter { it.isNotEmpty() && it != "\u0000TABLE" }
        var r = ActivityReport(
            institution = heading.getOrElse(0) { "" },
            school = heading.getOrElse(1) { "" },
            department = heading.getOrElse(2) { "" }.takeUnless { norm(it) == "activityreport" } ?: "",
        )
        val attIdx = paras.indexOfFirst { norm(it).startsWith("attendancelistofparticipants") }
        if (attIdx >= 0) r = r.copy(attendanceTitle = paras.drop(attIdx + 1).firstOrNull { it.isNotEmpty() && it != "\u0000TABLE" } ?: "")

        val speakers = mutableListOf<Speaker>()
        val attendance = mutableListOf<AttendanceRow>()
        for (tbl in tblRe.findAll(body)) {
            for (tr in trRe.findAll(tbl.value)) {
                val cells = tcRe.findAll(tr.value).map { cellText(it.value) }.toList()
                if (cells.size == 2) {
                    val (label, v) = cells
                    when (norm(label)) {
                        "typeofactivity" -> r = r.copy(activityType = v)
                        "titleoftheactivity" -> r = r.copy(title = v)
                        "dates", "date" -> r = r.copy(dates = v)
                        "time" -> r = r.copy(time = v)
                        "venue" -> r = r.copy(venue = v)
                        "collaborationsponsorifany", "collaborationsponsor" -> r = r.copy(collaboration = v)
                        "name" -> speakers.add(Speaker(name = v))
                        "titleposition" -> if (speakers.isNotEmpty()) speakers[speakers.lastIndex] = speakers.last().copy(position = v)
                        "organization", "organisation" -> if (speakers.isNotEmpty()) speakers[speakers.lastIndex] = speakers.last().copy(organisation = v)
                        "titleofpresentation" -> if (speakers.isNotEmpty()) speakers[speakers.lastIndex] = speakers.last().copy(topic = v)
                        "typeofparticipants" -> r = r.copy(participantType = v)
                        "noofparticipants" -> r = r.copy(participantCount = v)
                        "highlightsoftheactivity" -> r = r.copy(highlights = v)
                        "keytakeaways" -> r = r.copy(takeaways = v)
                        "summaryoftheactivity" -> r = r.copy(summary = v)
                        "followupplan" -> r = r.copy(followUp = v)
                        "nameoftheorganiser", "nameoftheorganizer" -> r = r.copy(organiserName = v)
                        "designationtitle" -> r = r.copy(organiserDesignation = v)
                    }
                } else if (cells.size >= 3) {
                    val no = cells[0]; val cat = cells[1]; val num = cells.last()
                    if (no.any { it.isDigit() } && cat.isNotBlank()) attendance.add(AttendanceRow(cat, num))
                }
            }
        }
        r = r.withSpeakers(speakers).withAttendance(attendance)

        // Photos referenced from the document body (not the header logo)
        val rels = parts["word/_rels/document.xml.rels"]?.decodeToString() ?: ""
        val targets = Regex("<Relationship [^>]*Id=\"([^\"]+)\"[^>]*Target=\"(media/[^\"]+)\"").findAll(rels).associate { it.groupValues[1] to it.groupValues[2] } +
            Regex("<Relationship [^>]*Target=\"(media/[^\"]+)\"[^>]*Id=\"([^\"]+)\"").findAll(rels).associate { it.groupValues[2] to it.groupValues[1] }
        val photos = Regex("r:embed=\"([^\"]+)\"").findAll(body).mapNotNull { targets[it.groupValues[1]] }.distinct()
            .mapNotNull { parts["word/$it"] }.toList()
        return r to photos
    }
}
