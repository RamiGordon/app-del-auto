package com.ramirogordon.appdelauto.ui

import android.content.Intent
import android.provider.Settings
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ramirogordon.appdelauto.domain.CarState
import com.ramirogordon.appdelauto.domain.DocStatus
import com.ramirogordon.appdelauto.domain.Fmt
import com.ramirogordon.appdelauto.domain.ServiceStatus
import com.ramirogordon.appdelauto.domain.Trackable
import com.ramirogordon.appdelauto.domain.allTracked
import com.ramirogordon.appdelauto.domain.currentKm
import com.ramirogordon.appdelauto.domain.docStatuses
import com.ramirogordon.appdelauto.domain.kmPerDay
import com.ramirogordon.appdelauto.domain.month
import com.ramirogordon.appdelauto.domain.pending
import com.ramirogordon.appdelauto.domain.serviceStatuses
import com.ramirogordon.appdelauto.notify.ReminderRunner
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

// ---- Lo que cada pendiente sabe hacer en la pantalla ----

fun Trackable.route(): String = when (this) {
    is ServiceStatus -> "svc:$itemId"
    is DocStatus -> "doc:$docId"
    else -> "home"
}

fun Trackable.doneSheet(): Sheet? = when (this) {
    is ServiceStatus -> Sheet.ServiceDone(itemId)
    is DocStatus -> Sheet.DocDone(docId)
    else -> null
}

fun Trackable.verb(): String = when (this) {
    is DocStatus -> kind.verb
    else -> "Ya lo hice"
}

fun Trackable.detail(): String = when (this) {
    is ServiceStatus -> sub
    is DocStatus -> (if (estimated) "Fecha estimada. " else "") + Fmt.date(dueDate)
    else -> ""
}

@Composable
fun BackBar(onBack: () -> Unit) {
    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver") }
}

@Composable
private fun Screen(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}

@Composable
private fun SpaceBetween(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, content = content)
}

// ---- Inicio ----

