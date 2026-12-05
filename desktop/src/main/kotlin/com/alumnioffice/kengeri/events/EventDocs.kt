package com.alumnioffice.kengeri.events

import com.alumnioffice.kengeri.data.*
import com.alumnioffice.kengeri.events.EventStats.Companion.pretty
import com.alumnioffice.kengeri.events.EventStats.Companion.rupees
import com.alumnioffice.kengeri.events.Pdf.Companion.BLUE
import com.alumnioffice.kengeri.events.Pdf.Companion.GOLD
import com.alumnioffice.kengeri.events.Pdf.Companion.GREY
import com.alumnioffice.kengeri.events.Pdf.Companion.INK
import com.alumnioffice.kengeri.events.Pdf.Companion.LIGHT
import com.alumnioffice.kengeri.events.Pdf.Companion.WHITE
import com.alumnioffice.kengeri.events.Pdf.Font

/** PDF tickets, certificates, brochures and reports, and Excel exports, for events. */
object EventDocs {

    fun whenText(e: AlumniEvent) = listOf(pretty(e.date), e.time).filter { it.isNotBlank() }.joinToString(", ")

    /* ---------------------------------------------------------------- ticket */

    fun ticket(e: AlumniEvent, r: EventItem, office: String): ByteArray = tickets(e, listOf(r), office)

    /** One A5 page per ticket. */
    fun tickets(e: AlumniEvent, regs: List<EventItem>, office: String): ByteArray {
        val p = Pdf(420f, 595f)
        regs.forEachIndexed { i, r -> if (i > 0) p.newPage(); ticketPage(p, e, r, office) }
        return p.build()
    }

    private fun ticketPage(p: Pdf, e: AlumniEvent, r: EventItem, office: String) {
        val w = p.width
        p.rect(0f, 0f, w, 110f, fill = BLUE)
        p.textCenter(w / 2, 22f, office.uppercase(), 9f, Font.BOLD, Pdf.Rgb("D2AE6C"))
        p.y = 42f
        p.para(30f, e.title, w - 60, 17f, Font.BOLD, WHITE, 1.2f, center = true)
        p.y = 128f
        p.textCenter(w / 2, p.y, "ENTRY TICKET", 10f, Font.BOLD, GOLD); p.y += 22f
        p.para(30f, r.title, w - 60, 18f, Font.BOLD, INK, 1.2f, center = true)
        p.y += 4f
        listOf(whenText(e), e.venue).filter { it.isNotBlank() }.forEach { p.textCenter(w / 2, p.y, it, 10.5f, Font.REG, GREY); p.y += 16f }
        val qs = 190f
        p.y += 8f
        p.rect((w - qs) / 2 - 10, p.y - 10, qs + 20, qs + 20, fill = WHITE, stroke = GOLD, lineWidth = 1.5f)
        p.qr(Qr.modules(Qr.ticketPayload(e.id, r.code)), (w - qs) / 2, p.y, qs)
        p.y += qs + 22f
        p.textCenter(w / 2, p.y, "Ticket code  ${r.code}", 14f, Font.BOLD, BLUE); p.y += 24f
        p.textCenter(w / 2, p.y, "Show this QR code at the registration desk.", 9.5f, Font.REG, GREY)
        p.line(30f, 560f, w - 30, 560f, GOLD, 1f)
        p.textCenter(w / 2, 568f, "Admit one · Please carry a photo ID", 8f, Font.REG, GREY)
    }

    /* ---------------------------------------------------------------- certificates */

    class CertPerson(val name: String, val role: String)   // role: "" for participants, else e.g. "Speaker", "Volunteer"

