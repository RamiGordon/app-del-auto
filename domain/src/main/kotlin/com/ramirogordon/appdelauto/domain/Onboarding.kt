package com.ramirogordon.appdelauto.domain

import java.time.LocalDate

enum class OilAnswer { JUST_NOW, MONTHS_AGO, UNKNOWN }

/** Lo que se pregunta en el alta (ALT-01 a ALT-09). Las fechas en blanco quedan como estimadas. */
data class OnboardingInput(
    val plate: String,
    val model: String,
    val year: Int,
    val km: Int,
    val fuel: FuelType,
    val vtv: LocalDate?,
    val insurance: LocalDate?,
    val plateTax: LocalDate?,
    val license: LocalDate?,
    val oil: OilAnswer,
    val tankLiters: Int = 50,
)

private data class ServiceDef(val id: String, val name: String, val intervalKm: Int?, val months: Int)

/** Ítems y valores iniciales; son editables y conviene validarlos con el manual del auto. */
private val serviceDefs = listOf(
    ServiceDef("aceite", "Aceite y filtro", 10_000, 12),
    ServiceDef("alineacion", "Alineación y balanceo", 10_000, 12),
    ServiceDef("service", "Service general", 15_000, 12),
    ServiceDef("habitaculo", "Filtro de habitáculo", 15_000, 12),
    ServiceDef("aire", "Filtro de aire", 20_000, 24),
    ServiceDef("frenos", "Pastillas de freno", 30_000, 36),
    ServiceDef("cubiertas", "Cambio de cubiertas", 40_000, 48),
    ServiceDef("bateria", "Batería", null, 36),
    ServiceDef("correa", "Correa de distribución", 60_000, 60),
)

object Onboarding {
    /** "Hace unos meses" se toma como 4 meses, con el km que se haría a ritmo normal. */
    private const val MONTHS_AGO = 4L

    fun create(input: OnboardingInput, today: LocalDate): CarState {
        val vehicle = Vehicle(
            id = Ops.newId(),
            plate = input.plate.trim().uppercase(),
            model = input.model.trim(),
            year = input.year,
            fuel = input.fuel,
            tankLiters = input.tankLiters,
        )
        val reading = OdometerReading(Ops.newId(), input.km, today)

        val items = serviceDefs.map { def ->
            val baseDate: LocalDate
            val baseKm: Int
            val estimated: Boolean
            if (def.id == "aceite" && input.oil == OilAnswer.JUST_NOW) {
                baseDate = today; baseKm = input.km; estimated = false
            } else if (def.id == "aceite" && input.oil == OilAnswer.MONTHS_AGO) {
                baseDate = today.minusMonths(MONTHS_AGO)
                baseKm = (input.km - Math.round(Rules.DEFAULT_KM_PER_DAY * MONTHS_AGO * 30).toInt()).coerceAtLeast(0)
                estimated = true
            } else {
                // Sin dato: se cuenta desde hoy y queda marcado como estimado (ALT-05).
                baseDate = today; baseKm = input.km; estimated = true
            }
            ServiceItem(def.id, def.name, def.intervalKm, def.months, baseKm, baseDate, estimated)
        }

        fun doc(kind: DocKind, due: LocalDate?) = DocItem(
            id = Ops.newId(),
            kind = kind,
            dueDate = due ?: today.plusMonths(kind.everyMonths.toLong()),
            everyMonths = kind.everyMonths,
            reminderDays = kind.reminderDays,
            estimated = due == null,
        )

        val docs = buildList {
            add(doc(DocKind.PATENTE, input.plateTax))
            add(doc(DocKind.VTV, input.vtv))
            add(doc(DocKind.SEGURO, input.insurance))
            add(doc(DocKind.MATAFUEGO, null))
            add(doc(DocKind.LICENCIA, input.license))
            if (input.fuel == FuelType.GNC) add(doc(DocKind.GNC, null))
        }

        return CarState(vehicle = vehicle, readings = listOf(reading), items = items, docs = docs)
    }
}
