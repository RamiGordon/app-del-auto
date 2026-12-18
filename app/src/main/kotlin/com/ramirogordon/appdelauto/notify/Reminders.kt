package com.ramirogordon.appdelauto.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ramirogordon.appdelauto.AutoApp
import com.ramirogordon.appdelauto.MainActivity
import com.ramirogordon.appdelauto.R
import com.ramirogordon.appdelauto.domain.Alert
import com.ramirogordon.appdelauto.domain.ReminderClock
import com.ramirogordon.appdelauto.domain.Reminders
import com.ramirogordon.appdelauto.today
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

private const val CHANNEL = "avisos"
private const val PREFS = "avisos"
private const val MEMORY_PREFIX = "m:"

object ReminderRunner {
    fun ensureChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL, "Avisos del auto", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Vencimientos de papeles y service"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** El permiso de notificaciones existe desde Android 13; antes alcanza con que no estén apagadas. */
    fun canNotify(context: Context): Boolean {
        val permitted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return permitted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /**
     * Evalúa los pendientes con los datos del celular y muestra lo que corresponde. Si las
     * notificaciones están apagadas no gasta la memoria: avisará apenas se enciendan.
     */
    fun run(context: Context) {
        val app = context.applicationContext as AutoApp
        val state = app.repository.state.value ?: return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val memory = prefs.all.filterKeys { it.startsWith(MEMORY_PREFIX) }
            .mapKeys { it.key.removePrefix(MEMORY_PREFIX) }
            .mapValues { it.value.toString() }

        val result = Reminders.evaluate(state, today(), memory)
        if (result.alerts.isNotEmpty() && !canNotify(context)) return

        ensureChannel(context)
        result.alerts.forEach { show(context, it) }
        prefs.edit().apply {
            prefs.all.keys.filter { it.startsWith(MEMORY_PREFIX) }.forEach { remove(it) }
            result.memory.forEach { (key, token) -> putString(MEMORY_PREFIX + key, token) }
        }.apply()
    }

    private fun show(context: Context, alert: Alert) {
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_ROUTE, alert.key)
        }
        val pending = PendingIntent.getActivity(
            context, alert.key.hashCode(), open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(alert.title)
            .setContentText(alert.text)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        if (!canNotify(context)) return
        try {
            NotificationManagerCompat.from(context).notify(alert.key.hashCode(), notification)
        } catch (e: SecurityException) {
            // El permiso se retiró justo ahora: el aviso queda pendiente para la próxima vez.
        }
    }
}

object ReminderScheduler {
    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, ReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Programa la próxima alarma de las 12:00. Cada vez que suena programa la siguiente. */
    fun schedule(context: Context) {
        val at = ReminderClock.nextAlarm(ZonedDateTime.now(ReminderClock.zone)).toInstant().toEpochMilli()
        context.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent(context))
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                ReminderRunner.run(context)
            } finally {
                ReminderScheduler.schedule(context)
                pending.finish()
            }
        }
    }
}

/** Reprograma la alarma tras reiniciar, actualizar la app o cambiar la hora o la zona horaria. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                ReminderRunner.run(context)
            } finally {
                ReminderScheduler.schedule(context)
                pending.finish()
            }
        }
    }
}
