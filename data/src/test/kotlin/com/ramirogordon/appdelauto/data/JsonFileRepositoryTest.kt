package com.ramirogordon.appdelauto.data

import com.ramirogordon.appdelauto.domain.FuelType
import com.ramirogordon.appdelauto.domain.OilAnswer
import com.ramirogordon.appdelauto.domain.Onboarding
import com.ramirogordon.appdelauto.domain.OnboardingInput
import com.ramirogordon.appdelauto.domain.Ops
import com.ramirogordon.appdelauto.domain.currentKm
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

class JsonFileRepositoryTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val today = LocalDate.of(2026, 11, 10)

    private fun created() = Onboarding.create(
        OnboardingInput("AF 123 CD", "Peugeot 208", 2022, 42_350, FuelType.NAFTA, null, null, null, null, OilAnswer.UNKNOWN),
        today,
    )

    @Test
    fun `sin archivo no hay estado`() {
        val repo = JsonFileRepository(File(tmp.root, "auto.json"))
        assertNull(repo.state.value)
    }

    @Test
    fun `lo guardado se recupera al volver a abrir`() = runBlocking {
        val file = File(tmp.root, "auto.json")
        val repo = JsonFileRepository(file)
        repo.update { created() }
        repo.update { s -> Ops.addFuel(s!!, today, 7_200_000, 40.0, 42_800) }

        val reopened = JsonFileRepository(file)
        val state = reopened.state.value
        assertNotNull(state)
        assertEquals(42_800, state!!.currentKm())
        assertEquals(1, state.expenses.size)
        assertEquals(9, state.items.size)
        assertFalse(reopened.recoveredFromCorruption)
    }

    @Test
    fun `un archivo roto no tira la app y queda una copia`() {
        val file = File(tmp.root, "auto.json")
        file.writeText("{ esto no es json")
        val repo = JsonFileRepository(file)
        assertNull(repo.state.value)
        assertTrue(repo.recoveredFromCorruption)
        assertTrue(File(tmp.root, "auto.json.corrupto").exists())
    }

    @Test
    fun `no quedan archivos temporales`() = runBlocking {
        val repo = JsonFileRepository(File(tmp.root, "auto.json"))
        repo.update { created() }
        assertEquals(listOf("auto.json"), tmp.root.list()!!.toList())
    }

    @Test
    fun `pasar null borra el archivo`() = runBlocking {
        val file = File(tmp.root, "auto.json")
        val repo = JsonFileRepository(file)
        repo.update { created() }
        repo.update { null }
        assertFalse(file.exists())
        assertNull(repo.state.value)
    }
}