    fun certificates(e: AlumniEvent, people: List<CertPerson>, office: String, institution: String, signatory: String, designation: String): ByteArray {
        val p = Pdf(842f, 595f)
        people.forEachIndexed { i, person ->
            if (i > 0) p.newPage()
            val w = p.width; val h = p.height
            p.rect(18f, 18f, w - 36, h - 36, stroke = BLUE, lineWidth = 6f)
            p.rect(32f, 32f, w - 64, h - 64, stroke = GOLD, lineWidth = 1.5f)
            p.rect(32f, 32f, w - 64, 8f, fill = GOLD)
            p.textCenter(w / 2, 66f, institution.uppercase(), 13f, Font.SERIF_BOLD, BLUE)
            p.textCenter(w / 2, 86f, office, 11f, Font.SERIF, GREY)
            val appreciation = person.role.isNotBlank()
            p.textCenter(w / 2, 130f, if (appreciation) "CERTIFICATE OF APPRECIATION" else "CERTIFICATE OF PARTICIPATION", 28f, Font.SERIF_BOLD, BLUE)
            p.line(w / 2 - 120, 172f, w / 2 + 120, 172f, GOLD, 1.5f)
            p.textCenter(w / 2, 200f, "This is to certify that", 14f, Font.SERIF, INK)
            p.textCenter(w / 2, 232f, person.name, 30f, Font.SERIF_ITALIC, INK)
            p.line(w / 2 - 200, 272f, w / 2 + 200, 272f, GREY, 0.6f)
            val body = if (appreciation)
                "contributed as ${person.role.lowercase().let { if (it.first() in "aeiou") "an $it" else "a $it" }} to “${e.title}”" + datePlace(e) + ", organised by the $office. We thank you for your valuable support."
            else "participated in “${e.title}”" + datePlace(e) + ", organised by the $office."
            p.y = 292f
            p.para(120f, body, w - 240, 14f, Font.SERIF, INK, 1.45f, center = true)
            val sy = h - 120
            p.line(110f, sy, 300f, sy, INK, 0.8f)
            p.textCenter(205f, sy + 8, "Date", 11f, Font.SERIF_BOLD); p.textCenter(205f, sy - 22, pretty(e.date), 11f, Font.SERIF)
            p.line(w - 300, sy, w - 110, sy, INK, 0.8f)
            p.textCenter(w - 205, sy + 8, signatory.ifBlank { "Authorised signatory" }, 11f, Font.SERIF_BOLD)
            if (designation.isNotBlank()) p.textCenter(w - 205, sy + 24, designation, 10f, Font.SERIF, GREY)
        }
        return p.build()
    }

    private fun datePlace(e: AlumniEvent) = buildString {
        if (e.date.isNotBlank()) append(" held on ${pretty(e.date)}")
        if (e.venue.isNotBlank()) append(" at ${e.venue}")
    }

    /* ---------------------------------------------------------------- brochure */

