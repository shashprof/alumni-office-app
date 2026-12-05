package com.alumnioffice.kengeri.events

import com.alumnioffice.kengeri.data.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Everything the analytics tab, dashboard and reports show for one event. */
class EventStats(
    val event: AlumniEvent,
    val items: List<EventItem>,
    rsvps: List<Rsvp>,
    alumni: List<Alumni>,
    departments: List<Department>,
    contributions: List<Contribution>,
    funds: List<EndowmentFund>,
) {
    private fun of(kind: String) = items.filter { it.kind == kind && !it.deleted }
    val meta: EventItem? = items.firstOrNull { it.kind == K.META }
    val regs = of(K.REG)
    val active = regs.filter { it.status != RegStatus.CANCELLED }
    val attended = regs.filter { it.status == RegStatus.ATTENDED }
    val noShows = regs.count { it.status == RegStatus.NO_SHOW }
    val waitlisted = regs.count { it.status == RegStatus.WAITLISTED }
    val cancelled = regs.count { it.status == RegStatus.CANCELLED }
    val invited = rsvps.count { !it.deleted }
    val capacity = meta?.flag(Meta.CAPACITY)?.toIntOrNull() ?: 0
    val attendanceRate = if (active.isEmpty()) 0.0 else attended.size * 100.0 / active.size

    private val alumniById = alumni.associateBy { it.id }
    private val deptName = departments.associate { it.id to it.name }

    val byStatus: List<Pair<String, Int>> = RegStatus.all.map { s -> s to regs.count { it.status == s } }.filter { it.second > 0 }
    val bySource: List<Pair<String, Int>> = regs.groupBy { it.category.ifBlank { "In-app" } }.map { it.key to it.value.size }.sortedByDescending { it.second }
    val byDay: List<Pair<String, Int>> = regs.filter { it.date.length >= 10 }.groupBy { it.date.take(10) }.toSortedMap().map { it.key to it.value.size }
    val cumulative: List<Pair<String, Int>> = run { var t = 0; byDay.map { (d, n) -> t += n; d to t } }

    fun deptOf(r: EventItem): String = alumniById[r.alumniId]?.let { deptName[it.departmentId] } ?: r.flag("department").ifBlank { "Not linked" }
    fun batchOf(r: EventItem): String = (alumniById[r.alumniId]?.batchYear?.toString() ?: r.flag("batch")).ifBlank { "Not given" }
    val byDept: List<Pair<String, Int>> = active.groupBy { deptOf(it) }.map { it.key to it.value.size }.sortedByDescending { it.second }
    val byBatch: List<Pair<String, Int>> = active.groupBy { batchOf(it) }.map { it.key to it.value.size }.sortedByDescending { it.first }
    val attendedByDept: List<Pair<String, Int>> = attended.groupBy { deptOf(it) }.map { it.key to it.value.size }.sortedByDescending { it.second }
    val checkInByHour: List<Pair<String, Int>> = attended.filter { it.time.length >= 2 }.groupBy { it.time.take(2) + ":00" }.toSortedMap().map { it.key to it.value.size }

    // ---- finance
    val budgetLines = of(K.BUDGET)
    val expenses = of(K.EXPENSE)
    val sponsors = of(K.SPONSOR)
    val incomeItems = of(K.INCOME)
    val planned = budgetLines.sumOf { it.amount }
    val spent = expenses.sumOf { it.amount }
    val unpaid = expenses.filter { it.status != "Paid" }.sumOf { it.amount }
    val vendorDue = of(K.VENDOR).sumOf { (it.amount - it.amount2).coerceAtLeast(0.0) }
    val sponsorCommitted = sponsors.filter { it.status != "Declined" }.sumOf { it.amount }
    val sponsorReceived = sponsors.sumOf { it.amount2 }
    val otherIncome = incomeItems.sumOf { it.amount }
    val fees = regs.sumOf { it.amount }
    val fund: EndowmentFund? = meta?.flag(Meta.FUND)?.takeIf { it.isNotBlank() }?.let { id -> funds.firstOrNull { it.id == id } }
    val fundGifts: List<Contribution> = run {
        val f = fund ?: return@run emptyList()
        val d = parse(event.date)
        contributions.filter { !it.deleted && it.fundId == f.id }.filter { c ->
            val cd = parse(c.date)
            d == null || cd == null || (!cd.isBefore(d.minusDays(45)) && !cd.isAfter(d.plusDays(45)))
        }
    }
    val fundRaised = fundGifts.sumOf { it.amount }
    val revenue = sponsorReceived + otherIncome + fees + fundRaised
    val net = revenue - spent
    val byCategory: List<Triple<String, Double, Double>> = (budgetLines.map { it.category } + expenses.map { it.category }).map { it.ifBlank { "Other" } }.distinct()
        .map { c -> Triple(c, budgetLines.filter { it.category.ifBlank { "Other" } == c }.sumOf { it.amount }, expenses.filter { it.category.ifBlank { "Other" } == c }.sumOf { it.amount }) }
        .sortedByDescending { maxOf(it.second, it.third) }
    val revenueSources: List<Pair<String, Double>> = listOf("Sponsorships received" to sponsorReceived, "Alumni contributions & income" to otherIncome,
        "Registration fees" to fees, "Endowment gifts (linked fund)" to fundRaised).filter { it.second > 0 }

    // ---- tasks
    val tasks = of(K.TASK) + of(K.CHECK) + of(K.MILESTONE)
    val tasksDone = tasks.count { Kinds.isDone(it) }
    val overdue = tasks.filter { !Kinds.isDone(it) && it.date.isNotBlank() && it.date < LocalDate.now().toString() }
    val progress = if (tasks.isEmpty()) 0 else tasksDone * 100 / tasks.size

    // ---- feedback
    val feedback = of(K.FEEDBACK)
    val rated = feedback.filter { it.amount in 1.0..5.0 }
    val avgRating = if (rated.isEmpty()) 0.0 else rated.sumOf { it.amount } / rated.size
    val ratingDist: List<Pair<String, Int>> = (5 downTo 1).map { s -> "$s ★" to rated.count { it.amount.toInt() == s } }
    val comments = feedback.filter { it.notes.isNotBlank() }.map { it.notes }

    // ---- engagement
    val alumniRegistered = active.count { it.alumniId.isNotBlank() }
    val volunteers = of(K.VOLUNTEER).size
    val speakers = of(K.SPEAKER).filter { it.status != "Declined" }.size
    val sessions = of(K.SESSION).size
    val messages = of(K.MSG)
    val messagesSent = messages.sumOf { it.amount.toInt() }

    companion object {
        private val ISO = DateTimeFormatter.ISO_LOCAL_DATE
        fun parse(s: String?): LocalDate? = try { if (s.isNullOrBlank()) null else LocalDate.parse(s.take(10), ISO) } catch (e: Exception) { null }
        fun pretty(s: String?): String = parse(s)?.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)) ?: (s ?: "")
        fun rupees(v: Double): String {
            val n = Math.round(v)
            val neg = n < 0
            val s = kotlin.math.abs(n).toString()
            val out = if (s.length <= 3) s else {
                val last3 = s.takeLast(3); var rest = s.dropLast(3); val parts = mutableListOf<String>()
                while (rest.length > 2) { parts.add(0, rest.takeLast(2)); rest = rest.dropLast(2) }
                if (rest.isNotEmpty()) parts.add(0, rest)
                parts.joinToString(",") + "," + last3
            }
            return (if (neg) "-₹" else "₹") + out
        }
    }
}

