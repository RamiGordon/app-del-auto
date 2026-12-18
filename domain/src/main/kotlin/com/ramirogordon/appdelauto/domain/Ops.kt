package com.ramirogordon.appdelauto.domain

import java.time.LocalDate
import java.util.UUID

/**
 * Cambios sobre el estado. Cada función recibe el estado y devuelve uno nuevo: no hay nada que
 * "actualizar a medias", y deshacer es volver al estado anterior.
 */
object Ops {
    fun newId(): String = UUID.randomUUID().toString()

    /** RN-07: el odómetro nunca baja. */
    fun kmAllowed(state: CarState, km: Int): Boolean = km > 0 && km >= state.currentKm()

    private fun withReading(state: CarState, km: Int, date: LocalDate, source: Source): Pair<CarState, String?> {
        if (km <= state.currentKm()) return state to null
        val reading = OdometerReading(newId(), km, date, source)
        return state.copy(readings = state.readings + reading) to reading.id
    }

    /** NAF-05: la carga de nafta crea el gasto y la lectura de km juntos (RN-13). */
    fun addFuel(
        state: CarState,
        date: LocalDate,
        amountCents: Long,
        liters: Double,
        km: Int,
        source: Source = Source.MANUAL,
        phrase: String? = null,
        kmEstimated: Boolean = false,
    ): CarState {
        require(amountCents > 0 && liters > 0) { "Total y litros deben ser mayores a 0" }
        require(kmAllowed(state, km)) { "El km no puede ser menor al actual" }
        val (withKm, readingId) = withReading(state, km, date, source)
        val expense = Expense(
            id = newId(),
            category = ExpenseCategory.NAFTA,
            amountCents = amountCents,
            date = date,
            note = "Carga de nafta",
            liters = liters,
            km = km,
            source = source,
            phrase = phrase,
            kmEstimated = kmEstimated,
            readingId = readingId,
        )
        return withKm.copy(expenses = withKm.expenses + expense)
    }

    fun addExpense(
        state: CarState,
        date: LocalDate,
        category: ExpenseCategory,
        amountCents: Long,
        note: String = "",
        source: Source = Source.MANUAL,
        phrase: String? = null,
    ): CarState {
        require(amountCents > 0) { "El monto debe ser mayor a 0" }
        val expense = Expense(
            id = newId(),
            category = category,
            amountCents = amountCents,
            date = date,
            note = note.trim().ifEmpty { category.label },
            source = source,
            phrase = phrase,
        )
        return state.copy(expenses = state.expenses + expense)
    }

    fun addOdometer(state: CarState, date: LocalDate, km: Int, source: Source = Source.MANUAL): CarState {
        require(kmAllowed(state, km)) { "El km no puede ser menor al actual" }
        return withReading(state, km, date, source).first
    }

    /** SRV-06: reinicia el contador, suma el registro y crea el gasto si hubo costo (RN-08). */
    fun markServiceDone(
        state: CarState,
        itemId: String,
        date: LocalDate,
        km: Int,
        costCents: Long,
        shop: String = "",
        source: Source = Source.MANUAL,
    ): CarState {
        val item = state.items.first { it.id == itemId }
        require(kmAllowed(state, km)) { "El km no puede ser menor al actual" }
        val (withKm, readingId) = withReading(state, km, date, source)
        val log = ServiceLog(newId(), itemId, date, km, costCents, shop.trim())
        val expenses = if (costCents > 0) {
            withKm.expenses + Expense(
                id = newId(),
                category = ExpenseCategory.SERVICE,
                amountCents = costCents,
                date = date,
                note = item.name,
                km = km,
                source = source,
                readingId = readingId,
            )
        } else {
            withKm.expenses
        }
        return withKm.copy(
            logs = withKm.logs + log,
            expenses = expenses,
            items = withKm.items.map { if (it.id == itemId) it.copy(snoozedUntil = null) else it },
        )
    }