    fun brochure(e: AlumniEvent, items: List<EventItem>, office: String, flyer: Pair<ByteArray, Pair<Int, Int>>?): ByteArray {
        val p = Pdf()
        val x = 48f; val w = p.width - 96
        p.rect(0f, 0f, p.width, 150f, fill = BLUE)
        p.text(x, 28f, office.uppercase(), 9.5f, Font.BOLD, GOLD)
        p.y = 52f
        p.para(x, e.title, w, 24f, Font.BOLD, WHITE, 1.15f)
        p.text(x, 122f, listOf(whenText(e), e.venue).filter { it.isNotBlank() }.joinToString("  ·  "), 11f, Font.REG, WHITE)
        p.y = 170f
        if (flyer != null) {
            val (bytes, wh) = flyer
            val dw = 200f; val dh = dw * wh.second / wh.first.coerceAtLeast(1)
            p.jpeg(bytes, wh.first, wh.second, p.width - x - dw, p.y, dw, dh.coerceAtMost(280f))
            p.y = 170f
            p.para(x, e.description.ifBlank { "Join us for ${e.title}." }, w - dw - 20, 11f)
            p.y = maxOf(p.y, 170f + dh.coerceAtMost(280f)) + 10f
        } else if (e.description.isNotBlank()) p.para(x, e.description, w, 11f)
        val sessions = items.filter { it.kind == K.SESSION }.sortedBy { it.sortOrder }
        if (sessions.isNotEmpty()) {
            p.heading(x, w, "Programme")
            p.table(x, w, listOf("Time", "Session", "Speaker / host"), sessions.map { s ->
                listOf(listOf(s.time, s.endTime).filter { it.isNotBlank() }.joinToString(" – "), s.title + (if (s.category.isNotBlank()) " (${s.category})" else ""), s.person)
            }, listOf(0.2f, 0.5f, 0.3f), 9.5f)
        }
        val speakers = items.filter { it.kind == K.SPEAKER && it.status != "Declined" }
        if (speakers.isNotEmpty()) {
            p.heading(x, w, "Speakers and guests")
            for (s in speakers) {
                p.ensure(40f)
                p.text(x, p.y, s.title, 11.5f, Font.BOLD, BLUE); p.y += 15f
                if (s.category.isNotBlank()) { p.text(x, p.y, s.category, 9.5f, Font.OBLIQUE, GREY); p.y += 13f }
                if (s.notes.isNotBlank()) p.para(x, s.notes.take(400), w, 9.5f)
                p.y += 6f
            }
        }
        val link = e.registrationLink
        p.ensure(150f)
        p.heading(x, w, "Register")
        val top = p.y
        if (link.isNotBlank()) {
            p.qr(Qr.modules(link), x, top, 100f)
            p.y = top + 10f
            p.para(x + 120, "Scan the QR code or open the link to register:", w - 120, 10.5f)
            p.para(x + 120, link, w - 120, 9.5f, Font.BOLD, BLUE)
            p.y = maxOf(p.y, top + 110f)
        } else p.para(x, "Contact the $office to register.", w, 10.5f)
        return p.build()
    }

    /* ---------------------------------------------------------------- event report */

