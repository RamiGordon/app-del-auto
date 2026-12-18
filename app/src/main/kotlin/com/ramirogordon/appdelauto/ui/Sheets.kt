package com.ramirogordon.appdelauto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ramirogordon.appdelauto.domain.CarState
import com.ramirogordon.appdelauto.domain.ExpenseCategory
import com.ramirogordon.appdelauto.domain.Fmt
import com.ramirogordon.appdelauto.domain.Ops
import com.ramirogordon.appdelauto.domain.Parse
import com.ramirogordon.appdelauto.domain.currentKm
import com.ramirogordon.appdelauto.domain.nextServiceByKmText
import java.time.LocalDate
import java.util.Locale

sealed interface Sheet {
    data object Menu : Sheet
    data object PickService : Sheet
    data object Fuel : Sheet
    data object Expense : Sheet
    data object Km : Sheet
    data class ServiceDone(val id: String) : Sheet
    data class DocDone(val id: String) : Sheet
    data class EditLast(val id: String) : Sheet
    data class EditExpense(val id: String) : Sheet
}

private typealias Mutate = ((CarState) -> CarState) -> Unit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetHost(
    sheet: Sheet,
    s: CarState,
    today: LocalDate,
    mutate: Mutate,
    notify: (String) -> Unit,
    openSheet: (Sheet?) -> Unit,
    close: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.White,
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (sheet) {
                Sheet.Menu -> MenuSheet(openSheet)
                Sheet.PickService -> PickServiceSheet(s, openSheet)
                Sheet.Fuel -> FuelSheet(s, today, mutate, notify, close)
                Sheet.Expense -> ExpenseSheet(today, mutate, notify, close)
                Sheet.Km -> KmSheet(s, today, mutate, notify, close)
                is Sheet.ServiceDone -> ServiceDoneSheet(s, sheet.id, today, mutate, notify, close)
                is Sheet.DocDone -> DocDoneSheet(s, sheet.id, today, mutate, notify, close)
                is Sheet.EditLast -> EditLastSheet(s, sheet.id, today, mutate, notify, close)
                is Sheet.EditExpense -> EditExpenseSheet(s, sheet.id, mutate, notify, close)
            }
        }
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun MenuOption(text: String, primary: Boolean = false, onClick: () -> Unit) {
    if (primary) PrimaryButton(text, onClick, Modifier.fillMaxWidth()) else SecondaryButton(text, onClick, Modifier.fillMaxWidth())
}

@Composable
private fun MenuSheet(openSheet: (Sheet?) -> Unit) {
    SheetTitle("¿Qué querés cargar?")
    MenuOption("Cargué nafta", primary = true) { openSheet(Sheet.Fuel) }
    MenuOption("Hice un service") { openSheet(Sheet.PickService) }
    MenuOption("Otro gasto") { openSheet(Sheet.Expense) }
    MenuOption("Anotar km") { openSheet(Sheet.Km) }
}

@Composable
private fun PickServiceSheet(s: CarState, openSheet: (Sheet?) -> Unit) {
    SheetTitle("¿Qué le hiciste?")
    s.items.forEach { item -> MenuOption(item.name) { openSheet(Sheet.ServiceDone(item.id)) } }
}

private fun kmError(s: CarState, km: Int): String? =
    if (km > 0 && !Ops.kmAllowed(s, km)) "No puede ser menor que ${Fmt.km(s.currentKm())}" else null

