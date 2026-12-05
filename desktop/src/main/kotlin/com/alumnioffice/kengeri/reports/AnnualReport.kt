package com.alumnioffice.kengeri.reports

import com.alumnioffice.kengeri.data.*
import com.alumnioffice.kengeri.ui.reports.reportMonth
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaBase64ImageSource
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaJsonOutputFormat
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/* ------------------------------------------------------------------ period */

enum class PeriodKind(val label: String, val startMonth: Int) {
    ACADEMIC("Academic year (June – May)", 6),
    FINANCIAL("Financial year (April – March)", 4),
    CALENDAR("Calendar year (January – December)", 1),
}

data class ReportPeriod(val kind: PeriodKind, val startYear: Int) {
    val from: YearMonth get() = YearMonth.of(startYear, kind.startMonth)
    val to: YearMonth get() = from.plusMonths(11)
    val label: String get() = if (kind == PeriodKind.CALENDAR) "$startYear" else "%d–%02d".format(startYear, (startYear + 1) % 100)
    val range: String get() = from.format(MY) + " – " + to.format(MY)
    fun contains(m: YearMonth) = !m.isBefore(from) && !m.isAfter(to)
    fun containsIso(date: String?): Boolean = date != null && date.length >= 7 && try { contains(YearMonth.parse(date.take(7))) } catch (e: Exception) { false }

    companion object {
        private val MY = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
        /** The period that contains [d]. */
        fun containing(kind: PeriodKind, d: LocalDate = LocalDate.now()) = ReportPeriod(kind, if (d.monthValue >= kind.startMonth) d.year else d.year - 1)
    }
}

/* ------------------------------------------------------------------ statistics */

class AnnualActivity(val report: ActivityReport, val month: YearMonth, val participants: Int, val photos: List<String>)

class AnnualStats(
    val period: ReportPeriod,
    val office: String,
    val institution: String,
    val totalAlumni: Int,
    val departments: List<Pair<String, Int>>,          // department -> alumni
    val batches: List<Pair<Int, Int>>,                  // graduation year -> alumni (top)
    val mentors: Int, val guestLecturers: Int, val placementHelpers: Int,
    val withEmail: Int, val withPhone: Int, val countries: Int, val cities: Int,
    val activities: List<AnnualActivity>,
    val byType: List<Pair<String, Int>>,
    val byMonth: List<Pair<YearMonth, Int>>,           // every month of the period
    val participants: Int, val speakers: Int, val photos: Int,
    val events: Int, val reunions: Int, val rsvps: Int, val attended: Int,
    val raised: Double, val gifts: Int, val donors: Int, val disbursed: Double, val payouts: Int,
    val funds: List<Triple<String, Double, Double>>,  // fund -> raised in period, disbursed in period
    val corpus: Double,
    val wishesEmail: Int, val wishesWhatsApp: Int,
    val jobs: Int, val internships: Int,
    val news: List<String>, val achievements: Int,
)

object AnnualReport {
    private fun num(s: String) = s.filter { it.isDigit() }.toIntOrNull() ?: 0
    fun participantsOf(r: ActivityReport) = num(r.participantCount).takeIf { it > 0 } ?: r.attendance.sumOf { num(it.number) }