    /** DOC-08: el papel pasa a su próximo vencimiento y el gasto queda registrado. */
    fun markDocDone(
        state: CarState,
        docId: String,
        date: LocalDate,
        costCents: Long,
        nextDue: LocalDate,
    ): CarState {
        val doc = state.docs.first { it.id == docId }
        val docs = state.docs.map {
            if (it.id == docId) it.copy(dueDate = nextDue, snoozedUntil = null, estimated = false) else it
        }
        val expenses = if (costCents > 0) {
            state.expenses + Expense(
                id = newId(),
                category = doc.kind.category,
                amountCents = costCents,
                date = date,
                note = doc.kind.label,
            )
        } else {
            state.expenses
        }
        return state.copy(docs = docs, expenses = expenses)
    }

    /** RN-09: posponer oculta el pendiente por 7 días. */
    fun snoozeService(state: CarState, itemId: String, today: LocalDate): CarState = state.copy(
        items = state.items.map {
            if (it.id == itemId) it.copy(snoozedUntil = today.plusDays(Rules.SNOOZE_DAYS)) else it
        },
    )

    fun snoozeDoc(state: CarState, docId: String, today: LocalDate): CarState = state.copy(
        docs = state.docs.map {
            if (it.id == docId) it.copy(snoozedUntil = today.plusDays(Rules.SNOOZE_DAYS)) else it
        },
    )

    fun setServiceIntervalKm(state: CarState, itemId: String, km: Int): CarState = state.copy(
        items = state.items.map { if (it.id == itemId && it.intervalKm != null) it.copy(intervalKm = km.coerceAtLeast(1000)) else it },
    )

    fun setServiceIntervalMonths(state: CarState, itemId: String, months: Int): CarState = state.copy(
        items = state.items.map { if (it.id == itemId) it.copy(intervalMonths = months.coerceAtLeast(1)) else it },
    )

    fun toggleReminderDay(state: CarState, docId: String, day: Int): CarState = state.copy(
        docs = state.docs.map {
            if (it.id != docId) {
                it
            } else {
                val days = if (day in it.reminderDays) it.reminderDays - day else it.reminderDays + day
                it.copy(reminderDays = days.sortedDescending())
            }
        },
    )

    /** Completar o corregir el vencimiento: deja de ser una fecha supuesta. */
    fun setDocDueDate(state: CarState, docId: String, due: LocalDate): CarState = state.copy(
        docs = state.docs.map { if (it.id == docId) it.copy(dueDate = due, estimated = false, snoozedUntil = null) else it },
    )

    /** Corregir cuándo y a qué km fue el último service, mientras no haya registros en el historial. */
    fun setServiceBase(state: CarState, itemId: String, date: LocalDate, km: Int): CarState = state.copy(
        items = state.items.map {
            if (it.id == itemId) it.copy(baseDate = date, baseKm = km.coerceAtLeast(0), baseEstimated = false, snoozedUntil = null) else it
        },
    )

    fun setDocEveryMonths(state: CarState, docId: String, months: Int): CarState = state.copy(
        docs = state.docs.map { if (it.id == docId) it.copy(everyMonths = months.coerceAtLeast(1)) else it },
    )

    /** EST-08: borrar un movimiento también borra su lectura de km, y todo se recalcula. */
    fun deleteExpense(state: CarState, expenseId: String): CarState {
        val expense = state.expenses.firstOrNull { it.id == expenseId } ?: return state
        return state.copy(
            expenses = state.expenses.map { if (it.id == expenseId) it.copy(deleted = true) else it },
            readings = state.readings.map { if (it.id == expense.readingId) it.copy(deleted = true) else it },
        )
    }

    fun updateExpense(state: CarState, expenseId: String, amountCents: Long, note: String, date: LocalDate): CarState {
        require(amountCents > 0) { "El monto debe ser mayor a 0" }
        return state.copy(
            expenses = state.expenses.map {
                if (it.id == expenseId) it.copy(amountCents = amountCents, note = note.trim().ifEmpty { it.category.label }, date = date) else it
            },
        )
    }

    fun updateVehicle(state: CarState, transform: (Vehicle) -> Vehicle): CarState =
        state.copy(vehicle = transform(state.vehicle))
}
