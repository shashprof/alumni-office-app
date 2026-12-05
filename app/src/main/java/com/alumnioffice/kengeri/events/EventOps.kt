package com.alumnioffice.kengeri.events

import com.alumnioffice.kengeri.comms.EmailSender
import com.alumnioffice.kengeri.data.*
import com.alumnioffice.kengeri.events.EventStats.Companion.pretty
import com.alumnioffice.kengeri.util.Csv
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/* ------------------------------------------------------------------ templates */

class MsgTemplate(val name: String, val subject: String, val body: String)

object Templates {
    val INVITATION = MsgTemplate("Invitation", "Invitation: {event}",
        "Dear {name},\n\nThe {office} warmly invites you to {event}.\n\n📅 {date} {time}\n📍 {venue}\n\n{description}\n\nRegister here: {link}\n\nWe look forward to welcoming you back to campus.\n\nWarm regards,\n{office}")
    val ANNOUNCEMENT = MsgTemplate("Event announcement", "{event}: {date}",
        "Dear {name},\n\nWe are happy to announce {event}.\n\n📅 {date} {time}\n📍 {venue}\n\n{description}\n\nDetails and registration: {link}\n\nRegards,\n{office}")
    val CONFIRMATION = MsgTemplate("Registration confirmation", "You're registered: {event}",
        "Dear {name},\n\nThank you for registering for {event}.\n\n📅 {date} {time}\n📍 {venue}\n\nYour ticket code is {code}. Your QR ticket is attached; please show it at the registration desk.\n\nSee you there!\n{office}")
    val REMINDER = MsgTemplate("Reminder", "Reminder: {event} on {date}",
        "Dear {name},\n\nThis is a reminder that {event} is coming up.\n\n📅 {date} {time}\n📍 {venue}\nTicket code: {code}\n\nWe look forward to seeing you.\n{office}")
    val THANKS = MsgTemplate("Thank you", "Thank you for joining {event}",
        "Dear {name},\n\nThank you for being part of {event}. Your presence made the day special for our students and faculty.\n\nWe hope to see you again soon.\n\nWarm regards,\n{office}")
    val FOLLOW_UP = MsgTemplate("Post-event follow-up", "{event}: your feedback",
        "Dear {name},\n\nThank you for your interest in {event}. We would value your feedback, which helps us plan better events for our alumni.\n\nShare your feedback: {feedback}\n\nStay connected with your alma mater.\n{office}")
    val VOLUNTEER = MsgTemplate("Volunteer assignment", "Your volunteer role at {event}",
        "Dear {name},\n\nThank you for volunteering for {event} ({date}, {venue}).\n\nYour role: {role}\nShift: {shift}\nDuties: {duties}\n\nPlease reply if you have any questions.\n{office}")
    val CERTIFICATE = MsgTemplate("Certificate", "Your certificate: {event}",
        "Dear {name},\n\nThank you for being part of {event}. Your certificate is attached.\n\nWarm regards,\n{office}")
    val TASK = MsgTemplate("Task reminder", "Task due {date}: {task}",
        "Dear {name},\n\nA reminder that the task \"{task}\" for {event} is due on {date}.\n\nThank you,\n{office}")
    val CUSTOM = MsgTemplate("Custom message", "{event}", "Dear {name},\n\n\n\nRegards,\n{office}")
    val all = listOf(INVITATION, ANNOUNCEMENT, CONFIRMATION, REMINDER, THANKS, FOLLOW_UP, VOLUNTEER, CUSTOM)
}

class Recipient(val name: String, val email: String, val phone: String, val item: EventItem? = null, val extra: Map<String, String> = emptyMap())

object EventMessages {
    fun values(e: AlumniEvent, meta: EventItem?, office: String, r: Recipient?): Map<String, String> = mapOf(
        "name" to (r?.name?.ifBlank { "Alumnus" } ?: "Alumnus"),
        "event" to e.title, "date" to pretty(e.date), "time" to e.time, "venue" to e.venue,
        "link" to e.registrationLink.ifBlank { meta?.flag(Meta.FORM_URL) ?: "" },
        "feedback" to (meta?.flag(Meta.FEEDBACK_URL) ?: ""),
        "description" to e.description, "office" to office,
        "code" to (r?.item?.code ?: ""),
    ) + (r?.extra ?: emptyMap())

