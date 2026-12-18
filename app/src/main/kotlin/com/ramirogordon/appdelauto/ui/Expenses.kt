package com.ramirogordon.appdelauto.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ramirogordon.appdelauto.domain.CarState
import com.ramirogordon.appdelauto.domain.Fmt
import com.ramirogordon.appdelauto.domain.Source
import com.ramirogordon.appdelauto.domain.fuelStats
import com.ramirogordon.appdelauto.domain.lastMonths
import com.ramirogordon.appdelauto.domain.month
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun ExpensesScreen(s: CarState, today: LocalDate, onEdit: (String) -> Unit) {
    val months = lastMonths(today)
    var selected by rememberSaveable { mutableStateOf(months.last().toString()) }
    val month = YearMonth.parse(selected)
    val summary = s.month(month)
    val totals = months.map { s.month(it).totalCents }
    val maxTotal = (totals.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val stats = s.fuelStats()
    val top = summary.byCategory.firstOrNull()?.second ?: 1L

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Title("Gastos")
        WhiteCard {
            Muted(Fmt.monthLong(month).replaceFirstChar { it.uppercase() } + if (month == months.last()) " (en curso)" else "", size = 15)
            BigNumber(Fmt.pesos(summary.totalCents))
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                months.forEachIndexed { i, m ->
                    val isSelected = m == month
                    Box(
                        Modifier.weight(1f).height(88.dp).clickable { selected = m.toString() }
                            .semantics { contentDescription = "${Fmt.monthLong(m)}: ${Fmt.pesos(totals[i])}" },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            Modifier.width(20.dp).height((84f * totals[i] / maxTotal).coerceAtLeast(2f).dp)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(if (isSelected) Ink else Line),
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                months.forEach { m ->
                    Text(
                        Fmt.monthShort(m), Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 13.sp,
                        fontWeight = if (m == month) FontWeight.Bold else FontWeight.Medium,
                        color = if (m == month) Ink else Muted,
                    )
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WhiteCard(Modifier.weight(1f)) {
                Muted("Consumo")
                BigNumber(stats.kmPerLiter?.let { String.format(Locale.forLanguageTag("es-AR"), "%.1f km/l", it) } ?: "Sin datos")
            }
            WhiteCard(Modifier.weight(1f)) {
                Muted("Cada km te cuesta")
                BigNumber(stats.costPerKmCents?.let { Fmt.pesos(it.roundToLong()) } ?: "Sin datos")
            }
        }

        if (summary.byCategory.isNotEmpty()) {
            WhiteCard {
                SectionLabel("En qué se fue")
                summary.byCategory.forEach { (category, cents) ->
                    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(category.label, fontWeight = FontWeight.Medium)
                            Text(Fmt.pesos(cents), fontWeight = FontWeight.SemiBold)
                        }
                        ProgressBar((cents * 100 / top).toInt(), Graphite)
                    }
                }
            }
        }

        SectionLabel("Movimientos", Modifier.padding(top = 4.dp))
        if (summary.items.isEmpty()) Muted("No hay movimientos en este mes.", size = 16)
        summary.items.forEach { e ->
            WhiteCard(onClick = { onEdit(e.id) }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.note.ifBlank { e.category.label }, fontWeight = FontWeight.SemiBold)
                        Muted(
                            Fmt.dateShort(e.date) +
                                (e.liters?.let { " · ${Fmt.liters(it)} l" } ?: "") +
                                when (e.source) {
                                    Source.VOICE -> " · por voz"
                                    Source.VOICE_LOCKED -> " · con el celular bloqueado"
                                    Source.MANUAL -> ""
                                },
                        )
                    }
                    Text(Fmt.pesos(e.amountCents), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
