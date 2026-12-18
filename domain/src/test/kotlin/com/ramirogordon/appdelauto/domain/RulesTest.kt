package com.ramirogordon.appdelauto.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class RulesTest {
    private val today = LocalDate.of(2026, 11, 10)

    private fun vehicle() = Vehicle("v1", "AF 123 CD", "Peugeot 208", 2022, FuelType.NAFTA)

    private fun state(
        km: Int = 42_350,
        items: List<ServiceItem> = emptyList(),
        docs: List<DocItem> = emptyList(),
        expenses: List<Expense> = emptyList(),
    ) = CarState(
        vehicle = vehicle(),
        readings = listOf(OdometerReading("r1", km, LocalDate.of(2026, 11, 8))),
        items = items,
        docs = docs,
        expenses = expenses,
    )

    private fun item(
        id: String = "aceite",
        intervalKm: Int? = 10_000,
        months: Int = 12,
        baseKm: Int = 40_000,
        baseDate: LocalDate = LocalDate.of(2026, 9, 10),
        estimated: Boolean = false,
        snoozedUntil: LocalDate? = null,
    ) = ServiceItem(id, "Aceite y filtro", intervalKm, months, baseKm, baseDate, estimated, snoozedUntil)

    private fun fill(id: String, km: Int, date: LocalDate, liters: Double = 40.0, cents: Long = 6_000_000) = Expense(
        id = id, category = ExpenseCategory.NAFTA, amountCents = cents, date = date, liters = liters, km = km,
    )

    private fun doc(due: LocalDate, kind: DocKind = DocKind.VTV, days: List<Int> = listOf(30, 7, 1)) =
        DocItem("d-${kind.name}", kind, due, kind.everyMonths, days)

    // ---- Odómetro (RN-05, RN-13) ----

    @Test
    fun `km por dia usa un valor inicial con menos de dos cargas`() {
        assertEquals(35.0, state().kmPerDay(), 0.0001)
    }

    @Test
    fun `km por dia sale de la primera y la ultima carga`() {
        val s = state(expenses = listOf(
            fill("a", 40_000, LocalDate.of(2026, 10, 1)),
            fill("b", 42_000, LocalDate.of(2026, 10, 21)),
        ))
        assertEquals(100.0, s.kmPerDay(), 0.0001)
    }

    @Test
    fun `el km actual es el mayor de las lecturas no borradas`() {
        val s = state().copy(readings = listOf(
            OdometerReading("a", 40_000, today),
            OdometerReading("b", 42_000, today),
            OdometerReading("c", 45_000, today, deleted = true),
        ))
        assertEquals(42_000, s.currentKm())
    }

    @Test
    fun `km estimado suma el ritmo desde la ultima carga`() {
        val s = state(km = 42_000, expenses = listOf(
            fill("a", 40_000, LocalDate.of(2026, 10, 1)),
            fill("b", 42_000, LocalDate.of(2026, 10, 21)),
        ))
        assertEquals(42_200, s.estimatedKm(LocalDate.of(2026, 10, 23)))
        assertEquals(42_000, s.estimatedKm(LocalDate.of(2026, 10, 21)))
    }

    // ---- Service (RN-01 a RN-04, RN-06) ----

    @Test
    fun `service al dia`() {
        val st = state().serviceStatus(item(), today)
        assertEquals(Status.OK, st.status)
        assertEquals(7_650, st.kmLeft)
        assertEquals(304, st.daysLeft)
        assertEquals("Faltan 7.650 km", st.headline)
        assertEquals(50_000, st.nextKm)
    }

    @Test
    fun `service pronto por km a 950 km`() {
        val st = state().serviceStatus(item(baseKm = 33_300), today)
        assertEquals(Status.SOON, st.status)
        assertEquals("Faltan 950 km", st.headline)
    }

    @Test
    fun `service pronto justo en 1000 km`() {
        assertEquals(Status.SOON, state().serviceStatus(item(baseKm = 33_350), today).status)
        assertEquals(Status.OK, state().serviceStatus(item(baseKm = 33_351), today).status)
    }

    @Test
    fun `service vencido por km`() {
        val st = state().serviceStatus(item(baseKm = 30_000), today)
        assertEquals(Status.LATE, st.status)
        assertEquals("Te pasaste por 2.350 km", st.headline)
        assertEquals("Conviene hacerlo cuanto antes", st.sub)
    }

    @Test
    fun `service vencido por fecha`() {
        val st = state().serviceStatus(item(baseKm = 42_000, baseDate = LocalDate.of(2025, 10, 1)), today)
        assertEquals(Status.LATE, st.status)
        assertEquals(-40, st.daysLeft)
        assertEquals("Venció hace 40 días", st.headline)
    }

    @Test
    fun `item solo por fecha pronto a 21 dias`() {
        val battery = item(id = "bateria", intervalKm = null, months = 36, baseDate = LocalDate.of(2023, 12, 1))
        val st = state().serviceStatus(battery, today)
        assertEquals(Status.SOON, st.status)
        assertEquals(21, st.daysLeft)
        assertEquals("Faltan 21 días", st.headline)
        assertNull(st.kmLeft)
        assertNull(st.nextKm)
    }

    @Test
    fun `la urgencia es el menor entre dias por fecha y dias por km`() {
        val st = state().serviceStatus(item(), today)
        assertEquals(219, st.urgencyDays)
    }

    @Test
    fun `lo ultimo hecho sale del historial y no de la base estimada`() {
        val base = item(baseKm = 30_000, estimated = true)
        val s = state(items = listOf(base)).copy(
            logs = listOf(ServiceLog("l1", "aceite", LocalDate.of(2026, 11, 1), 42_000)),
        )
        val st = s.serviceStatus(base, today)
        assertEquals(42_000, st.last.km)
        assertFalse(st.last.estimated)
        assertEquals(Status.OK, st.status)
    }

    @Test
    fun `fecha estimada se avisa en el texto`() {
        val st = state().serviceStatus(item(estimated = true), today)
        assertTrue(st.sub.startsWith("Fecha estimada."))
    }

    @Test
    fun `tiempo en dias hasta 60 y en meses despues`() {
        assertEquals("1 día", Fmt.time(1))
        assertEquals("60 días", Fmt.time(60))
        assertEquals("2 meses", Fmt.time(61))
        assertEquals("2 meses", Fmt.time(66))
        assertEquals("4 meses", Fmt.time(111))
    }

    // ---- Papeles (RN-04) ----

    @Test
    fun `papel pronto dentro de la mayor anticipacion`() {
        val st = state().docStatus(doc(LocalDate.of(2026, 11, 22)), today)
        assertEquals(Status.SOON, st.status)
        assertEquals("Vence en 12 días", st.headline)
        assertEquals(12, st.count)
        assertEquals("días", st.unit)
    }

    @Test
    fun `papel vencido muestra los dias de atraso`() {
        val st = state().docStatus(doc(LocalDate.of(2026, 11, 9)), today)
        assertEquals(Status.LATE, st.status)
        assertEquals("Venció hace 1 día", st.headline)
        assertEquals(1, st.count)
        assertEquals("días tarde", st.unit)
    }

    @Test
    fun `papel que vence hoy y mañana`() {
        assertEquals("Vence hoy", state().docStatus(doc(today), today).headline)
        assertEquals("Vence mañana", state().docStatus(doc(today.plusDays(1)), today).headline)
    }

    @Test
    fun `papel lejano esta al dia y cuenta en meses`() {
        val st = state().docStatus(doc(LocalDate.of(2027, 3, 1)), today)
        assertEquals(Status.OK, st.status)
        assertEquals("Vence en 4 meses", st.headline)
        assertEquals(4, st.count)
        assertEquals("meses", st.unit)
    }

    @Test
    fun `papel muy vencido cuenta meses de atraso`() {
        val st = state().docStatus(doc(LocalDate.of(2026, 8, 10)), today)
        assertEquals("Venció hace 3 meses", st.headline)
        assertEquals(3, st.count)
        assertEquals("meses tarde", st.unit)
    }

    // ---- Posponer (RN-09) y pendientes ----

    @Test
    fun `posponer oculta el pendiente por siete dias`() {
        val s = Ops.snoozeService(state(items = listOf(item(baseKm = 30_000))), "aceite", today)
        assertTrue(s.serviceStatus(s.items.first(), today).snoozed)
        assertTrue(s.pending(today).isEmpty())
        assertFalse(s.serviceStatus(s.items.first(), today.plusDays(7)).snoozed)
        assertEquals(1, s.pending(today.plusDays(7)).size)
    }

    @Test
    fun `los pendientes van de lo mas urgente a lo menos y sin los que estan al dia`() {
        val s = state(
            items = listOf(item(id = "aceite", baseKm = 33_300), item(id = "service", baseKm = 40_000)),
            docs = listOf(doc(LocalDate.of(2026, 11, 22)), doc(LocalDate.of(2027, 3, 1), DocKind.MATAFUEGO)),
        )
        val keys = s.pending(today).map { it.key }
        // La VTV vence en 12 días; el aceite llegaría en unos 27 (950 km a 35 km por día).
        assertEquals(listOf("doc:d-VTV", "svc:aceite"), keys)
    }

    // ---- Cambios (RN-07, RN-08, RN-13) ----

    @Test
    fun `cargar nafta crea el gasto y sube el km`() {
        val s = Ops.addFuel(state(), today, 7_200_000, 40.0, 42_800)
        assertEquals(42_800, s.currentKm())
        assertEquals(1, s.expenses.size)
        assertEquals(2, s.readings.size)
    }

    @Test
    fun `el km no puede bajar`() {
        assertFalse(Ops.kmAllowed(state(), 42_000))
        try {
            Ops.addFuel(state(), today, 7_200_000, 40.0, 42_000)
            fail("Tenía que rechazar un km menor al actual")
        } catch (e: IllegalArgumentException) {
            // esperado
        }
    }

    @Test
    fun `borrar la carga revierte el km`() {
        val loaded = Ops.addFuel(state(), today, 7_200_000, 40.0, 42_800)
        val undone = Ops.deleteExpense(loaded, loaded.expenses.first().id)
        assertEquals(42_350, undone.currentKm())
        assertTrue(undone.liveExpenses().isEmpty())
    }

    @Test
    fun `marcar un service como hecho reinicia el contador y crea el gasto`() {
        val s0 = state(items = listOf(item(baseKm = 30_000)))
        val s1 = Ops.markServiceDone(s0, "aceite", today, 42_400, 13_500_000, "Lubricentro")
        val st = s1.serviceStatus(s1.items.first(), today)
        assertEquals(Status.OK, st.status)
        assertEquals(52_400, st.nextKm)
        assertEquals(1, s1.logs.size)
        assertEquals(ExpenseCategory.SERVICE, s1.expenses.single().category)
        assertEquals(13_500_000L, s1.expenses.single().amountCents)
    }

    @Test
    fun `marcar un papel como hecho pasa al proximo vencimiento y registra el gasto`() {
        val s0 = state(docs = listOf(doc(LocalDate.of(2026, 11, 16), DocKind.PATENTE, listOf(7, 1))))
        val s1 = Ops.markDocDone(s0, "d-PATENTE", today, 6_600_000, LocalDate.of(2027, 1, 16))
        assertEquals(LocalDate.of(2027, 1, 16), s1.docs.single().dueDate)
        assertEquals(ExpenseCategory.PATENTE, s1.expenses.single().category)
    }

    @Test
    fun `los avisos de un papel se activan y desactivan`() {
        val s0 = state(docs = listOf(doc(LocalDate.of(2026, 12, 1), DocKind.VTV, listOf(30, 7, 1))))
        val s1 = Ops.toggleReminderDay(s0, "d-VTV", 15)
        assertEquals(listOf(30, 15, 7, 1), s1.docs.single().reminderDays)
        assertEquals(listOf(15, 7, 1), Ops.toggleReminderDay(s1, "d-VTV", 30).docs.single().reminderDays)
    }

    @Test
    fun `los intervalos tienen minimo`() {
        val s = state(items = listOf(item()))
        assertEquals(1_000, Ops.setServiceIntervalKm(s, "aceite", 10).items.single().intervalKm)
        assertEquals(1, Ops.setServiceIntervalMonths(s, "aceite", 0).items.single().intervalMonths)
    }

    // ---- Estadísticas (RN-10, RN-11) ----

    @Test
    fun `consumo y costo por km`() {
        val s = state(km = 42_000, expenses = listOf(
            fill("a", 40_000, LocalDate.of(2026, 10, 1)),
            fill("b", 41_000, LocalDate.of(2026, 10, 11)),
            fill("c", 42_000, LocalDate.of(2026, 10, 21)),
        ))
        val stats = s.fuelStats()
        assertEquals(25.0, stats.kmPerLiter!!, 0.0001)
        assertEquals(9_000.0, stats.costPerKmCents!!, 0.0001)
    }

    @Test
    fun `sin datos suficientes no hay estadisticas`() {
        val stats = state().fuelStats()
        assertNull(stats.kmPerLiter)
        assertNull(stats.costPerKmCents)
    }

    @Test
    fun `resumen del mes ordena las categorias de mayor a menor`() {
        val s = state(expenses = listOf(
            Expense("1", ExpenseCategory.COCHERA, 12_000_000, LocalDate.of(2026, 11, 1)),
            Expense("2", ExpenseCategory.PEAJE, 420_000, LocalDate.of(2026, 11, 7)),
            Expense("3", ExpenseCategory.COCHERA, 11_000_000, LocalDate.of(2026, 10, 1)),
            Expense("4", ExpenseCategory.PEAJE, 100, LocalDate.of(2026, 11, 8), deleted = true),
        ))
        val m = s.month(YearMonth.of(2026, 11))
        assertEquals(12_420_000L, m.totalCents)
        assertEquals(listOf(ExpenseCategory.COCHERA, ExpenseCategory.PEAJE), m.byCategory.map { it.first })
        assertEquals(2, m.items.size)
    }

    @Test
    fun `los ultimos seis meses terminan en el actual`() {
        val months = lastMonths(today)
        assertEquals(YearMonth.of(2026, 6), months.first())
        assertEquals(YearMonth.of(2026, 11), months.last())
        assertEquals(6, months.size)
    }

    @Test
    fun `texto del proximo service por km`() {
        val s = state(items = listOf(item(id = "a", baseKm = 33_300), item(id = "b", baseKm = 40_000)))
        assertEquals("Aceite y filtro: faltan 950 km", s.nextServiceByKmText(today))
        assertEquals("Km actualizados", state().nextServiceByKmText(today))
    }

    // ---- Formatos ----

    @Test
    fun `formatos de numeros y fechas`() {
        assertEquals("999", Fmt.int(999))
        assertEquals("42.350", Fmt.int(42_350))
        assertEquals("1.234.567", Fmt.int(1_234_567))
        assertEquals("$ 72.000", Fmt.pesos(7_200_000))
        assertEquals("$ 2", Fmt.pesos(150))
        assertEquals("41,5", Fmt.liters(41.5))
        assertEquals("40", Fmt.liters(40.0))
        assertEquals("10 nov 2026", Fmt.date(today))
        assertEquals("10 nov", Fmt.dateShort(today))
    }

    @Test
    fun `lectura de lo que se escribe`() {
        assertEquals(42_350, Parse.int("42.350 km"))
        assertEquals(7_200_000L, Parse.pesosToCents("72.000"))
        assertEquals(40.5, Parse.decimal("40,5"), 0.0001)
        assertEquals(0, Parse.int(""))
    }

    // ---- Alta ----

    private fun input(oil: OilAnswer = OilAnswer.JUST_NOW, fuel: FuelType = FuelType.NAFTA, vtv: LocalDate? = LocalDate.of(2026, 11, 22)) =
        OnboardingInput(" af 123 cd ", "Peugeot 208", 2022, 42_350, fuel, vtv, LocalDate.of(2026, 12, 5), LocalDate.of(2026, 11, 16), LocalDate.of(2028, 6, 3), oil)

    @Test
    fun `el alta crea el auto, los items y los papeles`() {
        val s = Onboarding.create(input(), today)
        assertEquals("AF 123 CD", s.vehicle.plate)
        assertEquals(42_350, s.currentKm())
        assertEquals(9, s.items.size)
        assertEquals(5, s.docs.size)
        assertTrue(s.items.any { it.id == "cubiertas" })
    }

    @Test
    fun `con GNC se suma la oblea`() {
        val s = Onboarding.create(input(fuel = FuelType.GNC), today)
        assertEquals(6, s.docs.size)
        assertTrue(s.docs.any { it.kind == DocKind.GNC })
    }

    @Test
    fun `aceite recien cambiado cuenta desde hoy sin estimar`() {
        val oil = Onboarding.create(input(OilAnswer.JUST_NOW), today).items.first { it.id == "aceite" }
        assertEquals(today, oil.baseDate)
        assertEquals(42_350, oil.baseKm)
        assertFalse(oil.baseEstimated)
    }

    @Test
    fun `aceite hace unos meses se estima`() {
        val oil = Onboarding.create(input(OilAnswer.MONTHS_AGO), today).items.first { it.id == "aceite" }
        assertEquals(LocalDate.of(2026, 7, 10), oil.baseDate)
        assertEquals(38_150, oil.baseKm)
        assertTrue(oil.baseEstimated)
    }

    @Test
    fun `aceite que no se recuerda cuenta desde hoy y queda estimado`() {
        val oil = Onboarding.create(input(OilAnswer.UNKNOWN), today).items.first { it.id == "aceite" }
        assertEquals(today, oil.baseDate)
        assertTrue(oil.baseEstimated)
    }

    @Test
    fun `un vencimiento en blanco queda estimado`() {
        val vtv = Onboarding.create(input(vtv = null), today).docs.first { it.kind == DocKind.VTV }
        assertTrue(vtv.estimated)
        assertEquals(today.plusMonths(12), vtv.dueDate)
    }
}
