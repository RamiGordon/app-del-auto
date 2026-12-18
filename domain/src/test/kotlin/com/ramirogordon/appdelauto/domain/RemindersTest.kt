package com.ramirogordon.appdelauto.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RemindersTest {
    private val today = LocalDate.of(2026, 11, 10)

    private fun base(
        docs: List<DocItem> = emptyList(),
        items: List<ServiceItem> = emptyList(),
        km: Int = 42_350,
        expenses: List<Expense> = emptyList(),
    ) = CarState(
        vehicle = Vehicle("v", "AF 123 CD", "Peugeot 208", 2022),
        readings = listOf(OdometerReading("r", km, LocalDate.of(2026, 11, 8))),
        docs = docs,
        items = items,
        expenses = expenses,
    )

    private fun vtv(due: LocalDate, days: List<Int> = listOf(30, 7, 1), snoozed: LocalDate? = null) =
        DocItem("vtv", DocKind.VTV, due, 12, days, snoozedUntil = snoozed)

    @Test
    fun `un papel pronto avisa una sola vez`() {
        val s = base(docs = listOf(vtv(LocalDate.of(2026, 11, 22))))
        val first = Reminders.evaluate(s, today, emptyMap())
        assertEquals(1, first.alerts.size)
        assertEquals("VTV", first.alerts.single().title)
        assertEquals("Vence en 12 días", first.alerts.single().text)

        val second = Reminders.evaluate(s, today.plusDays(1), first.memory)
        assertTrue(second.alerts.isEmpty())
    }

    @Test
    fun `avisa de nuevo al cruzar la siguiente anticipacion y al vencer`() {
        val s = base(docs = listOf(vtv(LocalDate.of(2026, 11, 22))))
        var memory = Reminders.evaluate(s, today, emptyMap()).memory

        val at7 = Reminders.evaluate(s, LocalDate.of(2026, 11, 15), memory)
        assertEquals("Vence en 7 días", at7.alerts.single().text)
        memory = at7.memory

        val at1 = Reminders.evaluate(s, LocalDate.of(2026, 11, 21), memory)
        assertEquals("Vence mañana", at1.alerts.single().text)
        memory = at1.memory

        val late = Reminders.evaluate(s, LocalDate.of(2026, 11, 23), memory)
        assertEquals("Venció hace 1 día", late.alerts.single().text)
        memory = late.memory

        // Lo vencido avisa una sola vez.
        assertTrue(Reminders.evaluate(s, LocalDate.of(2026, 12, 20), memory).alerts.isEmpty())
    }

    @Test
    fun `una fecha supuesta no avisa hasta que la persona la completa`() {
        val guessed = vtv(LocalDate.of(2026, 11, 22)).copy(estimated = true)
        val s = base(docs = listOf(guessed))
        assertTrue(Reminders.evaluate(s, today, emptyMap()).alerts.isEmpty())

        val fixed = Ops.setDocDueDate(s, "vtv", LocalDate.of(2026, 11, 22))
        assertEquals(1, Reminders.evaluate(fixed, today, emptyMap()).alerts.size)
    }

    @Test
    fun `corregir el ultimo service saca la marca de estimado`() {
        val item = ServiceItem("aceite", "Aceite y filtro", 10_000, 12, 42_350, today, baseEstimated = true)
        val s = Ops.setServiceBase(base(items = listOf(item)), "aceite", LocalDate.of(2026, 5, 1), 36_000)
        val st = s.serviceStatus(s.items.single(), today)
        assertEquals(36_000, st.last.km)
        assertEquals(LocalDate.of(2026, 5, 1), st.last.date)
        assertTrue(!st.last.estimated)
        assertEquals(3_650, st.kmLeft)
    }

    @Test
    fun `un papel lejano no avisa`() {
        val s = base(docs = listOf(vtv(LocalDate.of(2027, 3, 1))))
        assertTrue(Reminders.evaluate(s, today, emptyMap()).alerts.isEmpty())
    }

    @Test
    fun `al marcar un papel como hecho se rearma para el proximo ciclo`() {
        val s0 = base(docs = listOf(vtv(LocalDate.of(2026, 11, 22))))
        val memory = Reminders.evaluate(s0, today, emptyMap()).memory
        val s1 = Ops.markDocDone(s0, "vtv", today, 0, LocalDate.of(2027, 11, 22))

        assertTrue(Reminders.evaluate(s1, today, memory).alerts.isEmpty())
        val nextYear = Reminders.evaluate(s1, LocalDate.of(2027, 10, 25), memory)
        assertEquals(1, nextYear.alerts.size)
    }

    @Test
    fun `un pendiente pospuesto no avisa hasta que pasa la pausa`() {
        val s = base(docs = listOf(vtv(LocalDate.of(2026, 11, 22), snoozed = today.plusDays(7))))
        assertTrue(Reminders.evaluate(s, today, emptyMap()).alerts.isEmpty())
        assertEquals(1, Reminders.evaluate(s, today.plusDays(7), emptyMap()).alerts.size)
    }

    @Test
    fun `solo avisa los dias que la persona eligio`() {
        val s = base(docs = listOf(vtv(LocalDate.of(2026, 11, 22), days = listOf(7))))
        assertTrue(Reminders.evaluate(s, today, emptyMap()).alerts.isEmpty())
        assertEquals(1, Reminders.evaluate(s, LocalDate.of(2026, 11, 16), emptyMap()).alerts.size)
    }

    @Test
    fun `un service avisa cuando faltan 1000 km y al vencer`() {
        val item = ServiceItem("aceite", "Aceite y filtro", 10_000, 12, 33_300, LocalDate.of(2026, 9, 10))
        val s = base(items = listOf(item))
        val soon = Reminders.evaluate(s, today, emptyMap())
        assertEquals("Aceite y filtro", soon.alerts.single().title)
        assertEquals("Faltan 950 km", soon.alerts.single().text)
        assertTrue(Reminders.evaluate(s, today, soon.memory).alerts.isEmpty())

        val pasado = base(items = listOf(item), km = 43_500)
        val late = Reminders.evaluate(pasado, today, soon.memory)
        assertEquals("Te pasaste por 200 km", late.alerts.single().text)
    }

    @Test
    fun `un service avisa con los km estimados aunque no se hayan anotado`() {
        // 1.150 km restantes con el km anotado; a 100 km por día, 2 días después ya son 950.
        val item = ServiceItem("aceite", "Aceite y filtro", 10_000, 12, 33_200, LocalDate.of(2026, 9, 10))
        val fills = listOf(
            Expense("a", ExpenseCategory.NAFTA, 6_000_000, LocalDate.of(2026, 10, 1), liters = 40.0, km = 40_000),
            Expense("b", ExpenseCategory.NAFTA, 6_000_000, LocalDate.of(2026, 10, 21), liters = 40.0, km = 42_000),
        )
        val s = base(items = listOf(item), km = 42_000, expenses = fills)
        val sameDay = Reminders.evaluate(s, LocalDate.of(2026, 10, 21), emptyMap())
        assertTrue(sameDay.alerts.isEmpty())
        val twoDaysLater = Reminders.evaluate(s, LocalDate.of(2026, 10, 23), emptyMap())
        assertEquals(1, twoDaysLater.alerts.size)
    }

    @Test
    fun `la alarma es a las 12 hora de Argentina`() {
        val ba = ReminderClock.zone
        fun at(h: Int, m: Int = 0) = java.time.ZonedDateTime.of(2026, 11, 10, h, m, 0, 0, ba)
        assertEquals(at(12), ReminderClock.nextAlarm(at(9)))
        assertEquals(at(12).plusDays(1), ReminderClock.nextAlarm(at(12)))
        assertEquals(at(12).plusDays(1), ReminderClock.nextAlarm(at(15, 30)))
        // 14:00 UTC son las 11:00 en Argentina: todavía falta para las 12.
        val utc = java.time.ZonedDateTime.of(2026, 11, 10, 14, 0, 0, 0, java.time.ZoneOffset.UTC)
        assertEquals(at(12), ReminderClock.nextAlarm(utc))
    }

    @Test
    fun `la memoria olvida lo que ya no existe`() {
        val s = base()
        val result = Reminders.evaluate(s, today, mapOf("doc:viejo" to "x#d7"))
        assertTrue(result.memory.isEmpty())
    }
}
