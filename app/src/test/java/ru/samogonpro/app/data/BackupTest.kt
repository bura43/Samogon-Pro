package ru.samogonpro.app.data

import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test
import ru.samogonpro.app.domain.*

class BackupTest {
    private val project = Project(title = "Пробная партия", outputLiters = 5.0, strength = 40.0,
        expenses = listOf(Expense("Сахар", CostKind.SUGAR, 2.5, "кг", 40.0)))
    private val recipe = Recipe(title = "Рецепт", liters = 10.0, ingredients = listOf(Ingredient("Сахар", 3.0, "кг")))
    private val history = History(title = "Абсолютный спирт", calculatorId = "absolute", inputs = listOf("5,0", "40"), projectId = project.id)

    @Test fun properRoundTripAndTotals() {
        val data = listOf(project, recipe, history, Equipment(title = "Мерник"))
        val restored = Backup.decode(Backup.encode(data, false).inputStream(), false)
        assertEquals(data, restored)
        assertEquals(BigDecimal("100.00"), project.cost)
        assertEquals(20.0, project.costLiter!!, 0.0)
        assertEquals(50.0, project.costAbsolute!!, 0.0)
        assertEquals(7.5, recipe.scaled(25.0).single().quantity, 0.0)
    }

    @Test fun alteredPayloadFailsIntegrityCheck() {
        val data = Backup.encode(listOf(project), false).toString(Charsets.UTF_8)
        val modified = data.replace("Пробная партия", "Подмена")
        assertNotEquals(data, modified)
        assertThrows(IllegalArgumentException::class.java) { Backup.decode(modified.byteInputStream(), false) }
    }

    @Test fun rejectsWrongScopeAndBrokenReferences() {
        val data = Backup.encode(listOf(recipe), true)
        assertEquals(listOf(recipe), Backup.decode(data.inputStream(), true))
        assertThrows(IllegalArgumentException::class.java) { Backup.decode(data.inputStream(), false) }
        assertThrows(IllegalArgumentException::class.java) { Backup.encode(listOf(history), false) }
        assertThrows(IllegalArgumentException::class.java) { Backup.encode(listOf(project, project), false) }
    }
}
