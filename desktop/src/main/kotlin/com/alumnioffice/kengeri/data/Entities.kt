package com.alumnioffice.kengeri.data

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
data class Department(
    val id: String = newId(),
    val name: String,
    val school: String = "",
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Serializable
data class Alumni(
    val id: String = newId(),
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
data class EndowmentFund(
    val id: String = newId(),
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
data class Contribution(
    val id: String = newId(),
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
data class Disbursement(
    val id: String = newId(),
    val fundId: String,
    val beneficiary: String,
    val amount: Double,
    val date: String,
    val purpose: String = "",
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Serializable
data class AlumniEvent(
    val id: String = newId(),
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
data class Rsvp(
    val id: String = newId(),
    val eventId: String,
    val alumniId: String,
    val status: String = "GOING",        // INVITED, GOING, MAYBE, ATTENDED
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Serializable
data class Opportunity(
    val id: String = newId(),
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
data class NewsPost(
    val id: String = newId(),
    val title: String,
    val body: String = "",
    val category: String = "News",       // News, Achievement, Newsletter, Notice
    val alumniId: String = "",
    val date: String = "",
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Serializable
data class WishLog(
    val id: String = newId(),
    val alumniId: String,
    val date: String,
    val channel: String,                 // EMAIL or WHATSAPP
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

data class IdCount(val key: String, val cnt: Int)
data class IdTotal(val key: String, val total: Double)
data class MonthTotal(val month: String, val total: Double)
