package com.alumnioffice.kengeri.data

import kotlinx.coroutines.flow.Flow

/* Same calls as the phone app's Room DAOs, answered from the in-memory Store. */

class Db(val store: Store) {
    private val d get() = store.data.value
    private val departments = DepartmentDao()
    private val alumni = AlumniDao()
    private val funds = FundDao()
    private val events = EventDao()
    private val community = CommunityDao()
    private val wishes = WishDao()
    private val reports = ReportDao()
    private val eventItems = EventItemDao()
    fun departments() = departments
    fun alumni() = alumni
    fun funds() = funds
    fun events() = events
    fun community() = community
    fun wishes() = wishes
    fun reports() = reports
    fun eventItems() = eventItems

    inner class DepartmentDao {
        fun observeAll(): Flow<List<Department>> = store.observe { x -> x.departments.filter { !it.deleted }.sortedBy { it.name.lowercase() } }
        suspend fun active() = d.departments.filter { !it.deleted }.sortedBy { it.name.lowercase() }
        suspend fun all() = d.departments
        suspend fun get(id: String) = d.departments.firstOrNull { it.id == id }
        suspend fun count() = d.departments.size
        suspend fun upsert(item: Department) = upsertAll(listOf(item))
        suspend fun upsertAll(items: List<Department>) = store.update { it.copy(departments = it.departments.upsert(items) { x -> x.id }) }
    }

    inner class AlumniDao {
        private fun live(x: BackupData) = x.alumni.filter { !it.deleted }.sortedBy { it.name.lowercase() }
        fun observeAll(): Flow<List<Alumni>> = store.observe { live(it) }
        fun observeByDepartment(deptId: String): Flow<List<Alumni>> = store.observe { x -> live(x).filter { it.departmentId == deptId } }
        fun observeDepartmentCounts(): Flow<List<IdCount>> = store.observe { x -> live(x).groupBy { it.departmentId }.map { IdCount(it.key, it.value.size) } }
        fun observeCount(): Flow<Int> = store.observe { x -> x.alumni.count { !it.deleted } }
        suspend fun birthdaysOn(monthDays: List<String>) = live(d).filter { a -> (a.dob ?: "").length == 10 && a.dob!!.substring(5) in monthDays }
        fun observeWithDob(): Flow<List<Alumni>> = store.observe { x -> live(x).filter { !it.dob.isNullOrBlank() } }
        fun observeMentors(): Flow<List<Alumni>> = store.observe { x -> live(x).filter { it.willingToMentor } }
        suspend fun active() = live(d)
        suspend fun all() = d.alumni
        suspend fun get(id: String) = d.alumni.firstOrNull { it.id == id }
        suspend fun findExisting(reg: String, email: String) = live(d).firstOrNull {
            (reg.isNotEmpty() && it.registerNo == reg) || (email.isNotEmpty() && it.email.equals(email, true))
        }
        suspend fun upsert(item: Alumni) = upsertAll(listOf(item))
        suspend fun upsertAll(items: List<Alumni>) = store.update { it.copy(alumni = it.alumni.upsert(items) { x -> x.id }) }
    }

    inner class FundDao {
        private fun liveC(x: BackupData) = x.contributions.filter { !it.deleted }
        fun observeFunds(): Flow<List<EndowmentFund>> = store.observe { x -> x.funds.filter { !it.deleted }.sortedBy { it.name.lowercase() } }
        fun observeFund(id: String): Flow<EndowmentFund?> = store.observe { x -> x.funds.firstOrNull { it.id == id } }
        fun observeContributionTotals(): Flow<List<IdTotal>> = store.observe { x -> liveC(x).groupBy { it.fundId }.map { IdTotal(it.key, it.value.sumOf { c -> c.amount }) } }
        fun observeDisbursementTotals(): Flow<List<IdTotal>> = store.observe { x -> x.disbursements.filter { !it.deleted }.groupBy { it.fundId }.map { IdTotal(it.key, it.value.sumOf { c -> c.amount }) } }
        fun observeTopDonors(limit: Int): Flow<List<IdTotal>> = store.observe { x ->
            liveC(x).groupBy { it.donorName.trim().lowercase() }.map { IdTotal(it.value.first().donorName, it.value.sumOf { c -> c.amount }) }
                .sortedByDescending { it.total }.take(limit)
        }
        fun observeContributions(): Flow<List<Contribution>> = store.observe { x -> liveC(x).sortedWith(compareByDescending<Contribution> { it.date }.thenByDescending { it.updatedAt }) }
        fun observeContributionsFor(fundId: String): Flow<List<Contribution>> = store.observe { x -> liveC(x).filter { it.fundId == fundId }.sortedByDescending { it.date } }
        fun observeDisbursements(): Flow<List<Disbursement>> = store.observe { x -> x.disbursements.filter { !it.deleted }.sortedWith(compareByDescending<Disbursement> { it.date }.thenByDescending { it.updatedAt }) }
        fun observeDisbursementsFor(fundId: String): Flow<List<Disbursement>> = store.observe { x -> x.disbursements.filter { !it.deleted && it.fundId == fundId }.sortedByDescending { it.date } }
        suspend fun upsertFund(item: EndowmentFund) = store.update { it.copy(funds = it.funds.upsert(listOf(item)) { x -> x.id }) }
        suspend fun upsertContribution(item: Contribution) = store.update { it.copy(contributions = it.contributions.upsert(listOf(item)) { x -> x.id }) }
        suspend fun upsertDisbursement(item: Disbursement) = store.update { it.copy(disbursements = it.disbursements.upsert(listOf(item)) { x -> x.id }) }
    }

