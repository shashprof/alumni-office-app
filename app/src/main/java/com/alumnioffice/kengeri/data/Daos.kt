package com.alumnioffice.kengeri.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DepartmentDao {
    @Query("SELECT * FROM departments WHERE deleted = 0 ORDER BY name")
    fun observeAll(): Flow<List<Department>>

    @Query("SELECT * FROM departments WHERE deleted = 0 ORDER BY name")
    suspend fun active(): List<Department>

    @Query("SELECT * FROM departments")
    suspend fun all(): List<Department>

    @Query("SELECT * FROM departments WHERE id = :id")
    suspend fun get(id: String): Department?

    @Query("SELECT COUNT(*) FROM departments")
    suspend fun count(): Int

    @Upsert suspend fun upsert(item: Department)
    @Upsert suspend fun upsertAll(items: List<Department>)
}

@Dao
interface AlumniDao {
    @Query("SELECT * FROM alumni WHERE deleted = 0 ORDER BY name")
    fun observeAll(): Flow<List<Alumni>>

    @Query("SELECT * FROM alumni WHERE deleted = 0 AND departmentId = :deptId ORDER BY name")
    fun observeByDepartment(deptId: String): Flow<List<Alumni>>

    @Query("SELECT departmentId AS `key`, COUNT(*) AS cnt FROM alumni WHERE deleted = 0 GROUP BY departmentId")
    fun observeDepartmentCounts(): Flow<List<IdCount>>

    @Query("SELECT COUNT(*) FROM alumni WHERE deleted = 0")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM alumni WHERE deleted = 0 AND dob IS NOT NULL AND substr(dob, 6, 5) IN (:monthDays) ORDER BY name")
    suspend fun birthdaysOn(monthDays: List<String>): List<Alumni>

    @Query("SELECT * FROM alumni WHERE deleted = 0 AND dob IS NOT NULL AND dob != ''")
    fun observeWithDob(): Flow<List<Alumni>>

    @Query("SELECT * FROM alumni WHERE deleted = 0 AND willingToMentor = 1 ORDER BY name")
    fun observeMentors(): Flow<List<Alumni>>

    @Query("SELECT * FROM alumni WHERE deleted = 0 ORDER BY name")
    suspend fun active(): List<Alumni>

    @Query("SELECT * FROM alumni")
    suspend fun all(): List<Alumni>

    @Query("SELECT * FROM alumni WHERE id = :id")
    suspend fun get(id: String): Alumni?

    @Query(
        "SELECT * FROM alumni WHERE deleted = 0 AND ((:reg != '' AND registerNo = :reg) OR (:email != '' AND lower(email) = lower(:email))) LIMIT 1"
    )
    suspend fun findExisting(reg: String, email: String): Alumni?

    @Upsert suspend fun upsert(item: Alumni)
    @Upsert suspend fun upsertAll(items: List<Alumni>)
}

@Dao
interface FundDao {
    @Query("SELECT * FROM funds WHERE deleted = 0 ORDER BY name")
    fun observeFunds(): Flow<List<EndowmentFund>>

    @Query("SELECT * FROM funds WHERE id = :id")
    fun observeFund(id: String): Flow<EndowmentFund?>

    @Query("SELECT fundId AS `key`, SUM(amount) AS total FROM contributions WHERE deleted = 0 GROUP BY fundId")
    fun observeContributionTotals(): Flow<List<IdTotal>>

    @Query("SELECT fundId AS `key`, SUM(amount) AS total FROM disbursements WHERE deleted = 0 GROUP BY fundId")
    fun observeDisbursementTotals(): Flow<List<IdTotal>>

    @Query("SELECT substr(date, 1, 7) AS month, SUM(amount) AS total FROM contributions WHERE deleted = 0 AND date >= :fromDate GROUP BY month ORDER BY month")
    fun observeMonthlyContributions(fromDate: String): Flow<List<MonthTotal>>

    @Query("SELECT donorName AS `key`, SUM(amount) AS total FROM contributions WHERE deleted = 0 GROUP BY lower(donorName) ORDER BY total DESC LIMIT :limit")
    fun observeTopDonors(limit: Int): Flow<List<IdTotal>>

    @Query("SELECT * FROM contributions WHERE deleted = 0 ORDER BY date DESC, updatedAt DESC")
    fun observeContributions(): Flow<List<Contribution>>

    @Query("SELECT * FROM contributions WHERE deleted = 0 AND fundId = :fundId ORDER BY date DESC")
    fun observeContributionsFor(fundId: String): Flow<List<Contribution>>

    @Query("SELECT * FROM disbursements WHERE deleted = 0 ORDER BY date DESC, updatedAt DESC")
    fun observeDisbursements(): Flow<List<Disbursement>>

    @Query("SELECT * FROM disbursements WHERE deleted = 0 AND fundId = :fundId ORDER BY date DESC")
    fun observeDisbursementsFor(fundId: String): Flow<List<Disbursement>>

