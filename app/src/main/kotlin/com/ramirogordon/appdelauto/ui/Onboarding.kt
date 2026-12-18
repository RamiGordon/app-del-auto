package com.ramirogordon.appdelauto.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ramirogordon.appdelauto.domain.FuelType
import com.ramirogordon.appdelauto.domain.OilAnswer
import com.ramirogordon.appdelauto.domain.OnboardingInput
import com.ramirogordon.appdelauto.domain.Parse
import java.time.LocalDate

/** Alta guiada en tres pasos (ALT-01 a ALT-09). */
@Composable
fun OnboardingScreen(onDone: (OnboardingInput) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(1) }
    var plate by rememberSaveable { mutableStateOf("") }
    var model by rememberSaveable { mutableStateOf("") }
    var year by rememberSaveable { mutableStateOf("") }
    var km by rememberSaveable { mutableStateOf("") }
    var tank by rememberSaveable { mutableStateOf("50") }
    var fuel by rememberSaveable { mutableStateOf(FuelType.NAFTA.name) }
    var vtv by rememberSaveable { mutableStateOf<Long?>(null) }
    var insurance by rememberSaveable { mutableStateOf<Long?>(null) }
    var plateTax by rememberSaveable { mutableStateOf<Long?>(null) }
    var license by rememberSaveable { mutableStateOf<Long?>(null) }
    var oil by rememberSaveable { mutableStateOf(OilAnswer.MONTHS_AGO.name) }

    BackHandler(enabled = step > 1) { step -= 1 }

    val yearOk = Parse.int(year) in 1950..2100
    val step1Ok = plate.isNotBlank() && model.isNotBlank() && yearOk && Parse.int(km) > 0 && Parse.int(tank) in 10..300

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Muted("Paso $step de 3", size = 14)
            when (step) {
                1 -> {
                    Title("Contame de tu auto")
                    PlatePreview(plate.uppercase().ifBlank { "AA 000 AA" })
                    Field("Patente", plate, { plate = it.uppercase().take(10) })
                    Field("Marca y modelo", model, { model = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Field("Año", year, { year = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), KeyboardType.Number)
                        Field("Km actuales", km, { km = it.filter(Char::isDigit).take(7) }, Modifier.weight(1f), KeyboardType.Number)
                    }
                    SectionLabel("Combustible")
                    ChoiceRow {
                        FuelType.entries.forEach { f ->
                            ChoiceChip(f.label, fuel == f.name, { fuel = f.name }, Modifier.weight(1f))
                        }
                    }
                    Field(
                        "Tanque (litros)", tank, { tank = it.filter(Char::isDigit).take(3) },
                        keyboard = KeyboardType.Number,
                        hint = "Sirve para detectar cargas raras. Lo cambiás cuando quieras.",
                    )
                }
                2 -> {
                    Title("¿Cuándo vence cada cosa?")
                    Muted("Si no tenés una fecha a mano, dejala. La completás después.", size = 16)
                    OptionalDate("VTV", vtv) { vtv = it }
                    OptionalDate("Próxima cuota del seguro", insurance) { insurance = it }
                    OptionalDate("Próxima cuota de patente", plateTax) { plateTax = it }
                    OptionalDate("Licencia de conducir", license) { license = it }
                }
                else -> {
                    Title("¿Cuándo le cambiaste el aceite?")
                    listOf(
                        OilAnswer.JUST_NOW to "Recién, hace unos días",
                        OilAnswer.MONTHS_AGO to "Hace unos meses",
                        OilAnswer.UNKNOWN to "No me acuerdo",
                    ).forEach { (answer, label) ->
                        ChoiceChip(label, oil == answer.name, { oil = answer.name }, Modifier.fillMaxWidth().height(54.dp))
                    }
                    Muted("Los demás service se cuentan desde hoy y quedan marcados como estimados. Cuando hagas uno, lo cargás y se ajusta solo.", size = 14)
                    Column(
                        Modifier.fillMaxWidth().background(Slate, RoundedCornerShape(16.dp)).padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Te vamos a avisar", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text("30, 7 y 1 día antes de cada vencimiento.", color = Color.White)
                        Text("Cuando falten 1.000 km para un service.", color = Color.White)
                        Text("Calculamos tus km con las cargas de nafta, así no tenés que anotarlos todos los días.", color = OnDark)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (step > 1) SecondaryButton("Volver", { step -= 1 }, Modifier.width(110.dp))
            PrimaryButton(
                text = if (step == 3) "Empezar" else "Seguir",
                enabled = step != 1 || step1Ok,
                modifier = Modifier.weight(1f),
                onClick = {
                    if (step < 3) {
                        step += 1
                    } else {
                        onDone(
                            OnboardingInput(
                                plate = plate,
                                model = model,
                                year = Parse.int(year),
                                km = Parse.int(km),
                                fuel = FuelType.valueOf(fuel),
                                vtv = vtv?.let(LocalDate::ofEpochDay),
                                insurance = insurance?.let(LocalDate::ofEpochDay),
                                plateTax = plateTax?.let(LocalDate::ofEpochDay),
                                license = license?.let(LocalDate::ofEpochDay),
                                oil = OilAnswer.valueOf(oil),
                                tankLiters = Parse.int(tank),
                            ),
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun OptionalDate(label: String, epochDay: Long?, onChange: (Long?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        DateField(label, epochDay?.let(LocalDate::ofEpochDay), { onChange(it.toEpochDay()) }, empty = "Sin fecha")
        if (epochDay != null) {
            androidx.compose.material3.TextButton(onClick = { onChange(null) }) { Text("Quitar la fecha") }
        }
    }
}

@Composable
private fun PlatePreview(plate: String) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(250.dp).background(Color.White, RoundedCornerShape(10.dp)).border(2.5.dp, Ink, RoundedCornerShape(10.dp)),
        ) {
            Box(Modifier.fillMaxWidth().background(Color(0xFF1E4FA3), RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)).padding(vertical = 3.dp), contentAlignment = Alignment.Center) {
                Text("REPÚBLICA ARGENTINA", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
            }
            Box(Modifier.fillMaxWidth().height(58.dp), contentAlignment = Alignment.Center) {
                Text(plate, fontSize = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            }
        }
    }
}
