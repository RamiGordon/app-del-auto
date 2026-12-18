package com.ramirogordon.appdelauto.data

import com.ramirogordon.appdelauto.domain.CarState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Guarda el estado del auto en un archivo JSON dentro del almacenamiento privado de la app.
 * Es la versión local de la etapa 1; la etapa 2 suma la copia en Firestore detrás de la misma idea.
 */
class JsonFileRepository(private val file: File) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val mutex = Mutex()
    private val _state = MutableStateFlow<CarState?>(null)
    val state: StateFlow<CarState?> = _state.asStateFlow()

    /** Cuántas veces se leyó un archivo ilegible; la app lo avisa y guarda una copia. */
    var recoveredFromCorruption: Boolean = false
        private set

    init {
        _state.value = read()
    }

    private fun read(): CarState? {
        if (!file.exists()) return null
        return try {
            json.decodeFromString(CarState.serializer(), file.readText())
        } catch (e: Exception) {
            // No se pierde nada: el archivo roto queda al lado para poder revisarlo.
            runCatching { file.copyTo(File(file.parentFile, file.name + ".corrupto"), overwrite = true) }
            recoveredFromCorruption = true
            null
        }
    }

    /** Aplica [transform] al estado actual y guarda el resultado de forma atómica. */
    suspend fun update(transform: (CarState?) -> CarState?) = mutex.withLock {
        val next = transform(_state.value)
        withContext(Dispatchers.IO) { write(next) }
        _state.value = next
    }

    private fun write(state: CarState?) {
        if (state == null) {
            file.delete()
            return
        }
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json.encodeToString(CarState.serializer(), state))
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}
