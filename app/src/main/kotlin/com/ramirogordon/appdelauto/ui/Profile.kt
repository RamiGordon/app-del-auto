package com.ramirogordon.appdelauto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ramirogordon.appdelauto.domain.CarState
import com.ramirogordon.appdelauto.domain.FuelType
import com.ramirogordon.appdelauto.domain.Ops
import com.ramirogordon.appdelauto.domain.Parse

@Composable
fun ProfileScreen(
    s: CarState,
    mutate: ((CarState) -> CarState) -> Unit,
    onBack: () -> Unit,
    onErase: () -> Unit,
) {
    val v = s.vehicle
    var model by remember(v.id) { mutableStateOf(v.model) }
    var plate by remember(v.id) { mutableStateOf(v.plate) }
    var year by remember(v.id) { mutableStateOf(v.year.toString()) }
    var tank by remember(v.id) { mutableStateOf(v.tankLiters.toString()) }
    var confirmErase by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BackBar(onBack)
        Title(v.model.ifBlank { "Mi auto" })
        Muted("${v.plate} · ${v.year} · ${v.fuel.label}", size = 15)

        WhiteCard {
            Field("Marca y modelo", model, { model = it; mutate { s0 -> Ops.updateVehicle(s0) { it.copy(model = model.trim()) } } })
            Field("Patente", plate, { plate = it.uppercase().take(10); mutate { s0 -> Ops.updateVehicle(s0) { it.copy(plate = plate.trim()) } } })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Field("Año", year, { year = it.filter(Char::isDigit).take(4); Parse.int(year).takeIf { y -> y in 1950..2100 }?.let { y -> mutate { s0 -> Ops.updateVehicle(s0) { it.copy(year = y) } } } }, Modifier.weight(1f), KeyboardType.Number)
                Field("Tanque (litros)", tank, { tank = it.filter(Char::isDigit).take(3); Parse.int(tank).takeIf { t -> t in 10..300 }?.let { t -> mutate { s0 -> Ops.updateVehicle(s0) { it.copy(tankLiters = t) } } } }, Modifier.weight(1f), KeyboardType.Number)
            }
            SectionLabel("Combustible")
            ChoiceRow {
                FuelType.entries.forEach { f ->
                    ChoiceChip(f.label, v.fuel == f, { mutate { s0 -> Ops.updateVehicle(s0) { it.copy(fuel = f) } } }, Modifier.weight(1f))
                }
            }
        }

        WhiteCard {
            Text("Tus datos")
            Muted("Todo se guarda en este celular y funciona sin señal.", size = 14)
        }

        SecondaryButton("Borrar todos mis datos", { confirmErase = true }, Modifier.fillMaxWidth())
    }

    if (confirmErase) {
        AlertDialog(
            onDismissRequest = { confirmErase = false },
            title = { Text("¿Borrar todo?") },
            text = { Text("Se borran el auto, los gastos, los service y los papeles de este celular. No se puede deshacer.") },
            confirmButton = { TextButton(onClick = { confirmErase = false; onErase() }) { Text("Borrar todo") } },
            dismissButton = { TextButton(onClick = { confirmErase = false }) { Text("Cancelar") } },
        )
    }
}
