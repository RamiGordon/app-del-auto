package com.ramirogordon.appdelauto.domain

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.LocalDate

/** Las fechas se guardan como texto AAAA-MM-DD para evitar corrimientos de zona horaria. */
object IsoDate : KSerializer<LocalDate> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("IsoDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

enum class FuelType(val label: String) { NAFTA("Nafta"), DIESEL("Diésel"), GNC("GNC") }

enum class ExpenseCategory(val label: String) {
    NAFTA("Nafta"),
    SEGURO("Seguro"),
    PATENTE("Patente"),
    SERVICE("Service"),
    COCHERA("Cochera"),
    PEAJE("Peaje"),
    LAVADO("Lavado"),
    MULTA("Multa"),
    VTV("VTV"),
    OTRO("Otro"),
    ;

    companion object {
        /** Categorías que se pueden elegir en "Otro gasto". Nafta y service tienen su propia carga. */
        val manual = listOf(COCHERA, SEGURO, PATENTE, PEAJE, LAVADO, MULTA, OTRO)
    }
}

/** Cómo se cargó un movimiento. La voz se suma en la etapa 4. */
enum class Source { MANUAL, VOICE, VOICE_LOCKED }

enum class Status { OK, SOON, LATE }

enum class DocKind(
    val label: String,
    val everyMonths: Int,
    val reminderDays: List<Int>,
    val verb: String,
    val verbDone: String,
    val category: ExpenseCategory,
) {
    PATENTE("Cuota de patente", 2, listOf(7, 1), "Ya la pagué", "pagada", ExpenseCategory.PATENTE),
    VTV("VTV", 12, listOf(30, 7, 1), "Ya la hice", "hecha", ExpenseCategory.VTV),
    SEGURO("Cuota del seguro", 1, listOf(3, 1), "Ya la pagué", "pagada", ExpenseCategory.SEGURO),
    MATAFUEGO("Matafuego", 12, listOf(30, 7), "Ya lo cambié", "cambiado", ExpenseCategory.OTRO),
    LICENCIA("Licencia de conducir", 60, listOf(30, 7, 1), "Ya la renové", "renovada", ExpenseCategory.OTRO),
    GNC("Oblea de GNC", 12, listOf(30, 7, 1), "Ya la renové", "renovada", ExpenseCategory.OTRO),
}

@Serializable
data class Vehicle(
    val id: String,
    val plate: String,
    val model: String,
    val year: Int,
    val fuel: FuelType = FuelType.NAFTA,
    val tankLiters: Int = 50,
    /** Al abrir la app: true = pantalla de voz, false = Inicio (VOZ-02). */
    val openOnVoice: Boolean = true,
    /** Cargar por voz sin desbloquear el celular (VOZ-31). */
    val allowLockedLoad: Boolean = true,
)

@Serializable
data class OdometerReading(
    val id: String,
    val km: Int,
    @Serializable(with = IsoDate::class) val date: LocalDate,
    val source: Source = Source.MANUAL,
    val deleted: Boolean = false,
)

@Serializable
data class Expense(
    val id: String,
    val category: ExpenseCategory,
    /** Los montos van en centavos como enteros. */
    val amountCents: Long,
    @Serializable(with = IsoDate::class) val date: LocalDate,
    val note: String = "",
    val liters: Double? = null,
    val km: Int? = null,
    val source: Source = Source.MANUAL,
    /** Frase reconocida, si se cargó por voz (VOZ-23). */
    val phrase: String? = null,
    val kmEstimated: Boolean = false,
    /** Lectura de km creada junto con este gasto, para deshacer y borrar juntos. */
    val readingId: String? = null,
    val deleted: Boolean = false,
)

@Serializable
data class ServiceItem(
    val id: String,
    val name: String,
    val intervalKm: Int?,
    val intervalMonths: Int,
    /** Último hecho conocido, mientras no haya registros en el historial. */
    val baseKm: Int,
    @Serializable(with = IsoDate::class) val baseDate: LocalDate,
    val baseEstimated: Boolean = false,
    @Serializable(with = IsoDate::class) val snoozedUntil: LocalDate? = null,
)

@Serializable
data class ServiceLog(
    val id: String,
    val itemId: String,
    @Serializable(with = IsoDate::class) val date: LocalDate,
    val km: Int,
    val costCents: Long = 0,
    val shop: String = "",
    val deleted: Boolean = false,
)

@Serializable
data class DocItem(
    val id: String,
    val kind: DocKind,
    @Serializable(with = IsoDate::class) val dueDate: LocalDate,
    val everyMonths: Int,
    val reminderDays: List<Int>,
    val estimated: Boolean = false,
    @Serializable(with = IsoDate::class) val snoozedUntil: LocalDate? = null,
)

@Serializable
data class CarState(
    val vehicle: Vehicle,
    val readings: List<OdometerReading> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val items: List<ServiceItem> = emptyList(),
    val logs: List<ServiceLog> = emptyList(),
    val docs: List<DocItem> = emptyList(),
    val schemaVersion: Int = 1,
)
