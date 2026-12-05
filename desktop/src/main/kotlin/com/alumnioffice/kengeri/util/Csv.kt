package com.alumnioffice.kengeri.util

import java.io.Reader

object Csv {
    /** RFC 4180-style parser: quoted fields, escaped quotes, commas and newlines inside quotes. */
    fun parse(reader: Reader): List<List<String>> {
        val text = reader.readText().removePrefix("﻿")
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') { field.append('"'); i++ } else inQuotes = false
                } else field.append(c)
            } else when (c) {
                '"' -> inQuotes = true
                ',' -> { row.add(field.toString().trim()); field.clear() }
                '\r' -> {}
                '\n' -> {
                    row.add(field.toString().trim()); field.clear()
                    if (row.any { it.isNotEmpty() }) rows.add(row)
                    row = mutableListOf()
                }
                else -> field.append(c)
            }
            i++
        }
        row.add(field.toString().trim())
        if (row.any { it.isNotEmpty() }) rows.add(row)
        return rows
    }

    fun escape(v: String): String =
        if (v.any { it == ',' || it == '"' || it == '\n' }) "\"" + v.replace("\"", "\"\"") + "\"" else v

    fun line(values: List<String>) = values.joinToString(",") { escape(it) }
}