    @Query("SELECT * FROM funds") suspend fun allFunds(): List<EndowmentFund>
    @Query("SELECT * FROM contributions") suspend fun allContributions(): List<Contribution>
    @Query("SELECT * FROM disbursements") suspend fun allDisbursements(): List<Disbursement>

    @Upsert suspend fun upsertFund(item: EndowmentFund)
    @Upsert suspend fun upsertContribution(item: Contribution)
    @Upsert suspend fun upsertDisbursement(item: Disbursement)
    @Upsert suspend fun upsertFunds(items: List<EndowmentFund>)
    @Upsert suspend fun upsertContributions(items: List<Contribution>)
    @Upsert suspend fun upsertDisbursements(items: List<Disbursement>)
}

@Dao
interface EventDao {
    @Query("SELECT * FROM events WHERE deleted = 0 ORDER BY date DESC")
    fun observeAll(): Flow<List<AlumniEvent>>

    @Query("SELECT * FROM events WHERE id = :id")
    suspend fun get(id: String): AlumniEvent?

    @Query("SELECT * FROM rsvps WHERE deleted = 0 AND eventId = :eventId")
    fun observeRsvps(eventId: String): Flow<List<Rsvp>>

    @Query("SELECT eventId AS `key`, COUNT(*) AS cnt FROM rsvps WHERE deleted = 0 AND status != 'INVITED' GROUP BY eventId")
    fun observeRsvpCounts(): Flow<List<IdCount>>

    @Query("SELECT * FROM events") suspend fun all(): List<AlumniEvent>
    @Query("SELECT * FROM rsvps") suspend fun allRsvps(): List<Rsvp>

    @Upsert suspend fun upsert(item: AlumniEvent)
    @Upsert suspend fun upsertAll(items: List<AlumniEvent>)
    @Upsert suspend fun upsertRsvp(item: Rsvp)
    @Upsert suspend fun upsertRsvps(items: List<Rsvp>)
}

@Dao
interface CommunityDao {
    @Query("SELECT * FROM opportunities WHERE deleted = 0 ORDER BY updatedAt DESC")
    fun observeOpportunities(): Flow<List<Opportunity>>

    @Query("SELECT * FROM news WHERE deleted = 0 ORDER BY date DESC, updatedAt DESC")
    fun observeNews(): Flow<List<NewsPost>>

    @Query("SELECT * FROM opportunities") suspend fun allOpportunities(): List<Opportunity>
    @Query("SELECT * FROM news") suspend fun allNews(): List<NewsPost>

    @Upsert suspend fun upsertOpportunity(item: Opportunity)
    @Upsert suspend fun upsertNews(item: NewsPost)
    @Upsert suspend fun upsertOpportunities(items: List<Opportunity>)
    @Upsert suspend fun upsertNewsAll(items: List<NewsPost>)
}

@Dao
interface WishDao {
    @Query("SELECT alumniId || ':' || channel FROM wish_log WHERE deleted = 0 AND date = :date")
    fun observeSentOn(date: String): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM wish_log WHERE deleted = 0 AND alumniId = :alumniId AND date = :date AND channel = :channel")
    suspend fun count(alumniId: String, date: String, channel: String): Int

    @Query("SELECT * FROM wish_log") suspend fun all(): List<WishLog>

    @Upsert suspend fun upsert(item: WishLog)
    @Upsert suspend fun upsertAll(items: List<WishLog>)
}

@Dao
interface ReportDao {
    @Query("SELECT * FROM reports WHERE deleted = 0 ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ActivityReport>>

    @Query("SELECT * FROM reports WHERE id = :id")
    suspend fun get(id: String): ActivityReport?

    @Query("SELECT * FROM reports WHERE deleted = 0 ORDER BY updatedAt DESC LIMIT 1")
    suspend fun latest(): ActivityReport?

    @Query("SELECT * FROM reports") suspend fun all(): List<ActivityReport>

    @Upsert suspend fun upsert(item: ActivityReport)
    @Upsert suspend fun upsertAll(items: List<ActivityReport>)
}

@Dao
interface EventItemDao {
    @Query("SELECT * FROM event_items WHERE deleted = 0 AND eventId = :eventId ORDER BY sortOrder, date, time, updatedAt")
    fun observeFor(eventId: String): Flow<List<EventItem>>

    @Query("SELECT * FROM event_items WHERE deleted = 0")
    fun observeLive(): Flow<List<EventItem>>

    @Query("SELECT * FROM event_items WHERE deleted = 0 AND eventId = :eventId ORDER BY sortOrder, date, time, updatedAt")
    suspend fun forEvent(eventId: String): List<EventItem>

    @Query("SELECT * FROM event_items") suspend fun all(): List<EventItem>
    @Query("SELECT * FROM event_items WHERE id = :id") suspend fun get(id: String): EventItem?
    @Upsert suspend fun upsert(item: EventItem)
    @Upsert suspend fun upsertAll(items: List<EventItem>)
}