    /** Fills {placeholders}; a line whose only placeholders are all empty is dropped. */
    fun fill(template: String, v: Map<String, String>): String {
        val ph = Regex("\\{([a-z]+)\\}")
        return template.lines().mapNotNull { line ->
            val keys = ph.findAll(line).map { it.groupValues[1] }.filter { it in v }.toList()
            if (keys.isNotEmpty() && keys.all { v[it].isNullOrBlank() }) null
            else ph.replace(line) { m -> v[m.groupValues[1]] ?: m.value }.replace(Regex(" +$"), "")
        }.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
    }

    /** Calls an SMS or WhatsApp gateway URL template with {phone} and {message}. */
    suspend fun gateway(urlTemplate: String, phone: String, message: String): Boolean = withContext(Dispatchers.IO) {
        val enc = { s: String -> URLEncoder.encode(s, "UTF-8") }
        val url = urlTemplate.replace("{phone}", enc(normalisePhone(phone))).replace("{message}", enc(message))
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 20000; c.readTimeout = 30000
        try { c.responseCode in 200..299 } finally { c.disconnect() }
    }

    fun normalisePhone(raw: String): String {
        var d = raw.filter { it.isDigit() }
        if (d.startsWith("0") && d.length == 11) d = d.drop(1)
        if (d.length == 10) d = "91$d"
        return d
    }

    /** Sends one e-mail per recipient. [attach] gives an optional per-person file. Returns (sent, failed). */
    suspend fun email(s: Settings, list: List<Recipient>, subject: String, body: String, e: AlumniEvent, meta: EventItem?,
                      attach: (Recipient) -> File? = { null }, onSent: suspend (Recipient) -> Unit = {}, onProgress: (Int, Int) -> Unit = { _, _ -> }): Pair<Int, Int> {
        var ok = 0; var fail = 0
        val withMail = list.filter { it.email.contains('@') }
        withMail.forEachIndexed { i, r ->
            val v = values(e, meta, s.officeName, r)
            try { EmailSender.send(s, r.email, fill(subject, v), fill(body, v), attach(r)); ok++; onSent(r) } catch (x: Exception) { fail++ }
            onProgress(i + 1, withMail.size)
        }
        return ok to fail
    }

    fun log(e: AlumniEvent, channel: String, subject: String, audience: String, sent: Int, failed: Int) =
        EventItem(eventId = e.id, kind = K.MSG, title = subject, category = channel, notes = audience, amount = sent.toDouble(), amount2 = failed.toDouble(),
            date = LocalDate.now().toString(), time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")))
}

/* ------------------------------------------------------------------ registrations, import, check-in */

object EventOps {
    fun meta(eventId: String, items: List<EventItem>) = items.firstOrNull { it.kind == K.META } ?: EventItem(id = Meta.id(eventId), eventId = eventId, kind = K.META)

    fun newRegistration(e: AlumniEvent, existing: List<EventItem>, name: String, email: String, phone: String, source: String,
                        alumniId: String = "", answers: Map<String, String> = emptyMap(), waitlist: Boolean = false): EventItem {
        val codes = existing.filter { it.kind == K.REG }.map { it.code }.toSet()
        val r = EventItem(eventId = e.id, kind = K.REG, title = name.trim(), email = email.trim(), phone = phone.trim(), alumniId = alumniId,
            category = source, status = if (waitlist) RegStatus.WAITLISTED else RegStatus.REGISTERED, code = Qr.newCode(codes), date = LocalDate.now().toString())
        return if (answers.isEmpty()) r else r.withDataMap(answers)
    }

    /** Finds the database alumnus with this e-mail or phone. */
    fun matchAlumni(alumni: List<Alumni>, email: String, phone: String): Alumni? {
        val em = email.trim().lowercase(); val ph = phone.filter { it.isDigit() }.takeLast(10)
        return alumni.firstOrNull { !it.deleted && ((em.isNotBlank() && it.email.trim().lowercase() == em) || (ph.length == 10 && it.phone.filter { c -> c.isDigit() }.takeLast(10) == ph)) }
    }

    fun isDuplicate(regs: List<EventItem>, email: String, phone: String): Boolean {
        val em = email.trim().lowercase(); val ph = phone.filter { it.isDigit() }.takeLast(10)
        return regs.any { r -> r.kind == K.REG && ((em.isNotBlank() && r.email.lowercase() == em) || (ph.length == 10 && r.phone.filter { it.isDigit() }.takeLast(10) == ph)) }
    }

