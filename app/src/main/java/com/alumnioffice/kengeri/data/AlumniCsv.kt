package com.alumnioffice.kengeri.data

import android.content.Context
import android.net.Uri
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.util.Csv
import com.alumnioffice.kengeri.util.normaliseDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** CSV import/export for the alumni directory (Excel/Google Sheets: File > Download > CSV). */
object AlumniCsv {
    val HEADERS = listOf(
        "name", "register_no", "department", "programme", "batch_year", "email", "phone", "dob",
        "organisation", "designation", "city", "country", "linkedin", "willing_to_mentor",
        "guest_lecture", "placement_help", "expertise", "notes",
    )

    private val ALIASES = mapOf(
        "name" to listOf("name", "full name", "student name", "alumni name"),
        "register_no" to listOf("register_no", "register no", "registerno", "reg no", "regno", "register number", "roll no", "usn"),
        "department" to listOf("department", "dept", "branch"),
        "programme" to listOf("programme", "program", "course", "degree"),
        "batch_year" to listOf("batch_year", "batch", "graduation year", "year of passing", "passing year", "year"),
        "email" to listOf("email", "e-mail", "email id", "mail"),
        "phone" to listOf("phone", "mobile", "whatsapp", "contact", "phone number", "mobile number"),
        "dob" to listOf("dob", "date of birth", "birthday", "birth date"),
        "organisation" to listOf("organisation", "organization", "company", "employer", "current organisation"),
        "designation" to listOf("designation", "role", "position", "job title"),
        "city" to listOf("city", "location", "current city"),
        "country" to listOf("country"),
        "linkedin" to listOf("linkedin", "linkedin url", "linkedin profile"),
        "willing_to_mentor" to listOf("willing_to_mentor", "mentor"),
        "guest_lecture" to listOf("guest_lecture", "guest lecture"),
        "placement_help" to listOf("placement_help", "placement help", "placements"),
        "expertise" to listOf("expertise", "skills", "domain"),
        "notes" to listOf("notes", "remarks", "comments"),
    )

    data class Result(val added: Int, val updated: Int, val skipped: Int, val newDepartments: Int)

    private fun yes(v: String) = v.trim().lowercase() in setOf("yes", "y", "true", "1")

    suspend fun import(context: Context, uri: Uri, defaultDeptId: String?): Result = withContext(Dispatchers.IO) {
        val db = context.container.db
        val rows = context.contentResolver.openInputStream(uri)!!.bufferedReader().use { Csv.parse(it) }
        if (rows.isEmpty()) return@withContext Result(0, 0, 0, 0)
        val header = rows.first().map { it.trim().lowercase().replace('_', ' ') }
        val col = ALIASES.mapValues { (_, names) ->
            header.indexOfFirst { h -> names.any { it.replace('_', ' ') == h } }
        }
        fun List<String>.cell(key: String) = col[key]?.takeIf { it >= 0 && it < size }?.let { this[it].trim() } ?: ""

        val depts = db.departments().active().toMutableList()
        var added = 0; var updated = 0; var skipped = 0; var newDepts = 0
        for (r in rows.drop(1)) {
            val name = r.cell("name")
            if (name.isBlank()) { skipped++; continue }
            val deptName = r.cell("department")
            val deptId = when {
                deptName.isNotBlank() -> depts.firstOrNull { it.name.equals(deptName, true) }?.id
                    ?: Department(name = deptName).also { db.departments().upsert(it); depts.add(it); newDepts++ }.id
                else -> defaultDeptId ?: "dept-other"
            }
            val existing = db.alumni().findExisting(r.cell("register_no"), r.cell("email"))
            val base = existing ?: Alumni(name = name)
            val a = base.copy(
                name = name,
                registerNo = r.cell("register_no").ifBlank { base.registerNo },
                departmentId = deptId,
                programme = r.cell("programme").ifBlank { base.programme },
                batchYear = r.cell("batch_year").filter { it.isDigit() }.take(4).toIntOrNull() ?: base.batchYear,
                email = r.cell("email").ifBlank { base.email },
                phone = r.cell("phone").ifBlank { base.phone },
                dob = normaliseDate(r.cell("dob")) ?: base.dob,
                organisation = r.cell("organisation").ifBlank { base.organisation },
                designation = r.cell("designation").ifBlank { base.designation },
                city = r.cell("city").ifBlank { base.city },
                country = r.cell("country").ifBlank { base.country },
                linkedin = r.cell("linkedin").ifBlank { base.linkedin },
                willingToMentor = if (r.cell("willing_to_mentor").isBlank()) base.willingToMentor else yes(r.cell("willing_to_mentor")),
                guestLecture = if (r.cell("guest_lecture").isBlank()) base.guestLecture else yes(r.cell("guest_lecture")),
                placementHelp = if (r.cell("placement_help").isBlank()) base.placementHelp else yes(r.cell("placement_help")),
                expertise = r.cell("expertise").ifBlank { base.expertise },
                notes = r.cell("notes").ifBlank { base.notes },
                updatedAt = now(),
            )
            db.alumni().upsert(a)
            if (existing == null) added++ else updated++
        }
        Result(added, updated, skipped, newDepts)
    }

    suspend fun export(context: Context, uri: Uri, list: List<Alumni>) = withContext(Dispatchers.IO) {
        val depts = context.container.db.departments().all().associateBy { it.id }
        context.contentResolver.openOutputStream(uri)!!.bufferedWriter().use { w ->
            w.write("﻿") // so Excel opens UTF-8 correctly
            w.write(Csv.line(HEADERS)); w.write("\r\n")
            list.forEach { a ->
                w.write(
                    Csv.line(
                        listOf(
                            a.name, a.registerNo, depts[a.departmentId]?.name ?: "", a.programme, a.batchYear?.toString() ?: "",
                            a.email, a.phone, a.dob ?: "", a.organisation, a.designation, a.city, a.country, a.linkedin,
                            if (a.willingToMentor) "yes" else "", if (a.guestLecture) "yes" else "", if (a.placementHelp) "yes" else "",
                            a.expertise, a.notes,
                        )
                    )
                )
                w.write("\r\n")
            }
        }
    }

    fun template(): String = Csv.line(HEADERS) + "\r\n" +
        Csv.line(listOf("Asha Rao", "1960123", "Computer Science & Engineering", "B.Tech", "2020", "asha@example.com", "9876543210",
            "1998-07-14", "Example Tech", "Software Engineer", "Bengaluru", "India", "", "yes", "", "yes", "Cloud, ML", "")) + "\r\n"
}
