package com.alumnioffice.kengeri.util

import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val inr: NumberFormat = NumberFormat.getCurrencyInstance(Locale("en", "IN")).apply { maximumFractionDigits = 0 }

fun rupees(v: Double): String = inr.format(v)

/** Short Indian-style amounts: ₹4.5 L, ₹1.2 Cr. */
fun rupeesShort(v: Double): String = when {
    v >= 1_00_00_000 -> "₹%.2f Cr".format(v / 1_00_00_000)
    v >= 1_00_000 -> "₹%.1f L".format(v / 1_00_000)
    v >= 1_000 -> "₹%.1f K".format(v / 1_000)
    else -> rupees(v)
}

val ISO: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
private val PRETTY = DateTimeFormatter.ofPattern("d MMM yyyy")
private val DAY_MONTH = DateTimeFormatter.ofPattern("d MMM")

fun today(): String = LocalDate.now().format(ISO)
fun parseIso(s: String?): LocalDate? = try { if (s.isNullOrBlank()) null else LocalDate.parse(s, ISO) } catch (e: Exception) { null }
fun prettyDate(s: String?): String = parseIso(s)?.format(PRETTY) ?: (s ?: "")
fun dayMonth(s: String?): String = parseIso(s)?.format(DAY_MONTH) ?: ""

private val INPUT_FORMATS = listOf("yyyy-MM-dd", "dd-MM-yyyy", "dd/MM/yyyy", "d/M/yyyy", "dd.MM.yyyy", "d-M-yyyy", "MM/dd/yyyy", "d MMM yyyy", "dd-MMM-yyyy")
    .map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }

/** Accepts the common spreadsheet date formats and returns yyyy-MM-dd, or null. */
fun normaliseDate(raw: String): String? {
    val s = raw.trim()
    if (s.isEmpty()) return null
    for (f in INPUT_FORMATS) {
        try { return LocalDate.parse(s, f).format(ISO) } catch (_: Exception) {}
    }
    return null
}

fun firstName(name: String) = name.trim().split(" ").firstOrNull { it.isNotBlank() } ?: name

/** Fills {name}, {first_name}, {department}, {batch}, {office}, {organisation}. */
fun fillTemplate(t: String, name: String, department: String, batch: Int?, office: String, organisation: String = ""): String =
    t.replace("{name}", name)
        .replace("{first_name}", firstName(name))
        .replace("{department}", department.ifBlank { "the campus" })
        .replace("{batch}", batch?.toString() ?: "")
        .replace("{office}", office)
        .replace("{organisation}", organisation)