    suspend fun fetchText(url: String): String = withContext(Dispatchers.IO) {
        var u = url.trim()
        // A normal Google Sheets link becomes its CSV export.
        Regex("docs.google.com/spreadsheets/d/([A-Za-z0-9_-]+)").find(u)?.let { m ->
            if (!u.contains("output=csv") && !u.contains("format=csv")) {
                val gid = Regex("gid=(\\d+)").find(u)?.groupValues?.get(1)
                u = "https://docs.google.com/spreadsheets/d/${m.groupValues[1]}/export?format=csv" + (gid?.let { "&gid=$it" } ?: "")
            }
        }
        val c = URL(u).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = true; c.connectTimeout = 20000; c.readTimeout = 30000
        try {
            if (c.responseCode !in 200..299) throw IllegalStateException("The link answered ${c.responseCode}. Publish the response sheet as CSV (File › Share › Publish to web) or share it as \"Anyone with the link\".")
            val text = c.inputStream.bufferedReader().readText()
            if (text.trimStart().startsWith("<")) throw IllegalStateException("That link opened a web page, not CSV. In the response sheet use File › Share › Publish to web › CSV and paste that link.")
            text
        } finally { c.disconnect() }
    }

    private fun col(header: List<String>, vararg keys: String, not: List<String> = emptyList()): Int =
        header.indexOfFirst { h -> val l = h.lowercase(); keys.any { l.contains(it) } && not.none { l.contains(it) } }

    /** Turns Google Form (or any CSV) responses into registrations. Returns the new ones; duplicates are skipped. */
    fun registrationsFromCsv(csv: String, e: AlumniEvent, existing: List<EventItem>, alumni: List<Alumni>, source: String = "Google Form"): List<EventItem> {
        val rows = Csv.parse(StringReader(csv)).filter { r -> r.any { it.isNotBlank() } }
        if (rows.size < 2) return emptyList()
        val h = rows.first()
        val iName = col(h, "full name", "name", not = listOf("organisation", "organization", "company", "user"))
        val iMail = col(h, "e-mail", "email", "mail")
        val iPhone = col(h, "whatsapp", "mobile", "phone", "contact")
        val iBatch = col(h, "batch", "passing", "graduat")
        val iDept = col(h, "department", "programme", "program", "branch", "course")
        val iTime = col(h, "timestamp")
        val known = setOf(iName, iMail, iPhone, iBatch, iDept, iTime)
        val out = mutableListOf<EventItem>()
        val all = existing.toMutableList()
        for (r in rows.drop(1)) {
            fun v(i: Int) = if (i >= 0) r.getOrNull(i)?.trim() ?: "" else ""
            val name = v(iName); val mail = v(iMail); val phone = v(iPhone)
            if (name.isBlank() && mail.isBlank()) continue
            if (isDuplicate(all, mail, phone)) continue
            val a = matchAlumni(alumni, mail, phone)
            val answers = buildMap {
                if (v(iBatch).isNotBlank()) put("batch", v(iBatch).filter { it.isDigit() }.takeLast(4).ifBlank { v(iBatch) })
                if (v(iDept).isNotBlank()) put("department", v(iDept))
                h.forEachIndexed { i, q -> if (i !in known && q.isNotBlank() && v(i).isNotBlank()) put("q:$q", v(i)) }
            }
            var reg = newRegistration(e, all, name.ifBlank { a?.name ?: mail }, mail, phone, source, a?.id ?: "", answers)
            val ts = v(iTime)
            parseTimestamp(ts)?.let { reg = reg.copy(date = it) }
            out += reg; all += reg
        }
        return out
    }

    private fun parseTimestamp(ts: String): String? {
        if (ts.isBlank()) return null
        Regex("(\\d{4})-(\\d{2})-(\\d{2})").find(ts)?.let { return it.value }
        Regex("(\\d{1,2})/(\\d{1,2})/(\\d{4})").find(ts)?.let { m ->
            val (a, b, y) = m.destructured
            // Google Forms in India uses d/M/yyyy; US sheets use M/d/yyyy. Prefer d/M unless impossible.
            val (d, mo) = if (b.toInt() > 12) b to a else a to b
            return "%s-%02d-%02d".format(y, mo.toInt(), d.toInt())
        }
        return null
    }