    fun eventReportPdf(s: EventStats, office: String): ByteArray {
        val e = s.event
        val p = Pdf()
        val x = 48f; val w = p.width - 96
        p.rect(0f, 0f, p.width, 96f, fill = BLUE)
        p.text(x, 22f, office.uppercase(), 9f, Font.BOLD, GOLD)
        p.text(x, 40f, "Event report", 11f, Font.REG, WHITE)
        p.text(x, 58f, e.title, 18f, Font.BOLD, WHITE)
        p.y = 110f
        p.text(x, p.y, listOf(whenText(e), e.venue).filter { it.isNotBlank() }.joinToString("  ·  "), 10f, Font.REG, GREY); p.y += 22f

        p.heading(x, w, "Registrations and attendance")
        p.tiles(x, w, listOf("${s.active.size}" to "Registered", "${s.attended.size}" to "Attended", "%.0f%%".format(s.attendanceRate) to "Attendance rate",
            "${s.noShows}" to "No-shows", (if (s.capacity > 0) "${s.capacity}" else "-") to "Capacity"))
        if (s.byStatus.isNotEmpty()) { p.text(x, p.y, "By status", 10f, Font.BOLD); p.y += 16f; p.bars(x, w, s.byStatus.map { it.first to it.second.toDouble() }) }
        if (s.cumulative.size > 1) { p.text(x, p.y, "Registrations over time (cumulative)", 10f, Font.BOLD); p.y += 16f; p.bars(x, w, s.cumulative.takeLast(15).map { pretty(it.first) to it.second.toDouble() }) }
        if (s.byDept.isNotEmpty()) { p.text(x, p.y, "By department", 10f, Font.BOLD); p.y += 16f; p.bars(x, w, s.byDept.take(10).map { it.first to it.second.toDouble() }, GOLD) }
        if (s.bySource.isNotEmpty()) { p.text(x, p.y, "By source", 10f, Font.BOLD); p.y += 16f; p.bars(x, w, s.bySource.map { it.first to it.second.toDouble() }) }

        p.heading(x, w, "Finance")
        p.tiles(x, w, listOf(rupees(s.planned) to "Budget", rupees(s.spent) to "Spent", rupees(s.revenue) to "Revenue", rupees(s.net) to "Net"))
        if (s.byCategory.isNotEmpty()) p.table(x, w, listOf("Category", "Budget", "Spent", "Difference"), s.byCategory.map {
            listOf(it.first, rupees(it.second), rupees(it.third), rupees(it.second - it.third))
        } + listOf(listOf("Total", rupees(s.planned), rupees(s.spent), rupees(s.planned - s.spent))), listOf(0.4f, 0.2f, 0.2f, 0.2f), rightAlign = setOf(1, 2, 3))
        if (s.revenueSources.isNotEmpty()) p.table(x, w, listOf("Revenue source", "Amount"), s.revenueSources.map { listOf(it.first, rupees(it.second)) }, listOf(0.7f, 0.3f), rightAlign = setOf(1))
        if (s.sponsors.isNotEmpty()) p.table(x, w, listOf("Sponsor", "Type", "Committed", "Received", "Status"), s.sponsors.map {
            listOf(it.title, it.category, rupees(it.amount), rupees(it.amount2), it.status)
        }, listOf(0.32f, 0.2f, 0.16f, 0.16f, 0.16f), rightAlign = setOf(2, 3))

        p.heading(x, w, "Engagement and feedback")
        p.tiles(x, w, listOf("${s.alumniRegistered}" to "Alumni from database", "${s.speakers}" to "Speakers", "${s.volunteers}" to "Volunteers",
            "${s.messagesSent}" to "Messages sent", (if (s.rated.isEmpty()) "-" else "%.1f / 5".format(s.avgRating)) to "Avg. rating"), Pdf.Rgb("1E6B52"))
        if (s.rated.isNotEmpty()) p.bars(x, w, s.ratingDist.map { it.first to it.second.toDouble() }, GOLD)
        if (s.comments.isNotEmpty()) {
            p.text(x, p.y, "Comments", 10f, Font.BOLD); p.y += 16f
            s.comments.take(15).forEach { p.para(x + 8, "· $it", w - 8, 9.5f) }
        }
        p.heading(x, w, "Tasks")
        p.text(x, p.y, "${s.tasksDone} of ${s.tasks.size} tasks and checklist items done (${s.progress}%). ${s.overdue.size} overdue.", 10f); p.y += 18f

        if (s.attended.isNotEmpty()) {
            p.heading(x, w, "Attendees")
            p.table(x, w, listOf("Name", "Department", "Batch", "Check-in"), s.attended.sortedBy { it.title.lowercase() }.map {
                listOf(it.title, s.deptOf(it), s.batchOf(it), it.time)
            }, listOf(0.38f, 0.34f, 0.14f, 0.14f))
        }
        return p.build()
    }

