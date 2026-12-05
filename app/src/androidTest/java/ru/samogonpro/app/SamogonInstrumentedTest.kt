package ru.samogonpro.app

import android.Manifest
import android.app.NotificationManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import ru.samogonpro.app.data.Backup
import ru.samogonpro.app.data.ExportFormat
import ru.samogonpro.app.data.Files
import ru.samogonpro.app.data.JournalDatabase
import ru.samogonpro.app.data.ReminderDependencies
import ru.samogonpro.app.data.Reminders
import ru.samogonpro.app.data.RoomJournal
import ru.samogonpro.app.domain.*

@RunWith(AndroidJUnit4::class)
class SamogonInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun recipeCollectionFiltersAndSavesAnEditableCopy() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val journal = EntryPointAccessors.fromApplication(context.applicationContext, ReminderDependencies::class.java).journal()
        val previousIds = journal.snapshot().filterIsInstance<Recipe>().map { it.id }.toSet()
        try {
            waitForText("Новая партия")
            compose.onNode(hasContentDescription("Дневник")).performClick()
            compose.onNodeWithText("Рецепты").performScrollTo().performClick()
            compose.onNodeWithText("Наливки").performClick()
            compose.onNodeWithText("Клюковка").assertDoesNotExist()
            compose.onNodeWithText("Вишнёвая наливка с корицей").performScrollTo().performClick()
            compose.onNodeWithText("Источник · РБК Вино").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Скопировать в мои рецепты").performScrollTo().performClick()
            compose.onNodeWithText("Сохранить рецепт").performScrollTo().performClick()
            waitForText("Сохранено")
            val saved = journal.snapshot().filterIsInstance<Recipe>().single { it.id !in previousIds }
            assertEquals("Вишнёвая наливка с корицей", saved.title)
            assertEquals(Ingredient("Водка (по массе)", 600.0, "г"), saved.ingredients[1])
            assertEquals(1, saved.photos.size)
            assertTrue(saved.notes.contains("https://www.rbc.ru/"))
            compose.onNode(hasContentDescription("Назад")).performClick()
            compose.onNodeWithText("Мои рецепты").performScrollTo().performClick()
            compose.onNodeWithText(saved.title).performScrollTo().assertIsDisplayed()
        } finally {
            journal.snapshot().filterIsInstance<Recipe>()
                .filter { it.id !in previousIds && it.title == "Вишнёвая наливка с корицей" }
                .forEach { journal.delete(it) }
        }
        Unit
    }

    @Test fun hydromoduleShowsRatioAndCalculatesMassFromPreset() {
        waitForText("Новая партия")
        compose.onNode(hasContentDescription("Калькуляторы")).performClick()
        compose.onNodeWithText("Найти калькулятор").performTextInput("Гидромод")
        compose.onNodeWithText("Гидромодуль").performScrollTo().performClick()
        compose.onNodeWithText("Масса сырья").performScrollTo().performTextInput("6")
        compose.onNodeWithText("Объём воды").performScrollTo().performTextInput("25")
        compose.onNodeWithText("1 : 4,17").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("28,6 л").assertExists()
        compose.onNodeWithText("Что рассчитать").performScrollTo().performClick()
        compose.onNodeWithText("Массу сырья").performClick()
        compose.onNodeWithText("Объём воды").performScrollTo().performTextInput("25")
        compose.onNodeWithText("1 : 4").performScrollTo().performClick()
        compose.onNodeWithText("6,25 кг").performScrollTo().assertIsDisplayed()
    }

    @Test fun massAndVolumeConvertersUseTheirDeclaredInputUnits() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val settings = EntryPointAccessors.fromApplication(context.applicationContext, ReminderDependencies::class.java).settings()
        val previous = settings.settings.first().units
        try {
            settings.setUnits("small")
            waitForText("Новая партия")
            compose.onNode(hasContentDescription("Калькуляторы")).performClick()
            compose.onNodeWithText("Найти калькулятор").performTextInput("Единицы")
            for ((title, field, expected) in listOf(
                Triple("Единицы массы", "Масса", "500 г"),
                Triple("Единицы объёма", "Объём", "500 мл")
            )) {
                compose.onNodeWithText(title).performScrollTo().performClick()
                compose.onNodeWithText(field).performTextInput("0,5")
                compose.onNodeWithText(expected).performScrollTo().assertIsDisplayed()
                compose.onNode(hasContentDescription("Назад")).performClick()
            }
        } finally {
            settings.setUnits(previous)
        }
    }

    @Test fun calculationAndHistoryViaCompose() {
        waitForText("Новая партия")
        compose.onNode(hasContentDescription("Калькуляторы")).performClick()
        compose.onNodeWithText("Найти калькулятор").performTextInput("Абсолютный")
        compose.onNodeWithText("Абсолютный спирт").performScrollTo().performClick()
        compose.onNodeWithText("Объём").performTextInput("2,5")
        compose.onNodeWithText("Крепость при 20 °C").performTextInput("40")
        compose.onNodeWithTag("calculation_result").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("1 л").assertExists()
        compose.onNodeWithText("Сохранить").performScrollTo().performClick()
        waitForText("Сохранено")
        compose.onNodeWithText("Экспорт CSV").performScrollTo().assertIsDisplayed()
    }

    @Test fun journalAndNavigationViaCompose() {
        val title = "Партия UI ${System.nanoTime()}"
        waitForText("Новая партия")
        compose.onNodeWithText("Новая партия").performClick()
        compose.onNodeWithText("Название партии").performTextInput(title)
        compose.onNodeWithText("Сохранить партию").performScrollTo().performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasContentDescription("Дневник")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasContentDescription("Дневник")).performClick()
        waitForText(title)
        compose.onNodeWithText(title).performScrollTo().assertIsDisplayed()
    }

    @Test fun roomAndBackupRestore() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, JournalDatabase::class.java).build()
        try {
            val repo = RoomJournal(db)
            val project = Project(title = "Проверка Room")
            val recipe = Recipe(title = "Проверка импорта")
            val history = History(title = "АС", calculatorId = "absolute", inputs = listOf("1", "40"), projectId = project.id)
            repo.save(project)
            repo.save(history)
            val backup = Backup.encode(repo.snapshot(), false)
            repo.delete(project)
            assertNull((repo.get(history.id) as History).projectId)
            repo.restore(Backup.decode(backup.inputStream(), false))
            assertEquals(project, repo.get(project.id))
            assertEquals(history, repo.get(history.id))
            repo.importRecipes(listOf(recipe))
            repo.importRecipes(listOf(recipe))
            assertEquals(2, repo.snapshot().filterIsInstance<Recipe>().size)
            repo.clearHistory()
            assertNull(repo.get(history.id))
        } finally {
            db.close()
        }
        Unit
    }

    @Test fun androidFileExports() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val files = Files(context)
        val input = File.createTempFile("samogon-photo", ".png", context.cacheDir)
        val photo = try {
            val bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
            try { input.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            finally { bitmap.recycle() }
            files.photo(Uri.fromFile(input))
        } finally {
            input.delete()
        }
        val record = Recipe(title = "Тестовый рецепт", notes = "=2+2",
            ingredients = listOf(Ingredient("Сахар", 1.5, "кг")), photos = listOf(photo))
        ExportFormat.entries.forEach { format ->
            val file = File.createTempFile("samogon-test", ".${format.extension}", context.cacheDir)
            try {
                val uri = Uri.fromFile(file)
                files.write(uri, listOf(record), format, "₽", recipes = true)
                when (format) {
                    ExportFormat.JSON -> assertEquals(listOf(record), files.read(uri, recipes = true))
                    ExportFormat.CSV -> {
                        val csv = file.readText()
                        assertTrue(csv.contains("Ингредиент · Сахар"))
                        assertTrue(csv.contains("'=2+2"))
                    }
                    ExportFormat.PDF -> file.inputStream().use {
                        val header = ByteArray(4)
                        assertEquals(4, it.read(header))
                        assertEquals("%PDF", String(header, Charsets.US_ASCII))
                    }
                }
            } finally {
                file.delete()
            }
        }
    }

    @Test fun localReminderIsDelivered() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        val dependencies = EntryPointAccessors.fromApplication(context.applicationContext, ReminderDependencies::class.java)
        val journal = dependencies.journal()
        val settings = dependencies.settings()
        val manager = context.getSystemService(NotificationManager::class.java)
        val reminders = Reminders(context)
        val oldSetting = settings.settings.first().notifications
        val project = Project(title = "Напоминание UI", reminder = now() + 4_000, reminderText = "Измерить плотность")
        try {
            settings.setNotifications(true)
            journal.save(project)
            reminders.update(project, enabled = true)
            withTimeout(20_000) {
                while (manager.activeNotifications.none { it.tag == project.id }) delay(250)
            }
            val notification = manager.activeNotifications.single { it.tag == project.id }.notification
            assertEquals(project.title, notification.extras.getCharSequence("android.title"))
        } finally {
            reminders.cancel(project.id)
            journal.delete(project)
            settings.setNotifications(oldSetting)
        }
        Unit
    }

    @Test fun selectsDarkAndLightTheme() {
        waitForText("Новая партия")
        compose.onNode(hasContentDescription("Настройки")).performClick()
        compose.onNodeWithText("Тема").performScrollTo().performClick()
        compose.onNodeWithText("Тёмная").performClick()
        waitForText("Тёмная")
        compose.onNodeWithText("Тема").performClick()
        compose.onNodeWithText("Светлая").performClick()
        waitForText("Светлая")
    }

    private fun waitForText(value: String) {
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(value)).fetchSemanticsNodes().isNotEmpty() }
    }
}