    fun stats(
        period: ReportPeriod, office: String,
        departments: List<Department>, alumni: List<Alumni>, funds: List<EndowmentFund>,
        contributions: List<Contribution>, disbursements: List<Disbursement>,
        events: List<AlumniEvent>, rsvps: List<Rsvp>, opportunities: List<Opportunity>,
        news: List<NewsPost>, wishes: List<WishLog>, reports: List<ActivityReport>,
    ): AnnualStats {
        val al = alumni.filter { !it.deleted }
        val deptName = departments.associate { it.id to it.name }
        val ev = events.filter { !it.deleted }
        val evDate = ev.associate { it.id to it.date }
        val acts = reports.filter { !it.deleted }
            .map { r -> AnnualActivity(r, reportMonth(r, evDate[r.eventId]), participantsOf(r), r.photoList) }
            .filter { period.contains(it.month) }
            .sortedWith(compareBy<AnnualActivity> { it.month }.thenBy { num(it.report.dates.take(2)) })
        val evIn = ev.filter { period.containsIso(it.date) }
        val evIds = evIn.map { it.id }.toSet()
        val rs = rsvps.filter { !it.deleted && it.eventId in evIds }
        val c = contributions.filter { !it.deleted && period.containsIso(it.date) }
        val d = disbursements.filter { !it.deleted && period.containsIso(it.date) }
        val fl = funds.filter { !it.deleted }
        val allC = contributions.filter { !it.deleted }; val allD = disbursements.filter { !it.deleted }
        val periodEnd = period.to.atEndOfMonth().toString()
        val corpus = fl.sumOf { it.openingCorpus } + allC.filter { it.date <= periodEnd }.sumOf { it.amount } - allD.filter { it.date <= periodEnd }.sumOf { it.amount }
        val w = wishes.filter { !it.deleted && period.containsIso(it.date) }
        val ops = opportunities.filter { !it.deleted && (period.containsIso(it.lastDate) || period.contains(YearMonth.from(java.time.Instant.ofEpochMilli(it.updatedAt).atZone(java.time.ZoneId.systemDefault())))) }
        val nw = news.filter { !it.deleted && period.containsIso(it.date) }
        val months = (0 until 12).map { period.from.plusMonths(it.toLong()) }
        return AnnualStats(
            period = period, office = office,
            institution = acts.lastOrNull()?.report?.institution?.ifBlank { null } ?: reports.firstOrNull { it.institution.isNotBlank() }?.institution ?: "",
            totalAlumni = al.size,
            departments = al.groupBy { deptName[it.departmentId] ?: "Other" }.map { it.key to it.value.size }.sortedByDescending { it.second },
            batches = al.mapNotNull { it.batchYear }.groupingBy { it }.eachCount().toList().sortedByDescending { it.first }.take(10),
            mentors = al.count { it.willingToMentor }, guestLecturers = al.count { it.guestLecture }, placementHelpers = al.count { it.placementHelp },
            withEmail = al.count { it.email.isNotBlank() }, withPhone = al.count { it.phone.isNotBlank() },
            countries = al.map { it.country.trim().lowercase() }.filter { it.isNotEmpty() }.distinct().size,
            cities = al.map { it.city.trim().lowercase() }.filter { it.isNotEmpty() }.distinct().size,
            activities = acts,
            byType = acts.groupBy { it.report.activityType.ifBlank { "Other" } }.map { it.key to it.value.size }.sortedByDescending { it.second },
            byMonth = months.map { m -> m to acts.count { it.month == m } },
            participants = acts.sumOf { it.participants },
            speakers = acts.sumOf { a -> a.report.speakers.count { it.name.isNotBlank() } },
            photos = acts.sumOf { it.photos.size },
            events = evIn.size, reunions = evIn.count { it.isReunion },
            rsvps = rs.count { it.status != "INVITED" }, attended = rs.count { it.status == "ATTENDED" },
            raised = c.sumOf { it.amount }, gifts = c.size, donors = c.map { it.alumniId.ifBlank { it.donorName.trim().lowercase() } }.distinct().size,
            disbursed = d.sumOf { it.amount }, payouts = d.size,
            funds = fl.map { f -> Triple(f.name, c.filter { it.fundId == f.id }.sumOf { it.amount }, d.filter { it.fundId == f.id }.sumOf { it.amount }) }
                .filter { it.second > 0 || it.third > 0 }.sortedByDescending { it.second },
            corpus = corpus,
            wishesEmail = w.count { it.channel == "EMAIL" }, wishesWhatsApp = w.count { it.channel == "WHATSAPP" },
            jobs = ops.count { it.kind != "Internship" }, internships = ops.count { it.kind == "Internship" },
            news = nw.sortedBy { it.date }.map { it.title }, achievements = nw.count { it.category == "Achievement" },
        )
    }

    fun rupees(v: Double): String {
        val n = Math.round(v)
        val s = n.toString()
        if (s.length <= 3) return "₹$s"
        val last3 = s.takeLast(3); var rest = s.dropLast(3)
        val parts = mutableListOf<String>()
        while (rest.length > 2) { parts.add(0, rest.takeLast(2)); rest = rest.dropLast(2) }
        if (rest.isNotEmpty()) parts.add(0, rest)
        return "₹" + parts.joinToString(",") + "," + last3
    }

    /* ------------------------------------------------------------------ text */