@Composable
private fun FuelSheet(s: CarState, today: LocalDate, mutate: Mutate, notify: (String) -> Unit, close: () -> Unit) {
    var total by rememberSaveable { mutableStateOf("") }
    var liters by rememberSaveable { mutableStateOf("") }
    var km by rememberSaveable { mutableStateOf(s.currentKm().toString()) }
    var date by remember { mutableStateOf(today) }
    val cents = Parse.pesosToCents(total)
    val l = Parse.decimal(liters)
    val k = Parse.int(km)
    val error = kmError(s, k)
    val valid = cents > 0 && l > 0 && error == null && k > 0
    val hint = if (valid) {
        val perLiter = Fmt.pesos(Math.round(cents / l)) + " por litro"
        val dist = k - s.currentKm()
        if (dist > 0) perLiter + " · " + String.format(Locale.forLanguageTag("es-AR"), "%.1f km/l", dist / l) else perLiter
    } else {
        null
    }

    SheetTitle("Cargué nafta")
    Field("Total pagado ($)", total, { total = it.filter(Char::isDigit).take(9) }, keyboard = KeyboardType.Number)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Field("Litros", liters, { liters = it.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(6) }, Modifier.weight(1f), KeyboardType.Decimal)
        Field("Km del tablero", km, { km = it.filter(Char::isDigit).take(7) }, Modifier.weight(1f), KeyboardType.Number, error = error)
    }
    DateField("Fecha", date, { date = it })
    hint?.let { Hint(it) }
    PrimaryButton("Guardar", {
        val next = Ops.addFuel(s, date, cents, l, k)
        mutate { Ops.addFuel(it, date, cents, l, k) }
        notify("Guardado. ${next.nextServiceByKmText(today)}")
        close()
    }, Modifier.fillMaxWidth(), enabled = valid)
}

@Composable
private fun ExpenseSheet(today: LocalDate, mutate: Mutate, notify: (String) -> Unit, close: () -> Unit) {
    var category by rememberSaveable { mutableStateOf(ExpenseCategory.COCHERA.name) }
    var amount by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var date by remember { mutableStateOf(today) }
    val cents = Parse.pesosToCents(amount)

    SheetTitle("Otro gasto")
    ChoiceFlow {
        ExpenseCategory.manual.forEach { c -> ChoiceChip(c.label, category == c.name, { category = c.name }) }
    }
    Field("Monto ($)", amount, { amount = it.filter(Char::isDigit).take(9) }, keyboard = KeyboardType.Number)
    Field("Nota (opcional)", note, { note = it.take(60) })
    DateField("Fecha", date, { date = it })
    PrimaryButton("Guardar", {
        mutate { Ops.addExpense(it, date, ExpenseCategory.valueOf(category), cents, note) }
        notify("Gasto guardado")
        close()
    }, Modifier.fillMaxWidth(), enabled = cents > 0)
}

@Composable
private fun KmSheet(s: CarState, today: LocalDate, mutate: Mutate, notify: (String) -> Unit, close: () -> Unit) {
    var km by rememberSaveable { mutableStateOf(s.currentKm().toString()) }
    val k = Parse.int(km)
    val error = kmError(s, k)
    val valid = k > 0 && error == null

    SheetTitle("¿Cuántos km marca?")
    Field(
        "Km del tablero", km, { km = it.filter(Char::isDigit).take(7) },
        keyboard = KeyboardType.Number, error = error,
        hint = if (error == null) "Con esto recalculamos tus próximos service" else null,
    )
    PrimaryButton("Guardar", {
        val next = Ops.addOdometer(s, today, k)
        mutate { Ops.addOdometer(it, today, k) }
        notify(next.nextServiceByKmText(today))
        close()
    }, Modifier.fillMaxWidth(), enabled = valid)
}

@Composable
private fun ServiceDoneSheet(s: CarState, itemId: String, today: LocalDate, mutate: Mutate, notify: (String) -> Unit, close: () -> Unit) {
    val item = s.items.firstOrNull { it.id == itemId } ?: return
    var km by rememberSaveable { mutableStateOf(s.currentKm().toString()) }
    var cost by rememberSaveable { mutableStateOf("") }
    var shop by rememberSaveable { mutableStateOf("") }
    var date by remember { mutableStateOf(today) }
    val k = Parse.int(km)
    val error = kmError(s, k)
    val cents = Parse.pesosToCents(cost)

    SheetTitle("${item.name}: hecho")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Field("Km del tablero", km, { km = it.filter(Char::isDigit).take(7) }, Modifier.weight(1f), KeyboardType.Number, error = error)
        Field("Costo ($)", cost, { cost = it.filter(Char::isDigit).take(9) }, Modifier.weight(1f), KeyboardType.Number)
    }
    Field("Taller (opcional)", shop, { shop = it.take(40) })
    DateField("Fecha", date, { date = it })
    PrimaryButton("Guardar", {
        mutate { Ops.markServiceDone(it, itemId, date, k, cents, shop) }
        notify(item.intervalKm?.let { "Listo. El próximo, a los ${Fmt.int(k + it)} km" } ?: "Listo. Te avisamos cuando toque")
        close()
    }, Modifier.fillMaxWidth(), enabled = k > 0 && error == null)
}

