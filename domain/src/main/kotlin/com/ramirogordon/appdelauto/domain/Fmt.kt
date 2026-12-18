package com.ramirogordon.appdelauto.domain

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/** Formatos de Argentina: punto de miles, coma decimal, fechas en español. */
object Fmt {
    private val months = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
    private val monthsLong = listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
    )

    fun int(n: Long): String {
        val digits = abs(n).toString()
        val out = StringBuilder()
        for ((i, c) in digits.withIndex()) {
            if (i > 0 && (digits.length - i) % 3 == 0) out.append('.')
            out.append(c)
        }
        return if (n < 0) "-$out" else out.toString()
    }

    fun int(n: Int): String = int(n.toLong())

    fun km(n: Int): String = "${int(n)} km"

    /** Pesos enteros, redondeando los centavos. */
    fun pesos(cents: Long): String = "$ ${int(Math.floorDiv(cents + 50, 100L))}"

    fun liters(l: Double): String =
        if (l == Math.floor(l)) l.toLong().toString() else l.toString().replace('.', ',')

    fun date(d: LocalDate): String = "${d.dayOfMonth} ${months[d.monthValue - 1]} ${d.year}"

    fun dateShort(d: LocalDate): String = "${d.dayOfMonth} ${months[d.monthValue - 1]}"

    fun monthShort(m: YearMonth): String = months[m.monthValue - 1]

    fun monthLong(m: YearMonth): String = monthsLong[m.monthValue - 1]

    /** Hasta 60 días en días; después en meses. */
    fun time(days: Int): String =
        if (days <= 60) "$days ${if (days == 1) "día" else "días"}" else "${Math.round(days / 30.0)} meses"
}

/** Lectura de lo que escribe la persona en los campos de texto. */
object Parse {
    private fun digits(s: String): Long = s.filter { it.isDigit() }.toLongOrNull() ?: 0L

    fun int(s: String): Int = digits(s).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    /** "72.000" y "72000" dan lo mismo: la app trabaja con pesos enteros. */
    fun pesosToCents(s: String): Long = digits(s).coerceAtMost(100_000_000_000L) * 100

    fun decimal(s: String): Double = s.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
}
