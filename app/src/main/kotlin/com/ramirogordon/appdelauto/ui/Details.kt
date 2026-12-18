package com.ramirogordon.appdelauto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ramirogordon.appdelauto.domain.CarState
import com.ramirogordon.appdelauto.domain.Fmt
import com.ramirogordon.appdelauto.domain.Ops
import com.ramirogordon.appdelauto.domain.docStatus
import com.ramirogordon.appdelauto.domain.serviceStatus
import java.time.LocalDate

private val reminderChoices = listOf(30, 15, 7, 3, 1)

@Composable
fun ServiceDetailScreen(
    s: CarState,
    itemId: String,
    today: LocalDate,
    mutate: ((CarState) -> CarState) -> Unit,
    notify: (String) -> Unit,
    onBack: () -> Unit,
    openSheet: (Sheet) -> Unit,
) {
    val item = s.items.firstOrNull { it.id == itemId } ?: return
    val st = s.serviceStatus(item, today)
    val history = s.logs.filter { !it.deleted && it.itemId == itemId }.sortedByDescending { it.date }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BackBar(onBack)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Title(st.title, Modifier.weight(1f))
                StatusPill(st.status, st.snoozed)
            }
            WhiteCard {
                BigNumber(st.headline)
                Muted(st.sub, size = 15)
                ProgressBar(st.progress, barColor(st.status, st.snoozed), Modifier.padding(vertical = 8.dp), height = 8.dp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Muted(if (st.intervalKm != null) "Último: ${Fmt.km(st.last.km)}" else "Último: ${Fmt.date(st.last.date)}")
                    Muted(st.nextKm?.let { "Próximo: ${Fmt.km(it)}" } ?: "Próximo: ${Fmt.date(st.dueDate)}")
                }
            }
            WhiteCard {
                st.intervalKm?.let { km ->
                    Stepper(
                        "Cada", Fmt.km(km),
                        { mutate { Ops.setServiceIntervalKm(it, itemId, km - 1000) } },
                        { mutate { Ops.setServiceIntervalKm(it, itemId, km + 1000) } },
                    )
                }
                Stepper(
                    if (st.intervalKm != null) "O cada" else "Cada", "${st.intervalMonths} meses",
                    { mutate { Ops.setServiceIntervalMonths(it, itemId, st.intervalMonths - 1) } },
                    { mutate { Ops.setServiceIntervalMonths(it, itemId, st.intervalMonths + 1) } },
                )
            }
            if (st.last.estimated) {
                SecondaryButton("Corregir cuándo fue el último", { openSheet(Sheet.EditLast(itemId)) }, Modifier.fillMaxWidth())
            }
            SectionLabel("Historial", Modifier.padding(top = 4.dp))
            if (history.isEmpty()) Muted("Todavía no hay registros.", size = 16)
            history.forEach { h ->
                WhiteCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(Fmt.date(h.date), fontWeight = FontWeight.SemiBold)
                            Muted(Fmt.km(h.km) + if (h.shop.isNotBlank()) " · ${h.shop}" else "")
                        }
                        if (h.costCents > 0) Text(Fmt.pesos(h.costCents), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        ActionBar(
            left = "Posponer",
            onLeft = {
                mutate { Ops.snoozeService(it, itemId, today) }
                notify("Te lo recordamos en 7 días")
                onBack()
            },
            right = "Ya lo hice",
            onRight = { openSheet(Sheet.ServiceDone(itemId)) },
        )
    }
}

@Composable
fun DocDetailScreen(
    s: CarState,
    docId: String,
    today: LocalDate,
    mutate: ((CarState) -> CarState) -> Unit,
    notify: (String) -> Unit,
    onBack: () -> Unit,
    openSheet: (Sheet) -> Unit,
) {
    val doc = s.docs.firstOrNull { it.id == docId } ?: return
    val st = s.docStatus(doc, today)

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BackBar(onBack)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Title(st.title, Modifier.weight(1f))
                StatusPill(st.status, st.snoozed)
            }
            WhiteCard {
                BigNumber(st.headline)
                if (st.estimated) {
                    Muted("Esta fecha es una suposición, y no avisa hasta que pongas la real.", size = 14)
                }
                DateField("Vencimiento", st.dueDate, { mutate { s0 -> Ops.setDocDueDate(s0, docId, it) } })
            }
            WhiteCard {
                SectionLabel("Avisarme antes")
                ChoiceFlow {
                    reminderChoices.forEach { d ->
                        ChoiceChip(
                            label = "$d ${if (d == 1) "día" else "días"}",
                            selected = d in st.reminderDays,
                            onClick = { mutate { Ops.toggleReminderDay(it, docId, d) } },
                        )
                    }
                }
            }
            WhiteCard {
                Stepper(
                    "Se renueva cada", "${doc.everyMonths} meses",
                    { mutate { Ops.setDocEveryMonths(it, docId, doc.everyMonths - 1) } },
                    { mutate { Ops.setDocEveryMonths(it, docId, doc.everyMonths + 1) } },
                )
            }
        }
        ActionBar(
            left = "Posponer",
            onLeft = {
                mutate { Ops.snoozeDoc(it, docId, today) }
                notify("Te lo recordamos en 7 días")
                onBack()
            },
            right = doc.kind.verb,
            onRight = { openSheet(Sheet.DocDone(docId)) },
        )
    }
}

@Composable
private fun ActionBar(left: String, onLeft: () -> Unit, right: String, onRight: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SecondaryButton(left, onLeft, Modifier.width(120.dp))
        PrimaryButton(right, onRight, Modifier.weight(1f))
    }
}