/** Para service que ya se hicieron antes de empezar a usar la app. */
@Composable
private fun EditLastSheet(s: CarState, itemId: String, today: LocalDate, mutate: Mutate, notify: (String) -> Unit, close: () -> Unit) {
    val item = s.items.firstOrNull { it.id == itemId } ?: return
    var date by remember { mutableStateOf(item.baseDate) }
    var km by rememberSaveable { mutableStateOf(item.baseKm.toString()) }
    val k = Parse.int(km)
    val error = if (k > s.currentKm()) "No puede ser mayor que ${Fmt.km(s.currentKm())}" else null

    SheetTitle("${item.name}: el último")
    DateField("Fecha", date, { date = it })
    if (item.intervalKm != null) {
        Field("Km del tablero ese día", km, { km = it.filter(Char::isDigit).take(7) }, keyboard = KeyboardType.Number, error = error)
    }
    PrimaryButton("Guardar", {
        mutate { Ops.setServiceBase(it, itemId, date, if (item.intervalKm != null) k else item.baseKm) }
        notify("Listo. Ahora el cálculo parte de esa fecha")
        close()
    }, Modifier.fillMaxWidth(), enabled = error == null && !date.isAfter(today))
}

@Composable
private fun DocDoneSheet(s: CarState, docId: String, today: LocalDate, mutate: Mutate, notify: (String) -> Unit, close: () -> Unit) {
    val doc = s.docs.firstOrNull { it.id == docId } ?: return
    var cost by rememberSaveable { mutableStateOf("") }
    var next by remember { mutableStateOf(doc.dueDate.plusMonths(doc.everyMonths.toLong())) }
    val cents = Parse.pesosToCents(cost)

    SheetTitle("${doc.kind.label}: ${doc.kind.verbDone}")
    Field("Costo ($), si hubo", cost, { cost = it.filter(Char::isDigit).take(9) }, keyboard = KeyboardType.Number)
    DateField("Próximo vencimiento", next, { next = it })
    PrimaryButton("Guardar", {
        mutate { Ops.markDocDone(it, docId, today, cents, next) }
        notify("Listo. Próximo vencimiento: ${Fmt.date(next)}")
        close()
    }, Modifier.fillMaxWidth())
}

@Composable
private fun EditExpenseSheet(s: CarState, expenseId: String, mutate: Mutate, notify: (String) -> Unit, close: () -> Unit) {
    val expense = s.expenses.firstOrNull { it.id == expenseId && !it.deleted } ?: return
    var amount by rememberSaveable { mutableStateOf((expense.amountCents / 100).toString()) }
    var note by rememberSaveable { mutableStateOf(expense.note) }
    var date by remember { mutableStateOf(expense.date) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val cents = Parse.pesosToCents(amount)

    SheetTitle(expense.category.label)
    Field("Monto ($)", amount, { amount = it.filter(Char::isDigit).take(9) }, keyboard = KeyboardType.Number)
    Field("Nota", note, { note = it.take(60) })
    DateField("Fecha", date, { date = it })
    PrimaryButton("Guardar cambios", {
        mutate { Ops.updateExpense(it, expenseId, cents, note, date) }
        notify("Movimiento actualizado")
        close()
    }, Modifier.fillMaxWidth(), enabled = cents > 0)
    if (!confirmDelete) {
        SecondaryButton("Eliminar", { confirmDelete = true }, Modifier.fillMaxWidth())
    } else {
        Row(Modifier.fillMaxWidth().height(54.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("No", { confirmDelete = false }, Modifier.weight(1f))
            PrimaryButton("Sí, eliminar", {
                mutate { Ops.deleteExpense(it, expenseId) }
                notify("Movimiento eliminado")
                close()
            }, Modifier.weight(2f))
        }
    }
}