    inner class EventDao {
        fun observeAll(): Flow<List<AlumniEvent>> = store.observe { x -> x.events.filter { !it.deleted }.sortedByDescending { it.date } }
        suspend fun get(id: String) = d.events.firstOrNull { it.id == id }
        fun observeRsvps(eventId: String): Flow<List<Rsvp>> = store.observe { x -> x.rsvps.filter { !it.deleted && it.eventId == eventId } }
        fun observeRsvpCounts(): Flow<List<IdCount>> = store.observe { x -> x.rsvps.filter { !it.deleted && it.status != "INVITED" }.groupBy { it.eventId }.map { IdCount(it.key, it.value.size) } }
        suspend fun all() = d.events
        suspend fun allRsvps() = d.rsvps
        suspend fun upsert(item: AlumniEvent) = store.update { it.copy(events = it.events.upsert(listOf(item)) { x -> x.id }) }
        suspend fun upsertRsvp(item: Rsvp) = upsertRsvps(listOf(item))
        suspend fun upsertRsvps(items: List<Rsvp>) = store.update { it.copy(rsvps = it.rsvps.upsert(items) { x -> x.id }) }
    }

    inner class CommunityDao {
        fun observeOpportunities(): Flow<List<Opportunity>> = store.observe { x -> x.opportunities.filter { !it.deleted }.sortedByDescending { it.updatedAt } }
        fun observeNews(): Flow<List<NewsPost>> = store.observe { x -> x.news.filter { !it.deleted }.sortedWith(compareByDescending<NewsPost> { it.date }.thenByDescending { it.updatedAt }) }
        suspend fun upsertOpportunity(item: Opportunity) = store.update { it.copy(opportunities = it.opportunities.upsert(listOf(item)) { x -> x.id }) }
        suspend fun upsertNews(item: NewsPost) = store.update { it.copy(news = it.news.upsert(listOf(item)) { x -> x.id }) }
    }

    inner class WishDao {
        fun observeSentOn(date: String): Flow<List<String>> = store.observe { x -> x.wishLogs.filter { !it.deleted && it.date == date }.map { "${it.alumniId}:${it.channel}" } }
        suspend fun count(alumniId: String, date: String, channel: String) = d.wishLogs.count { !it.deleted && it.alumniId == alumniId && it.date == date && it.channel == channel }
        suspend fun upsert(item: WishLog) = store.update { it.copy(wishLogs = it.wishLogs.upsert(listOf(item)) { x -> x.id }) }
    }

    inner class ReportDao {
        private fun live(x: BackupData) = x.reports.filter { !it.deleted }.sortedByDescending { it.updatedAt }
        fun observeAll(): Flow<List<ActivityReport>> = store.observe { live(it) }
        suspend fun get(id: String) = d.reports.firstOrNull { it.id == id }
        suspend fun latest() = live(d).firstOrNull()
        suspend fun all() = d.reports
        suspend fun upsert(item: ActivityReport) = upsertAll(listOf(item))
        suspend fun upsertAll(items: List<ActivityReport>) = store.update { it.copy(reports = it.reports.upsert(items) { x -> x.id }) }
    }

    inner class EventItemDao {
        private fun ord(l: List<EventItem>) = l.sortedWith(compareBy<EventItem>({ it.sortOrder }, { it.date }, { it.time }, { it.updatedAt }))
        fun observeFor(eventId: String): Flow<List<EventItem>> = store.observe { x -> ord(x.eventItems.filter { !it.deleted && it.eventId == eventId }) }
        fun observeLive(): Flow<List<EventItem>> = store.observe { x -> x.eventItems.filter { !it.deleted } }
        suspend fun forEvent(eventId: String) = ord(d.eventItems.filter { !it.deleted && it.eventId == eventId })
        suspend fun all() = d.eventItems
        suspend fun get(id: String) = d.eventItems.firstOrNull { it.id == id }
        suspend fun upsert(item: EventItem) = upsertAll(listOf(item))
        suspend fun upsertAll(items: List<EventItem>) = store.update { it.copy(eventItems = it.eventItems.upsert(items) { x -> x.id }) }
    }
}