@Composable
fun HomeScreen(s: CarState, today: LocalDate, openSheet: (Sheet) -> Unit, go: (String) -> Unit) {
    val pending = s.pending(today)
    val hero = pending.firstOrNull()
    val after = s.allTracked(today).filter { it.key != hero?.key }.take(3)
    val thisMonth = YearMonth.from(today)
    val current = s.month(thisMonth)
    val previous = s.month(thisMonth.minusMonths(1))

    Screen {
        SpaceBetween {
            Column(Modifier.clickable { go("profile") }.padding(vertical = 6.dp)) {
                Text(s.vehicle.model, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(s.vehicle.plate, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Muted, letterSpacing = 1.sp)
            }
            IconButton(onClick = { go("alerts") }, modifier = Modifier.clip(RoundedCornerShape(24.dp)).background(Color.White)) {
                BadgedBox(badge = { if (pending.isNotEmpty()) Badge(containerColor = Late) { Text(pending.size.toString(), color = Color.White) } }) {
                    Icon(Icons.Filled.Notifications, contentDescription = "Avisos: ${pending.size} pendientes")
                }
            }
        }

        HeroCard(hero, openSheet, go)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickAction("Cargué nafta", Modifier.weight(1f)) { openSheet(Sheet.Fuel) }
            QuickAction("Anotar km", Modifier.weight(1f)) { openSheet(Sheet.Km) }
            QuickAction("Otro gasto", Modifier.weight(1f)) { openSheet(Sheet.Expense) }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WhiteCard(Modifier.weight(1f), onClick = { openSheet(Sheet.Km) }) {
                Muted("Odómetro")
                BigNumber(Fmt.km(s.currentKm()))
                Muted("Unos ${s.kmPerDay().roundToInt()} km por día")
            }
            WhiteCard(Modifier.weight(1f), onClick = { go("gastos") }) {
                Muted("Gasto de ${Fmt.monthLong(thisMonth)}")
                BigNumber(Fmt.pesos(current.totalCents))
                Muted("${Fmt.monthLong(thisMonth.minusMonths(1)).replaceFirstChar { it.uppercase() }}: ${Fmt.pesos(previous.totalCents)}")
            }
        }

        if (after.isNotEmpty()) {
            SectionLabel("Después", Modifier.padding(top = 6.dp))
            after.forEach { t ->
                WhiteCard(onClick = { go(t.route()) }) {
                    SpaceBetween {
                        Column(Modifier.weight(1f)) {
                            Text(t.title, fontWeight = FontWeight.SemiBold)
                            Muted(t.headline)
                        }
                        StatusPill(t.status, t.snoozed)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCard(hero: Trackable?, openSheet: (Sheet) -> Unit, go: (String) -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Slate).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (hero == null) {
            Text("Todo al día", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text("Te avisamos cuando se acerque algo.", color = OnDark)
            return@Column
        }
        SpaceBetween {
            Text("Lo próximo", color = OnDark, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            StatusPill(hero.status)
        }
        Text(hero.title, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp)
        Text(hero.headline, color = Yellow, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(hero.detail(), color = OnDark, fontSize = 14.sp)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton(hero.verb(), { hero.doneSheet()?.let(openSheet) }, Modifier.weight(1f))
            SecondaryButton("Ver", { go(hero.route()) }, Modifier.width(96.dp))
        }
    }
}

@Composable
private fun QuickAction(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(72.dp).clip(RoundedCornerShape(14.dp)).background(Color.White).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
}

// ---- Service ----

@Composable
fun ServiceScreen(s: CarState, today: LocalDate, go: (String) -> Unit) {
    Screen {
        Title("Service")
        Muted("Lo que venga primero: los km o la fecha.", size = 15)
        s.serviceStatuses(today).forEach { st ->
            WhiteCard(onClick = { go(st.route()) }) {
                SpaceBetween {
                    Text(st.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    StatusPill(st.status, st.snoozed)
                }
                ProgressBar(st.progress, barColor(st.status, st.snoozed), Modifier.padding(vertical = 6.dp))
                Muted(st.headline)
            }
        }
    }
}

// ---- Papeles ----

@Composable
fun DocsScreen(s: CarState, today: LocalDate, go: (String) -> Unit) {
    Screen {
        Title("Papeles")
        Muted("Vencimientos de tu auto, siempre a mano.", size = 15)
        s.docStatuses(today).forEach { d ->
            WhiteCard(onClick = { go(d.route()) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.width(64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(d.count.toString(), fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Muted(d.unit, size = 12, align = TextAlign.Center)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(d.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Muted(d.detail())
                    }
                    StatusPill(d.status, d.snoozed)
                }
            }
        }
    }
}

// ---- Avisos ----

@Composable
fun AlertsScreen(s: CarState, today: LocalDate, onBack: () -> Unit, go: (String) -> Unit) {
    val pending = s.pending(today)
    Screen {
        BackBar(onBack)
        Title("Avisos")
        Muted("Llegan a las 12:00. Lo vencido avisa una sola vez.", size = 15)
        val context = LocalContext.current
        if (!ReminderRunner.canNotify(context)) {
            WhiteCard {
                Text("Las notificaciones están apagadas", fontWeight = FontWeight.SemiBold)
                Muted("Sin ellas la app no puede avisarte a tiempo. Activalas en los ajustes del celular.", size = 14)
                SecondaryButton("Abrir ajustes", {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                }, Modifier.fillMaxWidth())
            }
        }
        SectionLabel("Para hacer", Modifier.padding(top = 8.dp))
        if (pending.isEmpty()) Muted("No hay nada pendiente.", size = 16)
        pending.forEach { t ->
            WhiteCard(onClick = { go(t.route()) }) {
                SpaceBetween {
                    Column(Modifier.weight(1f)) {
                        Text(t.title, fontWeight = FontWeight.SemiBold)
                        Muted(t.headline)
                    }
                    StatusPill(t.status, t.snoozed)
                }
            }
        }
    }
}