/** Totals across events, for the events dashboard. */
class EventsOverview(val stats: List<EventStats>) {
    val events = stats.size
    val registrations = stats.sumOf { it.active.size }
    val attended = stats.sumOf { it.attended.size }
    val rate = if (registrations == 0) 0.0 else attended * 100.0 / registrations
    val revenue = stats.sumOf { it.revenue }
    val spent = stats.sumOf { it.spent }
    val avgRating = stats.flatMap { it.rated }.let { l -> if (l.isEmpty()) 0.0 else l.sumOf { it.amount } / l.size }
    /** Alumni (by database link, else e-mail) and how many events each attended. */
    private val attendance: Map<String, Int> = stats.flatMap { s -> s.attended.map { it.alumniId.ifBlank { it.email.lowercase().ifBlank { it.title.lowercase() } } } }
        .groupingBy { it }.eachCount()
    val uniqueAttendees = attendance.size
    val repeatAttendees = attendance.count { it.value > 1 }
    val byMonth: List<Pair<String, Int>> = stats.filter { it.event.date.length >= 7 }.groupBy { it.event.date.take(7) }.toSortedMap()
        .map { (m, l) -> m to l.sumOf { it.active.size } }
    val attendedByDept: List<Pair<String, Int>> = stats.flatMap { it.attendedByDept }.groupBy { it.first }.map { it.key to it.value.sumOf { p -> p.second } }.sortedByDescending { it.second }
}