    fun eventXlsx(s: EventStats, formFields: List<EventItem>): ByteArray {
        val e = s.event
        val custom = formFields.sortedBy { it.sortOrder }.map { it.title }
        fun items(kind: String) = s.items.filter { it.kind == kind }
        val sheets = mutableListOf(
            Xlsx.Sheet("Summary", listOf("Measure", "Value"), listOf(
                listOf("Event", e.title), listOf("Date", e.date), listOf("Time", e.time), listOf("Venue", e.venue),
                listOf("Registered", s.active.size), listOf("Attended", s.attended.size), listOf("Attendance rate %", Math.round(s.attendanceRate)),
                listOf("No-shows", s.noShows), listOf("Waitlisted", s.waitlisted), listOf("Cancelled", s.cancelled), listOf("Capacity", s.capacity),
                listOf("Budget (₹)", s.planned), listOf("Spent (₹)", s.spent), listOf("Unpaid bills (₹)", s.unpaid),
                listOf("Sponsorship committed (₹)", s.sponsorCommitted), listOf("Sponsorship received (₹)", s.sponsorReceived),
                listOf("Alumni contributions & income (₹)", s.otherIncome), listOf("Registration fees (₹)", s.fees),
                listOf("Endowment gifts, linked fund (₹)", s.fundRaised), listOf("Revenue (₹)", s.revenue), listOf("Net (₹)", s.net),
                listOf("Feedback responses", s.feedback.size), listOf("Average rating", if (s.rated.isEmpty()) null else Math.round(s.avgRating * 10) / 10.0),
                listOf("Tasks done", s.tasksDone), listOf("Tasks total", s.tasks.size), listOf("Messages sent", s.messagesSent),
            )),
            Xlsx.Sheet("Registrations", listOf("Name", "E-mail", "Phone", "Department", "Batch", "Status", "Source", "Registered on", "Check-in", "Ticket code", "Fee paid") + custom,
                s.regs.sortedBy { it.title.lowercase() }.map { r ->
                    listOf<Any?>(r.title, r.email, r.phone, s.deptOf(r), s.batchOf(r), r.status, r.category, r.date, r.time, r.code, r.amount.takeIf { it > 0 }) +
                        custom.map { r.flag("q:$it") }
                }),
            Xlsx.Sheet("Budget vs actual", listOf("Category", "Budget (₹)", "Spent (₹)", "Difference (₹)"), s.byCategory.map { listOf(it.first, it.second, it.third, it.second - it.third) }),
            Xlsx.Sheet("Expenses", listOf("Expense", "Category", "Amount (₹)", "Date", "Paid to", "Bill no.", "Status", "Notes"),
                s.expenses.map { listOf(it.title, it.category, it.amount, it.date, it.person, it.code, it.status, it.notes) }),
            Xlsx.Sheet("Sponsors", listOf("Sponsor", "Type", "Committed (₹)", "Received (₹)", "Contact", "E-mail", "Phone", "Status", "Notes"),
                s.sponsors.map { listOf(it.title, it.category, it.amount, it.amount2, it.person, it.email, it.phone, it.status, it.notes) }),
            Xlsx.Sheet("Income", listOf("From", "Type", "Amount (₹)", "Date", "Receipt", "Notes"),
                s.incomeItems.map { listOf(it.title, it.category, it.amount, it.date, it.code, it.notes) } +
                    s.fundGifts.map { listOf(it.donorName, "Endowment gift (${s.fund?.name ?: ""})", it.amount, it.date, it.reference, "") }),
            Xlsx.Sheet("Agenda", listOf("Start", "End", "Session", "Type", "Speaker / host", "Hall", "Details"),
                items(K.SESSION).sortedBy { it.sortOrder }.map { listOf(it.time, it.endTime, it.title, it.category, it.person, it.code, it.notes) }),
            Xlsx.Sheet("Tasks", listOf("Type", "Item", "Assigned to", "Deadline", "Priority / stage", "Status"),
                s.tasks.map { listOf(Kinds.spec(it.kind).singular, it.title, it.person, it.date, it.category, it.status) }),
            Xlsx.Sheet("Resources", listOf("Type", "Name", "Category", "Amount / qty", "Paid / cost", "Contact", "Phone", "Status", "Notes"),
                listOf(K.VENUE, K.VENDOR, K.SPEAKER, K.VOLUNTEER, K.EQUIPMENT, K.LOGISTICS).flatMap { k ->
                    items(k).map { listOf(Kinds.spec(k).singular, it.title, it.category, it.amount.takeIf { a -> a != 0.0 }, it.amount2.takeIf { a -> a != 0.0 }, it.person, it.phone, it.status, it.notes) }
                }),
            Xlsx.Sheet("Feedback", listOf("Respondent", "Type", "Rating", "Comments", "Date"),
                s.feedback.map { listOf(it.title, it.category, it.amount.takeIf { a -> a > 0 }, it.notes, it.date) }),
            Xlsx.Sheet("Messages sent", listOf("Date", "Channel", "Subject", "Audience", "Sent", "Failed"),
                s.messages.map { listOf(it.date, it.category, it.title, it.notes, it.amount, it.amount2) }),
        )
        return Xlsx.build(sheets)
    }