    @Serializable data class ActivityText(val id: String = "", val description: String = "")
    @Serializable data class Caption(val photo: String = "", val caption: String = "")
    @Serializable
    data class Texts(
        val foreword: String = "",
        val executiveSummary: String = "",
        val alumniCommunity: String = "",
        val activitiesOverview: String = "",
        val activities: List<ActivityText> = emptyList(),
        val photoCaptions: List<Caption> = emptyList(),
        val endowment: String = "",
        val engagement: String = "",
        val lookingAhead: String = "",
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

    /** Plain, factual text used when no Claude API key is set (or the request fails). */
    private fun n(k: Int, one: String, many: String = one + "s") = "$k ${if (k == 1) one else many}"

    fun standardTexts(s: AnnualStats): Texts {
        val p = s.period
        val acts = s.activities
        val busiest = s.byMonth.maxByOrNull { it.second }?.takeIf { it.second > 0 }
        return Texts(
            foreword = "This report presents the work of the ${s.office} during ${p.range}. It brings together the activities organised with and for our alumni, the growth of the alumni community, and the support received through the endowment funds. We thank every alumna and alumnus, faculty member and student who made these programmes possible.",
            executiveSummary = buildString {
                append("During ${p.label}, the office organised ${acts.size} ${if (acts.size == 1) "activity" else "activities"}")
                if (s.participants > 0) append(" with ${n(s.participants, "participant")} in all")
                if (s.speakers > 0) append(", featuring ${n(s.speakers, "speaker or guest", "speakers and guests")}")
                append(". ")
                if (s.byType.isNotEmpty()) append("The programme included " + s.byType.joinToString(", ") { "${it.second} ${it.first.lowercase()}" } + ". ")
                if (busiest != null) append("${busiest.first.format(MONTH)} was the busiest month with ${busiest.second} ${if (busiest.second == 1) "activity" else "activities"}. ")
                if (s.raised > 0) append("Alumni and well-wishers contributed ${rupees(s.raised)} through ${n(s.gifts, "gift")} to the endowment funds. ")
                append("The alumni database now holds ${s.totalAlumni} records across ${s.departments.size} departments.")
            },
            alumniCommunity = "The alumni database holds ${s.totalAlumni} records" +
                (if (s.departments.isNotEmpty()) ", with the largest groups from " + s.departments.take(3).joinToString(", ") { "${it.first} (${it.second})" } else "") +
                ". ${s.mentors} alumni have volunteered as mentors, ${s.guestLecturers} are willing to give guest lectures and ${s.placementHelpers} have offered placement support. " +
                "Contact details are available for ${s.withEmail} alumni by e-mail and ${s.withPhone} by phone or WhatsApp.",
            activitiesOverview = if (acts.isEmpty()) "No activity reports were recorded for this period." else
                "The following ${acts.size} ${if (acts.size == 1) "activity was" else "activities were"} recorded in the activity reports for ${p.label}. Each entry summarises the event, its participants and its highlights.",
            activities = acts.map { a ->
                val r = a.report
                ActivityText(r.id, buildString {
                    append(listOf(r.activityType.ifBlank { "The activity" }, r.title.let { "“$it”" }).joinToString(" "))
                    append(" was held")
                    if (r.dates.isNotBlank()) append(" on ${r.dates}")
                    if (r.venue.isNotBlank()) append(" at ${r.venue}")
                    append(".")
                    if (a.participants > 0) append(" It brought together ${a.participants} participants" + (if (r.participantType.isNotBlank()) " (${r.participantType.lowercase()})" else "") + ".")
                    val sp = r.speakers.filter { it.name.isNotBlank() }
                    if (sp.isNotEmpty()) append(" The session featured " + sp.joinToString(", ") { listOf(it.name, it.position, it.organisation).filter { x -> x.isNotBlank() }.joinToString(", ") } + ".")
                    val sum = r.summary.ifBlank { r.highlights }.trim()
                    if (sum.isNotEmpty()) append(" " + sum.take(600))
                })
            },
            photoCaptions = acts.flatMap { a -> a.photos.map { Caption(it, a.report.title) } },
            endowment = if (s.raised <= 0 && s.disbursed <= 0) "No endowment transactions were recorded for this period." else
                "The endowment funds received ${rupees(s.raised)} from ${n(s.donors, "donor")} in ${n(s.gifts, "gift")}, and ${rupees(s.disbursed)} was disbursed in ${n(s.payouts, "payment")} to students and programmes. The combined corpus stood at ${rupees(s.corpus)} at the end of the period.",
            engagement = "Birthday greetings were sent to alumni ${s.wishesEmail} times by e-mail and ${s.wishesWhatsApp} times on WhatsApp. " +
                "${n(s.jobs, "job opening")} and ${n(s.internships, "internship")} were shared by alumni, and ${n(s.news.size, "news item")} ${if (s.news.size == 1) "was" else "were"} published" +
                (if (s.achievements > 0) ", including ${n(s.achievements, "alumni achievement")}" else "") + ".",
            lookingAhead = "In the coming year the office will continue to strengthen ties with alumni through department-level meets, mentoring and career programmes, and will invite alumni to support deserving students through the endowment funds.",
        )
    }

    /** Facts sent to Claude. Only totals and activity-report content: no alumni names, phone numbers, e-mails or donor names. */
    fun factsJson(s: AnnualStats): String = buildString {
        fun q(v: String) = Json.encodeToString(kotlinx.serialization.serializer<String>(), v)
        append("{")
        append("\"period\":${q(s.period.label + " (" + s.period.range + ")")},\"office\":${q(s.office)},\"institution\":${q(s.institution)},")
        append("\"alumni\":{\"total\":${s.totalAlumni},\"byDepartment\":{${s.departments.joinToString(",") { q(it.first) + ":" + it.second }}},")
        append("\"recentBatches\":{${s.batches.joinToString(",") { q(it.first.toString()) + ":" + it.second }}},")
        append("\"mentors\":${s.mentors},\"guestLecturers\":${s.guestLecturers},\"placementHelpers\":${s.placementHelpers},\"withEmail\":${s.withEmail},\"withPhone\":${s.withPhone},\"countries\":${s.countries},\"cities\":${s.cities}},")
        append("\"activitiesSummary\":{\"count\":${s.activities.size},\"participants\":${s.participants},\"speakers\":${s.speakers},\"photos\":${s.photos},")
        append("\"byType\":{${s.byType.joinToString(",") { q(it.first) + ":" + it.second }}},\"byMonth\":{${s.byMonth.joinToString(",") { q(it.first.format(MONTH)) + ":" + it.second }}}},")
        append("\"events\":{\"count\":${s.events},\"reunions\":${s.reunions},\"rsvps\":${s.rsvps},\"attended\":${s.attended}},")
        append("\"endowment\":{\"raisedInr\":${Math.round(s.raised)},\"gifts\":${s.gifts},\"donors\":${s.donors},\"disbursedInr\":${Math.round(s.disbursed)},\"payouts\":${s.payouts},\"corpusAtEndInr\":${Math.round(s.corpus)},")
        append("\"funds\":[${s.funds.joinToString(",") { "{\"name\":${q(it.first)},\"raisedInr\":${Math.round(it.second)},\"disbursedInr\":${Math.round(it.third)}}" }}]},")
        append("\"engagement\":{\"birthdayEmails\":${s.wishesEmail},\"birthdayWhatsApp\":${s.wishesWhatsApp},\"jobs\":${s.jobs},\"internships\":${s.internships},\"newsItems\":${s.news.size},\"achievements\":${s.achievements},\"newsTitles\":[${s.news.take(20).joinToString(",") { q(it) }}]},")
        append("\"activities\":[")
        append(s.activities.joinToString(",") { a ->
            val r = a.report
            "{\"id\":${q(r.id)},\"title\":${q(r.title)},\"type\":${q(r.activityType)},\"dates\":${q(r.dates)},\"month\":${q(a.month.format(MONTH))},\"venue\":${q(r.venue)}," +
                "\"collaboration\":${q(r.collaboration)},\"participantType\":${q(r.participantType)},\"participants\":${a.participants}," +
                "\"speakers\":[${r.speakers.filter { it.name.isNotBlank() }.joinToString(",") { q(listOf(it.name, it.position, it.organisation, it.topic).filter { x -> x.isNotBlank() }.joinToString(" | ")) }}]," +
                "\"highlights\":${q(r.highlights.take(1500))},\"takeaways\":${q(r.takeaways.take(1000))},\"summary\":${q(r.summary.take(2500))},\"followUp\":${q(r.followUp.take(600))}," +
                "\"photos\":[${a.photos.joinToString(",") { q(it) }}]}"
        })
        append("]}")
    }

    private fun schema(): BetaJsonOutputFormat.Schema {
        val str = mapOf("type" to "string")
        fun obj(props: Map<String, Any>) = mapOf("type" to "object", "properties" to props, "required" to props.keys.toList(), "additionalProperties" to false)
        val root = obj(linkedMapOf(
            "foreword" to str, "executiveSummary" to str, "alumniCommunity" to str, "activitiesOverview" to str,
            "activities" to mapOf("type" to "array", "items" to obj(linkedMapOf("id" to str, "description" to str))),
            "photoCaptions" to mapOf("type" to "array", "items" to obj(linkedMapOf("photo" to str, "caption" to str))),
            "endowment" to str, "engagement" to str, "lookingAhead" to str,
        ))
        val b = BetaJsonOutputFormat.Schema.builder()
        root.forEach { (k, v) -> b.putAdditionalProperty(k, JsonValue.from(v)) }
        return b.build()
    }

    private const val SYSTEM = """You write the Annual Alumni Report for a university alumni office in India. Write in clear, warm, formal Indian English suitable for the Vice Chancellor, faculty and alumni.
Use only the facts given in the JSON and what is visible in the photographs. Never invent numbers, names, dates or outcomes. If a figure is zero or missing, leave it out rather than drawing attention to it. Write amounts in rupees (₹) with Indian digit grouping (e.g. ₹1,25,000).
Section guidance:
- foreword: 1 short paragraph from the office, thanking alumni and setting the tone.
- executiveSummary: 2 paragraphs with the key numbers of the year.
- alumniCommunity: 1-2 paragraphs on the size and spread of the alumni community and the volunteers.
- activitiesOverview: 1 paragraph on the range and rhythm of activities through the year.
- activities: one entry per activity id given, 80-140 words each, describing what happened, who took part and why it mattered; draw on the report's highlights, takeaways and summary.
- photoCaptions: one entry for every photo file name given, a 10-20 word caption that matches what the photo actually shows and names the activity.
- endowment: 1 paragraph on giving and disbursement.
- engagement: 1 paragraph on birthday greetings, jobs shared and news.
- lookingAhead: 1 paragraph of plans grounded in the follow-up plans of the activities.
Separate paragraphs inside a field with a blank line. No markdown, no headings, no bullet characters."""

    /**
     * Asks Claude to write the narrative. Photos (downscaled) are sent so captions match what each picture shows.
     * Returns null text and a reason when Claude declines or the reply cannot be read.
     */
    fun claudeTexts(apiKey: String, s: AnnualStats, photo: (String) -> ByteArray?, onStep: (String) -> Unit): Pair<Texts?, String> {
        val client = AnthropicOkHttpClient.builder().apiKey(apiKey).build()
        try {
            val content = mutableListOf<BetaContentBlockParam>()
            content += BetaContentBlockParam.ofText("Facts for the report (JSON):\n" + factsJson(s))
            var sent = 0
            for (a in s.activities) for (name in a.photos) {
                if (sent >= 20) break
                val bytes = photo(name) ?: continue
                content += BetaContentBlockParam.ofText("Photo file \"$name\" from the activity \"${a.report.title}\":")
                content += BetaContentBlockParam.ofImage(BetaBase64ImageSource.builder()
                    .mediaType(BetaBase64ImageSource.MediaType.IMAGE_JPEG)
                    .data(Base64.getEncoder().encodeToString(bytes)).build())
                sent++
            }
            content += BetaContentBlockParam.ofText("Write the report text now. Give a description for every activity id and a caption for every photo file listed in the JSON.")
            onStep("Claude is writing the report (this can take a minute)…")
            val params = MessageCreateParams.builder()
                .model("claude-opus-5-5")
                .maxTokens(16000L)
                .system(SYSTEM)
                .addUserMessageOfContentBlockParams(content)
                .outputConfig(BetaOutputConfig.builder()
                    .effort(BetaOutputConfig.Effort.MEDIUM)
                    .format(BetaJsonOutputFormat.builder().schema(schema()).build())
                    .build())
                .fallbacksDefault()
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .build()
            val msg = client.beta().messages().create(params)
            val stop = msg.stopReason().orElse(null)
            if (stop == BetaStopReason.REFUSAL) return null to "Claude declined to write this report, so standard text was used."
            if (stop == BetaStopReason.MAX_TOKENS) return null to "Claude's reply was too long and got cut off, so standard text was used."
            val text = msg.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("")
            val t = json.decodeFromString(Texts.serializer(), text)
            return t to "Descriptions written by Claude."
        } finally {
            client.close()
        }
    }

    /** Fills gaps in Claude's text (a missing activity or caption) from the standard text. */
    fun merge(ai: Texts, std: Texts): Texts {
        val acts = std.activities.map { s -> ai.activities.firstOrNull { it.id == s.id && it.description.isNotBlank() } ?: s }
        val caps = std.photoCaptions.map { s -> ai.photoCaptions.firstOrNull { it.photo == s.photo && it.caption.isNotBlank() } ?: s }
        fun pick(a: String, b: String) = a.ifBlank { b }
        return Texts(pick(ai.foreword, std.foreword), pick(ai.executiveSummary, std.executiveSummary), pick(ai.alumniCommunity, std.alumniCommunity),
            pick(ai.activitiesOverview, std.activitiesOverview), acts, caps, pick(ai.endowment, std.endowment), pick(ai.engagement, std.engagement), pick(ai.lookingAhead, std.lookingAhead))
    }

    /* ------------------------------------------------------------------ Word document */

    private const val BLUE = "0C5394"
    private const val GOLD = "B8913F"
    private const val PALE = "EEF3F9"
    private const val FONT = "Times New Roman"
    private const val TEXT_W = 9360 // twips (6.5")

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    private fun rpr(size: Int, bold: Boolean = false, color: String? = null, italic: Boolean = false, shade: String? = null) =
        "<w:rPr><w:rFonts w:ascii=\"$FONT\" w:hAnsi=\"$FONT\" w:cs=\"$FONT\"/>" + (if (bold) "<w:b/>" else "") + (if (italic) "<w:i/>" else "") +
            (if (color != null) "<w:color w:val=\"$color\"/>" else "") + "<w:sz w:val=\"${size * 2}\"/><w:szCs w:val=\"${size * 2}\"/>" +
            (if (shade != null) "<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"$shade\"/>" else "") + "<w:lang w:val=\"en-IN\"/></w:rPr>"
    private fun run(text: String, size: Int = 12, bold: Boolean = false, color: String? = null, italic: Boolean = false) =
        "<w:r>${rpr(size, bold, color, italic)}<w:t xml:space=\"preserve\">${esc(text)}</w:t></w:r>"
    private fun para(runs: String, align: String = "both", after: Int = 160, before: Int = 0, keepNext: Boolean = false, pageBreakBefore: Boolean = false) =
        "<w:p><w:pPr>" + (if (keepNext) "<w:keepNext/>" else "") + (if (pageBreakBefore) "<w:pageBreakBefore/>" else "") +
            "<w:spacing w:before=\"$before\" w:after=\"$after\" w:line=\"276\" w:lineRule=\"auto\"/><w:jc w:val=\"$align\"/></w:pPr>$runs</w:p>"
    private fun paragraphs(text: String, size: Int = 12) = text.split(Regex("\\n\\s*\\n")).map { it.trim().replace(Regex("\\s*\\n\\s*"), " ") }
        .filter { it.isNotEmpty() }.joinToString("") { para(run(it, size)) }
    private fun heading(text: String, pageBreak: Boolean = false) =
        para(run(text, 16, bold = true, color = BLUE), align = "left", before = 240, after = 60, keepNext = true, pageBreakBefore = pageBreak) +
            "<w:p><w:pPr><w:pBdr><w:bottom w:val=\"single\" w:sz=\"12\" w:space=\"1\" w:color=\"$GOLD\"/></w:pBdr><w:spacing w:before=\"0\" w:after=\"160\"/><w:keepNext/></w:pPr></w:p>"
    private fun subheading(text: String) = para(run(text, 13, bold = true, color = BLUE), align = "left", before = 200, after = 60, keepNext = true)

    private fun cell(content: String, w: Int, fill: String? = null, align: String = "left", vAlign: String = "center") =
        "<w:tc><w:tcPr><w:tcW w:w=\"$w\" w:type=\"dxa\"/>" + (if (fill != null) "<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"$fill\"/>" else "") +
            "<w:vAlign w:val=\"$vAlign\"/></w:tcPr><w:p><w:pPr><w:spacing w:before=\"40\" w:after=\"40\"/><w:jc w:val=\"$align\"/></w:pPr>$content</w:p></w:tc>"

    private fun table(widths: List<Int>, rows: String, borders: Boolean = true): String {
        val b = if (borders) "<w:tblBorders>" + listOf("top", "left", "bottom", "right", "insideH", "insideV").joinToString("") { "<w:$it w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"BFC9D6\"/>" } + "</w:tblBorders>"
        else "<w:tblBorders>" + listOf("top", "left", "bottom", "right", "insideH", "insideV").joinToString("") { "<w:$it w:val=\"nil\"/>" } + "</w:tblBorders>"
        return "<w:tbl><w:tblPr><w:tblW w:w=\"${widths.sum()}\" w:type=\"dxa\"/><w:jc w:val=\"center\"/>$b<w:tblLayout w:type=\"fixed\"/><w:tblCellMar><w:left w:w=\"100\" w:type=\"dxa\"/><w:right w:w=\"100\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr>" +
            "<w:tblGrid>${widths.joinToString("") { "<w:gridCol w:w=\"$it\"/>" }}</w:tblGrid>$rows</w:tbl>" + para("", after = 120)
    }

    private fun dataTable(header: List<String>, rows: List<List<String>>, widths: List<Int>, rightAlignFrom: Int = 1): String {
        val head = "<w:tr><w:trPr><w:tblHeader/></w:trPr>" + header.mapIndexed { i, h -> cell(run(h, 11, bold = true, color = "FFFFFF"), widths[i], BLUE, if (i >= rightAlignFrom) "right" else "left") }.joinToString("") + "</w:tr>"
        val body = rows.mapIndexed { r, row ->
            "<w:tr>" + row.mapIndexed { i, v -> cell(run(v, 11), widths[i], if (r % 2 == 1) PALE else null, if (i >= rightAlignFrom) "right" else "left") }.joinToString("") + "</w:tr>"
        }.joinToString("")
        return table(widths, head + body)
    }

    /** Horizontal bar chart as a borderless table: label, shaded bar, value. */
    private fun barChart(title: String, data: List<Pair<String, Int>>): String {
        val rows = data.filter { it.second >= 0 }.take(14)
        if (rows.isEmpty() || rows.all { it.second == 0 }) return ""
        val max = rows.maxOf { it.second }.coerceAtLeast(1)
        val body = rows.joinToString("") { (label, v) ->
            val spaces = if (v == 0) 0 else maxOf(1, (v * 70.0 / max).toInt())
            val bar = if (spaces > 0) "<w:r>${rpr(9, shade = BLUE)}<w:t xml:space=\"preserve\">${" ".repeat(spaces)}</w:t></w:r>" else ""
            "<w:tr>" + cell(run(label, 10), 3000, align = "right") + cell(bar + run("  $v", 10, bold = true), 6360) + "</w:tr>"
        }
        return subheading(title) + table(listOf(3000, 6360), body, borders = false)
    }

    /** Key figures as shaded tiles, four to a row. */
    private fun tiles(items: List<Pair<String, String>>): String {
        if (items.isEmpty()) return ""
        val w = TEXT_W / 4
        val rows = items.chunked(4).joinToString("") { row ->
            "<w:tr><w:trPr><w:trHeight w:val=\"1100\"/></w:trPr>" + (row + List(4 - row.size) { "" to "" }).joinToString("") { (v, l) ->
                if (v.isEmpty()) cell("", w) else
                    "<w:tc><w:tcPr><w:tcW w:w=\"$w\" w:type=\"dxa\"/><w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"$BLUE\"/><w:vAlign w:val=\"center\"/></w:tcPr>" +
                        "<w:p><w:pPr><w:spacing w:before=\"60\" w:after=\"0\"/><w:jc w:val=\"center\"/></w:pPr>${run(v, 20, bold = true, color = "FFFFFF")}</w:p>" +
                        "<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"60\"/><w:jc w:val=\"center\"/></w:pPr>${run(l, 10, bold = true, color = "F3D9A4")}</w:p></w:tc>"
            } + "</w:tr>"
        }
        val tbl = "<w:tbl><w:tblPr><w:tblW w:w=\"$TEXT_W\" w:type=\"dxa\"/><w:jc w:val=\"center\"/><w:tblBorders>" +
            listOf("top", "left", "bottom", "right", "insideH", "insideV").joinToString("") { "<w:$it w:val=\"single\" w:sz=\"24\" w:space=\"0\" w:color=\"FFFFFF\"/>" } +
            "</w:tblBorders><w:tblLayout w:type=\"fixed\"/></w:tblPr><w:tblGrid>${List(4) { "<w:gridCol w:w=\"$w\"/>" }.joinToString("")}</w:tblGrid>$rows</w:tbl>"
        return tbl + para("", after = 120)
    }

    private class Media { val files = mutableListOf<ByteArray>() }

    private fun image(m: Media, p: ReportDocx.Photo, maxW: Long, maxH: Long): String {
        m.files += p.bytes
        val n = m.files.size
        val pw = p.widthPx.coerceAtLeast(1).toDouble(); val ph = p.heightPx.coerceAtLeast(1).toDouble()
        val scale = minOf(maxW / pw, maxH / ph)
        val cx = (pw * scale).toLong(); val cy = (ph * scale).toLong()
        val id = 7000 + n
        return "<w:r><w:drawing><wp:inline distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\"><wp:extent cx=\"$cx\" cy=\"$cy\"/><wp:docPr id=\"$id\" name=\"Photo $n\"/>" +
            "<wp:cNvGraphicFramePr><a:graphicFrameLocks xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" noChangeAspect=\"1\"/></wp:cNvGraphicFramePr>" +
            "<a:graphic xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/picture\">" +
            "<pic:pic xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\"><pic:nvPicPr><pic:cNvPr id=\"$id\" name=\"annual_photo$n.jpeg\"/><pic:cNvPicPr/></pic:nvPicPr>" +
            "<pic:blipFill><a:blip r:embed=\"rIdAnnual$n\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>" +
            "<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"$cx\" cy=\"$cy\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr></pic:pic>" +
            "</a:graphicData></a:graphic></wp:inline></w:drawing></w:r>"
    }

    /** Two photos side by side (or one centred), each with its caption underneath. */
    private fun photoRow(m: Media, items: List<Pair<ReportDocx.Photo, String>>): String {
        if (items.isEmpty()) return ""
        if (items.size == 1) {
            val (p, cap) = items[0]
            return para(image(m, p, 4_800_000, 3_400_000), align = "center", after = 40, keepNext = true) +
                para(run(cap, 10, italic = true, color = "4B5563"), align = "center", after = 200)
        }
        val w = TEXT_W / 2
        val cells = items.take(2).joinToString("") { (p, cap) ->
            "<w:tc><w:tcPr><w:tcW w:w=\"$w\" w:type=\"dxa\"/><w:vAlign w:val=\"top\"/></w:tcPr>" +
                "<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"40\"/><w:jc w:val=\"center\"/></w:pPr>${image(m, p, 2_800_000, 2_100_000)}</w:p>" +
                "<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"120\"/><w:jc w:val=\"center\"/></w:pPr>${run(cap, 10, italic = true, color = "4B5563")}</w:p></w:tc>"
        }
        return table(listOf(w, w), "<w:tr><w:trPr><w:cantSplit/></w:trPr>$cells</w:tr>", borders = false)
    }

    fun buildDocx(template: ByteArray, s: AnnualStats, t: Texts, photo: (String) -> ReportDocx.Photo?, aiNote: String): ByteArray {
        val parts = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(template)).use { z ->
            var e = z.nextEntry
            while (e != null) { if (!e.isDirectory) parts[e.name] = z.readBytes(); e = z.nextEntry }
        }
        val doc0 = parts.getValue("word/document.xml").decodeToString()
        val head = doc0.substring(0, doc0.indexOf("<w:body>") + "<w:body>".length)
        val sect = Regex("<w:sectPr[\\s\\S]*?</w:sectPr>").findAll(doc0).last().value
        val m = Media()
        val caption = t.photoCaptions.associate { it.photo to it.caption }
        val body = StringBuilder()
        val p = s.period

        // Cover
        body.append(para("", after = 600))
        if (s.institution.isNotBlank()) body.append(para(run(s.institution, 16, bold = true), align = "center", after = 60))
        body.append(para(run(s.office, 14, bold = true, color = GOLD), align = "center", after = 600))
        body.append(para(run("Annual Alumni Report", 30, bold = true, color = BLUE), align = "center", after = 120))
        body.append(para(run(p.label, 24, bold = true, color = BLUE), align = "center", after = 120))
        body.append(para(run(p.range, 13, color = "4B5563"), align = "center", after = 600))
        val coverPhoto = s.activities.flatMap { it.photos }.firstNotNullOfOrNull { photo(it) }
        if (coverPhoto != null) body.append(para(image(m, coverPhoto, 5_200_000, 3_000_000), align = "center", after = 300))
        body.append(tiles(listOfNotNull(
            "${s.activities.size}" to "Activities",
            (if (s.participants > 0) "${s.participants}" to "Participants" else null),
            "${s.totalAlumni}" to "Alumni records",
            (if (s.raised > 0) rupees(s.raised) to "Raised for endowments" else null),
        )))
        body.append(para(run("Prepared ${LocalDate.now().format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH))}. $aiNote", 9, italic = true, color = "6B7280"), align = "center"))

        // Foreword and summary
        body.append(heading("Foreword", pageBreak = true)); body.append(paragraphs(t.foreword))
        body.append(heading("The year at a glance")); body.append(paragraphs(t.executiveSummary))
        body.append(tiles(listOfNotNull(
            "${s.activities.size}" to "Activities", "${s.participants}" to "Participants", "${s.speakers}" to "Speakers & guests", "${s.photos}" to "Photographs",
            "${s.events}" to "Events listed", "${s.rsvps}" to "RSVPs", rupees(s.raised) to "Contributions", rupees(s.disbursed) to "Disbursed",
        )))
        body.append(barChart("Activities by month", s.byMonth.map { it.first.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)) to it.second }))
        if (s.byType.isNotEmpty()) body.append(barChart("Activities by type", s.byType))

        // Alumni
        body.append(heading("Our alumni community", pageBreak = true)); body.append(paragraphs(t.alumniCommunity))
        body.append(tiles(listOf("${s.totalAlumni}" to "Alumni records", "${s.departments.size}" to "Departments", "${s.mentors}" to "Mentors", "${s.guestLecturers}" to "Guest lecturers")))
        if (s.departments.isNotEmpty()) {
            body.append(subheading("Alumni by department"))
            val total = s.totalAlumni.coerceAtLeast(1)
            body.append(dataTable(listOf("Department", "Alumni", "Share"), s.departments.map { listOf(it.first, "${it.second}", "${Math.round(it.second * 100.0 / total)}%") }, listOf(6160, 1600, 1600)))
        }
        if (s.batches.isNotEmpty()) body.append(barChart("Alumni by graduating batch (latest ten)", s.batches.map { "Batch ${it.first}" to it.second }))

        // Activities
        body.append(heading("Activities and events", pageBreak = true)); body.append(paragraphs(t.activitiesOverview))
        if (s.activities.isNotEmpty()) {
            body.append(dataTable(listOf("Date", "Activity", "Type", "Participants"),
                s.activities.map { listOf(it.report.dates.ifBlank { it.month.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)) }, it.report.title, it.report.activityType, if (it.participants > 0) "${it.participants}" else "–") },
                listOf(1800, 4160, 2000, 1400), rightAlignFrom = 3))
            val desc = t.activities.associate { it.id to it.description }
            s.activities.forEachIndexed { i, a ->
                val r = a.report
                body.append(subheading("${i + 1}. ${r.title.ifBlank { "Activity" }}"))
                val meta = listOf(r.activityType, r.dates, r.venue, if (a.participants > 0) "${a.participants} participants" else "").filter { it.isNotBlank() }.joinToString("  ·  ")
                if (meta.isNotBlank()) body.append(para(run(meta, 10, bold = true, color = GOLD), align = "left", after = 80))
                body.append(paragraphs(desc[r.id].orEmpty()))
                val pics = a.photos.take(4).mapNotNull { n -> photo(n)?.let { it to (caption[n] ?: r.title) } }
                pics.chunked(2).forEach { body.append(photoRow(m, it)) }
            }
        }

        // Endowment
        body.append(heading("Endowment and giving", pageBreak = true)); body.append(paragraphs(t.endowment))
        body.append(tiles(listOf(rupees(s.raised) to "Raised", "${s.donors}" to "Donors", rupees(s.disbursed) to "Disbursed", rupees(s.corpus) to "Corpus at year end")))
        if (s.funds.isNotEmpty()) {
            body.append(subheading("Fund-wise summary"))
            body.append(dataTable(listOf("Fund", "Raised", "Disbursed"), s.funds.map { listOf(it.first, rupees(it.second), rupees(it.third)) } +
                listOf(listOf("Total", rupees(s.raised), rupees(s.disbursed))), listOf(5360, 2000, 2000)))
        }

        // Engagement
        body.append(heading("Staying connected")); body.append(paragraphs(t.engagement))
        body.append(dataTable(listOf("Engagement", "Count"), listOf(
            listOf("Birthday greetings by e-mail", "${s.wishesEmail}"), listOf("Birthday greetings on WhatsApp", "${s.wishesWhatsApp}"),
            listOf("Job openings shared", "${s.jobs}"), listOf("Internships shared", "${s.internships}"),
            listOf("News items published", "${s.news.size}"), listOf("Alumni achievements featured", "${s.achievements}"),
            listOf("Alumni volunteering as mentors", "${s.mentors}"), listOf("Alumni offering placement help", "${s.placementHelpers}"),
        ), listOf(7360, 2000)))
        if (s.news.isNotEmpty()) {
            body.append(subheading("News and achievements"))
            s.news.take(15).forEach { body.append(para(run("•  $it", 11), align = "left", after = 40)) }
        }

        // Ahead
        body.append(heading("Looking ahead")); body.append(paragraphs(t.lookingAhead))
        body.append(para("", after = 400))
        body.append(para(run(s.office, 12, bold = true, color = BLUE), align = "right", after = 0))
        if (s.institution.isNotBlank()) body.append(para(run(s.institution, 11), align = "right"))

        parts["word/document.xml"] = (head + body + sect + "</w:body></w:document>").toByteArray()
        var rels = parts.getValue("word/_rels/document.xml.rels").decodeToString()
        m.files.forEachIndexed { i, bytes ->
            val n = i + 1
            parts["word/media/annual_photo$n.jpeg"] = bytes
            rels = rels.replace("</Relationships>", "<Relationship Id=\"rIdAnnual$n\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"media/annual_photo$n.jpeg\"/></Relationships>")
        }
        parts["word/_rels/document.xml.rels"] = rels.toByteArray()
        var types = parts.getValue("[Content_Types].xml").decodeToString()
        if (!Regex("Extension=\"jpeg\"", RegexOption.IGNORE_CASE).containsMatchIn(types)) types = types.replace("<Default ", "<Default Extension=\"jpeg\" ContentType=\"image/jpeg\"/><Default ")
        parts["[Content_Types].xml"] = types.toByteArray()
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for (k in parts.keys.sortedBy { if (it == "[Content_Types].xml") 0 else 1 }) { z.putNextEntry(ZipEntry(k)); z.write(parts.getValue(k)); z.closeEntry() }
        }
        return out.toByteArray()
    }
}
