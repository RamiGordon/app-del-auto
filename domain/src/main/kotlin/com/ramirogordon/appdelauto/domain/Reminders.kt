package com.ramirogordon.appdelauto.domain

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** AVI-10: los avisos por fecha llegan siempre a las 12:00, hora de Argentina. */
object ReminderClock {
    val zone: ZoneId = ZoneId.of("America/Argentina/Buenos_Aires")

    fun nextAlarm(now: ZonedDateTime): ZonedDateTime {
        val local = now.withZoneSameInstant(zone)
        val noon = local.toLocalDate().atTime(12, 0).atZone(zone)
        return if (local.isBefore(noon)) noon else noon.plusDays(1)
    }
}

/** Una notificación para mostrar. */
data class Alert(val key: String, val title: String, val text: String)

data class Evaluation(val alerts: List<Alert>, val memory: Map<String, String>)

/**
 * Decide qué avisar hoy. No programa una alarma por vencimiento: una sola alarma diaria llama a
 * [evaluate] con los datos del celular, así un cambio de fecha o de km no deja alarmas viejas.
 *
 * La memoria guarda, por pendiente, el último nivel avisado. Un pendiente avisa una vez por nivel:
 * papeles al cruzar cada anticipación elegida (AVI-01) y una vez al vencer (AVI-12); service al
 * quedar pronto (1.000 km o 30 días) y una vez al vencer (AVI-02). Al marcarlo como hecho cambia
 * su firma y se rearma solo (AVI-08).
 */
object Reminders {
    fun evaluate(state: CarState, today: LocalDate, memory: Map<String, String>): Evaluation {
        // AVI-07: se avisa con los km estimados de hoy, aunque no se hayan anotado.
        val estimated = state.estimatedKm(today)
        val effective = if (estimated > state.currentKm()) {
            state.copy(readings = state.readings + OdometerReading("estimado", estimated, today))
        } else {
            state
        }

        val alerts = mutableListOf<Alert>()
        val next = memory.toMutableMap()

        fun decide(key: String, title: String, text: String, snoozed: Boolean, signature: String, level: String?) {
            if (level == null) {
                next.remove(key)
                return
            }
            if (snoozed) return
            val token = "$signature#$level"
            if (next[key] == token) return
            next[key] = token
            alerts += Alert(key, title, text)
        }

        for (item in effective.items) {
            val st = effective.serviceStatus(item, today)
            val signature = "${st.last.date}|${st.last.km}|${item.intervalKm}|${item.intervalMonths}"
            val level = when (st.status) {
                Status.OK -> null
                Status.SOON -> "pronto"
                Status.LATE -> "vencido"
            }
            decide(st.key, st.title, st.headline, st.snoozed, signature, level)
        }

        for (doc in effective.docs) {
            val st = effective.docStatus(doc, today)
            val level = when {
                // Una fecha supuesta no avisa: sería un aviso falso. Avisa cuando la persona la completa.
                doc.estimated -> null
                st.daysLeft < 0 -> "vencido"
                else -> doc.reminderDays.sorted().firstOrNull { st.daysLeft <= it }?.let { "d$it" }
            }
            decide(st.key, st.title, st.headline, st.snoozed, doc.dueDate.toString(), level)
        }

        // Lo que ya no existe no deja memoria.
        val live = effective.items.map { "svc:${it.id}" } + effective.docs.map { "doc:${it.id}" }
        next.keys.retainAll(live.toSet())
        return Evaluation(alerts, next)
    }
}