    /* ---------------------------------------------------------------- all events */

    fun dashboardPdf(o: EventsOverview, office: String, title: String): ByteArray {
        val p = Pdf()
        val x = 48f; val w = p.width - 96
        p.rect(0f, 0f, p.width, 90f, fill = BLUE)
        p.text(x, 22f, office.uppercase(), 9f, Font.BOLD, GOLD)
        p.text(x, 44f, title, 18f, Font.BOLD, WHITE)
        p.y = 108f
        p.tiles(x, w, listOf("${o.events}" to "Events", "${o.registrations}" to "Registrations", "${o.attended}" to "Attended",
            "%.0f%%".format(o.rate) to "Attendance rate", (if (o.avgRating > 0) "%.1f".format(o.avgRating) else "-") to "Avg. rating"))
        p.tiles(x, w, listOf(rupees(o.revenue) to "Revenue", rupees(o.spent) to "Spent", rupees(o.revenue - o.spent) to "Net",
            "${o.uniqueAttendees}" to "Unique attendees", "${o.repeatAttendees}" to "Repeat attendees"), Pdf.Rgb("1E6B52"))
        p.heading(x, w, "Events")
        p.table(x, w, listOf("Date", "Event", "Reg.", "Att.", "Rate", "Revenue", "Spent", "Rating"), o.stats.sortedByDescending { it.event.date }.map { s ->
            listOf(pretty(s.event.date), s.event.title, "${s.active.size}", "${s.attended.size}", "%.0f%%".format(s.attendanceRate),
                rupees(s.revenue), rupees(s.spent), if (s.rated.isEmpty()) "-" else "%.1f".format(s.avgRating))
        }, listOf(0.13f, 0.31f, 0.07f, 0.07f, 0.08f, 0.12f, 0.12f, 0.1f), 8.5f, setOf(2, 3, 4, 5, 6, 7))
        if (o.byMonth.isNotEmpty()) { p.heading(x, w, "Registrations by month"); p.bars(x, w, o.byMonth.map { it.first to it.second.toDouble() }) }
        if (o.attendedByDept.isNotEmpty()) { p.heading(x, w, "Attendance by department"); p.bars(x, w, o.attendedByDept.take(12).map { it.first to it.second.toDouble() }, GOLD) }
        return p.build()
    }

    fun dashboardXlsx(o: EventsOverview): ByteArray = Xlsx.build(listOf(
        Xlsx.Sheet("Events", listOf("Date", "Event", "Venue", "Registered", "Attended", "Attendance %", "No-shows", "Budget (₹)", "Spent (₹)", "Revenue (₹)", "Net (₹)",
            "Sponsorship received (₹)", "Feedback responses", "Average rating", "Tasks done %"),
            o.stats.sortedByDescending { it.event.date }.map { s ->
                listOf(s.event.date, s.event.title, s.event.venue, s.active.size, s.attended.size, Math.round(s.attendanceRate), s.noShows, s.planned, s.spent,
                    s.revenue, s.net, s.sponsorReceived, s.feedback.size, if (s.rated.isEmpty()) null else Math.round(s.avgRating * 10) / 10.0, s.progress)
            }),
        Xlsx.Sheet("By month", listOf("Month", "Registrations"), o.byMonth.map { listOf(it.first, it.second) }),
        Xlsx.Sheet("By department", listOf("Department", "Attended"), o.attendedByDept.map { listOf(it.first, it.second) }),
    ))
}
