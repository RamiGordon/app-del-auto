package com.ramirogordon.appdelauto

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ramirogordon.appdelauto.domain.CarState
import com.ramirogordon.appdelauto.domain.Onboarding
import com.ramirogordon.appdelauto.domain.OnboardingInput
import com.ramirogordon.appdelauto.notify.ReminderRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

private val argentina: ZoneId = ZoneId.of("America/Argentina/Buenos_Aires")

fun today(): LocalDate = LocalDate.now(argentina)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = (app as AutoApp).repository

    val state: StateFlow<CarState?> = repository.state

    /** Aplica un cambio al estado y lo guarda. */
    fun mutate(transform: (CarState) -> CarState) {
        viewModelScope.launch {
            repository.update { current -> current?.let(transform) }
            // AVI-07: si un km nuevo deja un service pronto, se avisa en el momento.
            withContext(Dispatchers.Default) { ReminderRunner.run(getApplication()) }
        }
    }

    fun createVehicle(input: OnboardingInput) {
        viewModelScope.launch {
            repository.update { Onboarding.create(input, today()) }
            withContext(Dispatchers.Default) { ReminderRunner.run(getApplication()) }
        }
    }

    fun eraseAll() {
        viewModelScope.launch { repository.update { null } }
    }
}