    /** Feedback form responses (CSV) into feedback items; already imported rows are skipped. */
    fun feedbackFromCsv(csv: String, e: AlumniEvent, existing: List<EventItem>): List<EventItem> {
        val rows = Csv.parse(StringReader(csv)).filter { r -> r.any { it.isNotBlank() } }
        if (rows.size < 2) return emptyList()
        val h = rows.first()
        val iRate = col(h, "rating", "rate", "overall", "satisf")
        val iCom = col(h, "comment", "suggest", "feedback", "liked", "improve")
        val iName = col(h, "name", not = listOf("event"))
        val iTime = col(h, "timestamp")
        val seen = existing.filter { it.kind == K.FEEDBACK }.map { it.code }.toMutableSet()
        return rows.drop(1).mapNotNull { r ->
            fun v(i: Int) = if (i >= 0) r.getOrNull(i)?.trim() ?: "" else ""
            val key = "csv:" + r.joinToString("|").hashCode()
            if (key in seen) return@mapNotNull null
            seen += key
            val rating = v(iRate).firstOrNull { it.isDigit() }?.digitToInt()?.toDouble() ?: 0.0
            val comments = h.indices.filter { it != iRate && it != iName && it != iTime && it != iCom && h[it].isNotBlank() && v(it).isNotBlank() }
                .joinToString("\n") { "${h[it]}: ${v(it)}" }
            EventItem(eventId = e.id, kind = K.FEEDBACK, title = v(iName), amount = rating, code = key, category = "Alumni",
                notes = listOf(v(iCom), comments).filter { it.isNotBlank() }.joinToString("\n"), date = parseTimestamp(v(iTime)) ?: LocalDate.now().toString())
        }
    }

