package com.alumnioffice.kengeri.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.util.UUID

/*
 * Every table uses a text UUID primary key, an updatedAt timestamp and a soft
 * "deleted" flag. That lets two phones sync through Google Drive: when both
 * copies hold a record, the newer updatedAt wins, and deletions travel too.
 */

fun newId(): String = UUID.randomUUID().toString()
fun now(): Long = System.currentTimeMillis()

@Serializable
@Entity(tableName = "departments")
data class Department(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val school: String = "",
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Serializable
@Entity(tableName = "alumni", indices = [Index("departmentId"), Index("dob")])
data class Alumni(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val registerNo: String = "",
    val departmentId: String = "",
    val programme: String = "",
    val batchYear: Int? = null,          // year of graduation
    val email: String = "",
    val phone: String = "",              // WhatsApp number, with country code if outside India
    val dob: String? = null,             // yyyy-MM-dd
    val organisation: String = "",
    val designation: String = "",
    val city: String = "",
    val country: String = "India",
    val linkedin: String = "",
    // Engagement (ideas taken from IIT alumni apps: mentorship, guest talks, placements)
    val willingToMentor: Boolean = false,
    val guestLecture: Boolean = false,
    val placementHelp: Boolean = false,
    val expertise: String = "",
    val notes: String = "",
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Serializable
@Entity(tableName = "funds")
data class EndowmentFund(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val purpose: String = "",
    val departmentId: String = "",
    val targetAmount: Double = 0.0,
    val openingCorpus: Double = 0.0,
    val startDate: String = "",
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Serializable
@Entity(tableName = "contributions", indices = [Index("fundId")])
data class Contribution(
    @PrimaryKey val id: String = newId(),
    val fundId: String,
    val alumniId: String = "",
    val donorName: String,
    val amount: Double,
    val date: String,                    // yyyy-MM-dd
    val mode: String = "Bank transfer",
    val reference: String = "",          // receipt / UTR / cheque number
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Serializable
@Entity(tableName = "disbursements", indices = [Index("fundId")])
data class Disbursement(
    @PrimaryKey val id: String = newId(),
    val fundId: String,
    val beneficiary: String,
    val amount: Double,
    val date: String,
    val purpose: String = "",
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Serializable
@Entity(tableName = "events")
data class AlumniEvent(
    @PrimaryKey val id: String = newId(),
    val title: String,
    val description: String = "",
    val date: String = "",
    val time: String = "",
    val venue: String = "",
    val registrationLink: String = "",
    val flyerFile: String = "",          // file name inside filesDir/flyers
    val isReunion: Boolean = false,
    val reunionBatch: Int? = null,
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Serializable
@Entity(tableName = "rsvps", indices = [Index("eventId")])
data class Rsvp(
    @PrimaryKey val id: String = newId(),
    val eventId: String,
    val alumniId: String,
    val status: String = "GOING",        // INVITED, GOING, MAYBE, ATTENDED
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Serializable
@Entity(tableName = "opportunities")
data class Opportunity(
    @PrimaryKey val id: String = newId(),
    val title: String,
    val company: String = "",
    val kind: String = "Job",            // Job, Internship, Project, Other
    val location: String = "",
    val description: String = "",
    val link: String = "",
    val postedByAlumniId: String = "",
    val contact: String = "",
    val lastDate: String = "",
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Serializable
@Entity(tableName = "news")
data class NewsPost(
    @PrimaryKey val id: String = newId(),
    val title: String,
    val body: String = "",
    val category: String = "News",       // News, Achievement, Newsletter, Notice
    val alumniId: String = "",
    val date: String = "",
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Serializable
@Entity(tableName = "wish_log", indices = [Index("date")])
data class WishLog(
    @PrimaryKey val id: String = newId(),
    val alumniId: String,
    val date: String,
    val channel: String,                 // EMAIL or WHATSAPP
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

data class IdCount(val key: String, val cnt: Int)
data class IdTotal(val key: String, val total: Double)
data class MonthTotal(val month: String, val total: Double)
