package com.ramirogordon.appdelauto.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * Las reglas de negocio RN-01 a RN-13 viven acá y solo acá: la pantalla, las alarmas y la voz
 * preguntan a este módulo qué está al día, pronto o vencido.
 */
object Rules {
    const val SOON_KM = 1000
    const val SOON_DAYS = 30
    const val SNOOZE_DAYS = 7L
    const val DEFAULT_KM_PER_DAY = 35.0
}

/** Algo que se vigila y puede avisar: un service o un papel. */
interface Trackable {
    val key: String
    val title: String
    val status: Status
    val urgencyDays: Int
    val snoozed: Boolean
    val headline: String
}

data class LastDone(val km: Int, val date: LocalDate, val estimated: Boolean)

data class ServiceStatus(
    override val key: String,
    override val title: String,
    override val status: Status,
    override val urgencyDays: Int,
    override val snoozed: Boolean,
    override val headline: String,
    val itemId: String,
    val kmLeft: Int?,
    val nextKm: Int?,
    val dueDate: LocalDate,
    val daysLeft: Int,
    val daysFromKm: Int?,
    val progress: Int,
    val last: LastDone,
    val sub: String,
    val intervalKm: Int?,
    val intervalMonths: Int,
) : Trackable

data class DocStatus(
    override val key: String,
    override val title: String,
    override val status: Status,
    override val urgencyDays: Int,
    override val snoozed: Boolean,
    override val headline: String,
    val docId: String,
    val kind: DocKind,
    val dueDate: LocalDate,
    val daysLeft: Int,
    val count: Int,
    val unit: String,
    val reminderDays: List<Int>,
    val estimated: Boolean,
) : Trackable

// ---- Odómetro ----

/** RN-13: el km actual es el mayor de las lecturas no borradas, no un número guardado aparte. */
fun CarState.currentKm(): Int = readings.filter { !it.deleted }.maxOfOrNull { it.km } ?: 0

fun CarState.liveExpenses(): List<Expense> = expenses.filter { !it.deleted }

/** Cargas de nafta con km y litros, de menor a mayor km. */
fun CarState.fuelFills(): List<Expense> = liveExpenses()
    .filter { it.category == ExpenseCategory.NAFTA && it.km != null && it.liters != null }
    .sortedBy { it.km }

/** RN-05: km por día entre la primera y la última carga; con menos de dos cargas, un valor inicial. */
fun CarState.kmPerDay(): Double {
    val fills = fuelFills()
    if (fills.size < 2) return Rules.DEFAULT_KM_PER_DAY
    val first = fills.first()
    val last = fills.last()
    val span = ChronoUnit.DAYS.between(first.date, last.date)
    return if (span > 0) maxOf(1.0, (last.km!! - first.km!!).toDouble() / span) else Rules.DEFAULT_KM_PER_DAY
}

/** Km estimados para un día, a partir de la última carga de nafta (VOZ-11). */
fun CarState.estimatedKm(on: LocalDate): Int {
    val lastFill = fuelFills().maxByOrNull { it.date } ?: return currentKm()
    val gap = maxOf(0L, ChronoUnit.DAYS.between(lastFill.date, on))
    return currentKm() + Math.round(kmPerDay() * gap).toInt()
}

// ---- Service ----

fun CarState.lastDone(item: ServiceItem): LastDone {
    val log = logs.filter { !it.deleted && it.itemId == item.id }
        .maxWithOrNull(compareBy<ServiceLog>({ it.date }, { it.km }))
    return if (log != null) LastDone(log.km, log.date, false) else LastDone(item.baseKm, item.baseDate, item.baseEstimated)
}

fun CarState.serviceStatus(item: ServiceItem, today: LocalDate): ServiceStatus {
    val km = currentKm()
    val perDay = kmPerDay()
    val last = lastDone(item)
    val intervalKm = item.intervalKm
    val kmLeft: Int? = if (intervalKm != null) last.km + intervalKm - km else null
    val due = last.date.plusMonths(item.intervalMonths.toLong())
    val daysLeft = ChronoUnit.DAYS.between(today, due).toInt()
    val daysFromKm: Int? = if (kmLeft != null) Math.round(kmLeft / perDay).toInt() else null

    // RN-02 y RN-06: vale lo que ocurra primero, por km o por fecha.
    val urgency = minOf(daysLeft, daysFromKm ?: Int.MAX_VALUE)
    val status = when {
        (kmLeft != null && kmLeft <= 0) || daysLeft <= 0 -> Status.LATE
        (kmLeft != null && kmLeft <= Rules.SOON_KM) || daysLeft <= Rules.SOON_DAYS -> Status.SOON
        else -> Status.OK
    }

    val elapsed = ChronoUnit.DAYS.between(last.date, today).toInt()
    val total = maxOf(1, elapsed + daysLeft)
    val fracTime = elapsed.toDouble() / total
    val fracKm = if (intervalKm != null) (km - last.km).toDouble() / intervalKm else 0.0
    val progress = Math.round(maxOf(fracTime, fracKm).coerceIn(0.0, 1.0) * 100).toInt()

    val kmFirst = kmLeft != null && daysFromKm != null && daysFromKm <= daysLeft
    val headline = when {
        kmLeft != null && kmLeft <= 0 -> "Te pasaste por ${Fmt.km(-kmLeft)}"
        daysLeft <= 0 -> "Venció hace ${Fmt.time(-daysLeft)}"
        kmFirst -> "Faltan ${Fmt.km(kmLeft)}"
        else -> "Faltan ${Fmt.time(daysLeft)}"
    }
    val sub = when {
        status == Status.LATE -> "Conviene hacerlo cuanto antes"
        kmFirst -> "A tu ritmo, alrededor del ${Fmt.dateShort(today.plusDays(daysFromKm.toLong()))}"
        else -> "Antes del ${Fmt.date(due)}"
    }.let { if (last.estimated) "Fecha estimada. $it" else it }

    return ServiceStatus(
        key = "svc:${item.id}",
        title = item.name,
        status = status,
        urgencyDays = urgency,
        snoozed = item.snoozedUntil?.let { today.isBefore(it) } == true,
        headline = headline,
        itemId = item.id,
        kmLeft = kmLeft,
        nextKm = intervalKm?.let { last.km + it },
        dueDate = due,
        daysLeft = daysLeft,
        daysFromKm = daysFromKm,
        progress = progress,
        last = last,
        sub = sub,
        intervalKm = intervalKm,
        intervalMonths = item.intervalMonths,
    )
}

