package com.ramirogordon.appdelauto

import android.app.Application
import com.ramirogordon.appdelauto.data.JsonFileRepository
import com.ramirogordon.appdelauto.notify.ReminderRunner
import com.ramirogordon.appdelauto.notify.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

class AutoApp : Application() {
    lateinit var repository: JsonFileRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = JsonFileRepository(File(filesDir, "auto.json"))
        ReminderRunner.ensureChannel(this)
        // Si Android descartó la alarma, se vuelve a programar cada vez que se abre la app.
        ReminderScheduler.schedule(this)
        // Si el celular estuvo apagado o la app cerrada a las 12:00, se avisa apenas arranca.
        CoroutineScope(Dispatchers.Default).launch { ReminderRunner.run(this@AutoApp) }
    }
}