    /** Marks the registration with this ticket as attended. Returns it, or null if no ticket matches. */
    fun checkIn(regs: List<EventItem>, scanned: String): EventItem? {
        val code = Qr.codeFrom(scanned)
        val r = regs.firstOrNull { it.kind == K.REG && it.code.equals(code, true) } ?: return null
        return if (r.status == RegStatus.ATTENDED) r else r.copy(status = RegStatus.ATTENDED, time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")), updatedAt = now())
    }

    fun ticketFile(dir: File, e: AlumniEvent, r: EventItem, office: String): File =
        File(dir, "Ticket ${r.code} - ${safe(r.title)}.pdf").apply { writeBytes(EventDocs.ticket(e, r, office)) }

    fun certificateFile(dir: File, e: AlumniEvent, people: List<EventDocs.CertPerson>, s: Settings, name: String): File =
        File(dir, safe(name) + ".pdf").apply {
            writeBytes(EventDocs.certificates(e, people, s.officeName, s.institutionName, s.certSignatory, s.certDesignation))
        }

    fun safe(s: String) = s.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().take(80).ifBlank { "file" }
}

/* ------------------------------------------------------------------ automation */

object EventAutomation {
    /**
     * Daily (and on demand): imports Google Form responses, sends confirmations with QR tickets, reminders,
     * volunteer notifications and task reminders; after completed events, thank-you mails, certificates and follow-ups.
     * Each message is sent once (flags on the item). Returns a short summary, empty when nothing happened.
     */
    suspend fun run(db: AppDatabase, s: Settings, outDir: File, onlyEvent: String? = null): String {
        val notes = mutableListOf<String>()
        val today = LocalDate.now()
        val alumni = db.alumni().all()
        for (e in db.events().all().filter { !it.deleted && (onlyEvent == null || it.id == onlyEvent) }) {
            var items = db.eventItems().forEvent(e.id)
            val meta = items.firstOrNull { it.kind == K.META }
            if (meta?.flag(Meta.AUTO) == "off") continue
            val date = EventStats.parse(e.date)
            val past = date != null && date.isBefore(today)

            // Google Form responses
            val csvUrl = meta?.flag(Meta.RESPONSES_CSV) ?: ""
            if (s.autoFormSync && csvUrl.isNotBlank() && !past) {
                try {
                    val added = EventOps.registrationsFromCsv(EventOps.fetchText(csvUrl), e, items, alumni)
                    if (added.isNotEmpty()) { db.eventItems().upsertAll(added); notes += "${e.title}: ${added.size} new form registrations"; items = db.eventItems().forEvent(e.id) }
                } catch (x: Exception) { notes += "${e.title}: form import failed (${x.message})" }
            }
            if (!s.smtpConfigured) continue
            val regs = items.filter { it.kind == K.REG }

            suspend fun mailOnce(list: List<EventItem>, flag: String, t: MsgTemplate, label: String, extra: (EventItem) -> Map<String, String> = { emptyMap() },
                                 attach: (EventItem) -> File? = { null }, update: (EventItem) -> EventItem = { it }) {
                val todo = list.filter { it.email.contains('@') && it.flag(flag).isBlank() }
                if (todo.isEmpty()) return
                val (ok, fail) = EventMessages.email(s, todo.map { Recipient(it.title, it.email, it.phone, it, extra(it)) }, t.subject, t.body, e, meta,
                    attach = { r -> r.item?.let(attach) },
                    onSent = { r -> r.item?.let { db.eventItems().upsert(update(it.withData(flag to today.toString()))) } })
                if (ok + fail > 0) { db.eventItems().upsert(EventMessages.log(e, "E-mail (automatic)", label, "${todo.size} people", ok, fail)); notes += "${e.title}: $label sent to $ok" + if (fail > 0) " ($fail failed)" else "" }
            }

            if (!past && s.autoConfirm) mailOnce(regs.filter { it.status == RegStatus.REGISTERED || it.status == RegStatus.CONFIRMED }, "confirmSent", Templates.CONFIRMATION,
                "Registration confirmation", attach = { EventOps.ticketFile(outDir, e, it, s.officeName) },
                update = { if (it.status == RegStatus.REGISTERED) it.copy(status = RegStatus.CONFIRMED) else it })

            if (date != null && !past) {
                val days = java.time.temporal.ChronoUnit.DAYS.between(today, date).toInt()
                val wanted = s.reminderDays.split(',', ' ').mapNotNull { it.trim().toIntOrNull() }
                if (days in wanted) mailOnce(regs.filter { it.status in setOf(RegStatus.REGISTERED, RegStatus.CONFIRMED) }, "reminder$days", Templates.REMINDER, "Reminder ($days day${if (days == 1) "" else "s"} before)")
            }

            if (s.autoVolunteerNotify && !past) mailOnce(items.filter { it.kind == K.VOLUNTEER && it.status == "Assigned" }, "notified", Templates.VOLUNTEER, "Volunteer notification",
                extra = { v -> mapOf("role" to v.category, "duties" to v.notes, "shift" to listOf(pretty(v.date), listOf(v.time, v.endTime).filter { it.isNotBlank() }.joinToString("–")).filter { it.isNotBlank() }.joinToString(", ")) },
                update = { it.copy(status = "Notified") })

            if (s.autoTaskReminders) {
                val tomorrow = today.plusDays(1).toString()
                mailOnce(items.filter { it.kind == K.TASK && !Kinds.isDone(it) && it.date == tomorrow }, "dueReminder", Templates.TASK, "Task deadline reminder",
                    extra = { t -> mapOf("task" to t.title, "date" to pretty(t.date), "name" to t.person) })
            }

            val completed = meta?.flag(Meta.COMPLETED)?.isNotBlank() == true
            if (completed) {
                val attended = regs.filter { it.status == RegStatus.ATTENDED }
                if (s.autoThanks) mailOnce(attended, "thanksSent", Templates.THANKS, "Thank-you e-mail")
                if (s.autoCertificates) mailOnce(attended, "certSent", Templates.CERTIFICATE, "Participation certificate",
                    attach = { EventOps.certificateFile(outDir, e, listOf(EventDocs.CertPerson(it.title, "")), s, "Certificate - ${it.title}") })
                val done = EventStats.parse(meta?.flag(Meta.COMPLETED)) ?: date
                if (s.followUpDays > 0 && done != null && !today.isBefore(done.plusDays(s.followUpDays.toLong())))
                    mailOnce(regs.filter { it.status != RegStatus.CANCELLED }, "followupSent", Templates.FOLLOW_UP, "Follow-up / feedback request")
            }
        }
        s.lastEventAutomation = today.toString()
        return notes.joinToString("\n")
    }
}