// ---- Papeles ----

fun CarState.docStatus(doc: DocItem, today: LocalDate): DocStatus {
    val n = ChronoUnit.DAYS.between(today, doc.dueDate).toInt()
    val threshold = doc.reminderDays.maxOrNull() ?: 0
    val status = when {
        n < 0 -> Status.LATE
        n <= threshold -> Status.SOON
        else -> Status.OK
    }
    val headline = when {
        n < 0 -> "Venció hace ${Fmt.time(-n)}"
        n == 0 -> "Vence hoy"
        n == 1 -> "Vence mañana"
        else -> "Vence en ${Fmt.time(n)}"
    }
    val a = abs(n)
    val inDays = a <= 60
    val count = if (inDays) a else Math.round(a / 30.0).toInt()
    val unit = when {
        inDays && n < 0 -> "días tarde"
        inDays -> if (a == 1) "día" else "días"
        n < 0 -> "meses tarde"
        else -> "meses"
    }
    return DocStatus(
        key = "doc:${doc.id}",
        title = doc.kind.label,
        status = status,
        urgencyDays = n,
        snoozed = doc.snoozedUntil?.let { today.isBefore(it) } == true,
        headline = headline,
        docId = doc.id,
        kind = doc.kind,
        dueDate = doc.dueDate,
        daysLeft = n,
        count = count,
        unit = unit,
        reminderDays = doc.reminderDays,
        estimated = doc.estimated,
    )
}

fun CarState.serviceStatuses(today: LocalDate): List<ServiceStatus> =
    items.map { serviceStatus(it, today) }.sortedBy { it.urgencyDays }

fun CarState.docStatuses(today: LocalDate): List<DocStatus> =
    docs.map { docStatus(it, today) }.sortedBy { it.urgencyDays }

/** Todo lo vigilado, de lo más urgente a lo menos. */
fun CarState.allTracked(today: LocalDate): List<Trackable> =
    (serviceStatuses(today) + docStatuses(today)).sortedBy { it.urgencyDays }

/** Pendientes que piden atención: no están al día y no están pospuestos. */
fun CarState.pending(today: LocalDate): List<Trackable> =
    allTracked(today).filter { it.status != Status.OK && !it.snoozed }

// ---- Gastos y estadísticas ----

data class MonthSummary(
    val month: YearMonth,
    val totalCents: Long,
    val byCategory: List<Pair<ExpenseCategory, Long>>,
    val items: List<Expense>,
)

fun CarState.month(month: YearMonth): MonthSummary {
    val inMonth = liveExpenses().filter { YearMonth.from(it.date) == month }
    val byCategory = inMonth.groupBy { it.category }
        .map { (category, list) -> category to list.sumOf { it.amountCents } }
        .sortedByDescending { it.second }
    return MonthSummary(
        month = month,
        totalCents = inMonth.sumOf { it.amountCents },
        byCategory = byCategory,
        items = inMonth.sortedWith(compareByDescending<Expense> { it.date }.thenByDescending { it.id }),
    )
}

/** Los últimos [count] meses, el último es el de [today]. */
fun lastMonths(today: LocalDate, count: Int = 6): List<YearMonth> {
    val current = YearMonth.from(today)
    return (count - 1 downTo 0).map { current.minusMonths(it.toLong()) }
}

data class FuelStats(val kmPerLiter: Double?, val costPerKmCents: Double?)

/** RN-10 y RN-11. */
fun CarState.fuelStats(): FuelStats {
    val fills = fuelFills()
    if (fills.size < 2) return FuelStats(null, null)
    val distance = fills.last().km!! - fills.first().km!!
    if (distance <= 0) return FuelStats(null, null)
    val liters = fills.drop(1).sumOf { it.liters!! }
    val kmPerLiter = if (liters > 0) distance / liters else null
    val spent = liveExpenses().sumOf { it.amountCents }
    return FuelStats(kmPerLiter, spent.toDouble() / distance)
}

/** Texto del próximo service por km, para confirmar una carga (NAF-06). */
fun CarState.nextServiceByKmText(today: LocalDate): String {
    val next = serviceStatuses(today)
        .filter { it.kmLeft != null && it.kmLeft > 0 }
        .minByOrNull { it.kmLeft!! }
    return if (next == null) "Km actualizados" else "${next.title}: faltan ${Fmt.km(next.kmLeft!!)}"
}
